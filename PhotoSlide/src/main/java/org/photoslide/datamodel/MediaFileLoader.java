/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package org.photoslide.datamodel;

import org.photoslide.editpipeline.EditPipeline;

import org.photoslide.editpipeline.LoadPriority;
import java.net.MalformedURLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import javafx.concurrent.Task;
import javafx.scene.image.Image;
import javafx.scene.media.Media;
import javafx.scene.media.MediaException;
import org.photoslide.ThreadFactoryBuilder;
import org.photoslide.datamodel.customformats.tiffsupport.TIFFImageLoader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import org.photoslide.datamodel.multiframe.Frame;
import org.photoslide.datamodel.multiframe.FrameInfo;
import org.photoslide.datamodel.multiframe.FrameSource;
import org.photoslide.Utility;
import org.photoslide.browserlighttable.MediaLoadingTask;

/**
 *
 * @author selfemp
 */
public class MediaFileLoader {

    private final ExecutorService executorParallel;
    private final Map<String, Task> taskList;

    public MediaFileLoader() {
        // few threads: each thumbnail reads the whole file, on a network share all
        // reads share the bandwidth with the preview the user waits for
        int threads = Utility.nativeMemorySize > 4194500 ? 4 : 3;
        // newest request first: after scrolling, the cells now visible load before
        // the ones scrolled past (those are cancelled when their cell is reused)
        BlockingQueue<Runnable> newestFirst = new LinkedBlockingDeque<>() {
            @Override
            public boolean offer(Runnable r) {
                return super.offerFirst(r);
            }
        };
        executorParallel = new ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS, newestFirst,
                new ThreadFactoryBuilder().setNamePrefix("mediaFileLoaderThread").setDaemon(true).build());
        taskList = new ConcurrentHashMap<>();
    }

    /** TIFF files are read with random access instead of through a JavaFX stream. */
    public static boolean isTiff(MediaFile m) {
        String n = m.getName().toLowerCase();
        return n.endsWith(".tif") || n.endsWith(".tiff");
    }

    /**
     * Kind and number of frames, and the thumbnail if it has to be read with
     * the frame source.
     *
     * @param image the thumbnail, null = load it the usual way
     */
    public record FrameThumbnail(FrameInfo info, Image image) {
    }

    /**
     * For files that can have several frames (HEIF, TIFF, WebP): kind and
     * number of frames; the thumbnail of HEIF files and of animations/pages
     * (HEIF: embedded thumbnail, and JavaFX would decode every frame of a
     * sequence; WebP: the frame composited on the canvas). Shows the frame
     * chosen for editing (MediaFile.getSelectedFrame).
     */
    public static FrameThumbnail readFrameThumbnail(MediaFile m, int size) {
        if (!FrameSource.isCandidate(m.getName())) {
            return new FrameThumbnail(FrameInfo.SINGLE, null);
        }
        try (FrameSource source = FrameSource.open(m.getPathStorage())) {
            FrameInfo info = source.info();
            Image image = null;
            if (info.isMulti() || FrameSource.isHeif(m.getName())) {
                // the frame/page chosen for editing and export, else the first one
                Frame shown = info.isMulti() && m.getSelectedFrame() > 0 ? source.read(m.getSelectedFrame(), size) : null;
                if (shown == null) {
                    shown = source.read(0, size);
                }
                image = shown == null ? null : shown.toFxImage();
            }
            return new FrameThumbnail(info, image);
        } catch (IOException | RuntimeException ex) {
            Logger.getLogger(MediaFileLoader.class.getName()).log(Level.FINE,
                    "Cannot read the frames of " + m.getPathStorage(), ex);
            return new FrameThumbnail(FrameInfo.SINGLE, null);
        }
    }

    /**
     * Loads the thumbnail again if the file now uses another frame/page than
     * the thumbnail shows (chosen in the editor or lighttable, undo). Any
     * thread; the image is changed on the JavaFX thread.
     */
    public static void updateFrameThumbnail(MediaFile m) {
        int frame = m.getSelectedFrame();
        if (!m.getFrameInfo().isMulti() || m.getThumbnailFrame() == frame || m.getImage() == null) {
            return;
        }
        FrameThumbnail ft = readFrameThumbnail(m, THUMBNAIL_SIZE);
        if (ft.image() == null) {
            return;
        }
        javafx.application.Platform.runLater(() -> {
            m.setThumbnailFrame(frame);
            m.setUnModifiyAbleImage(null);      // the grid cell filters the new image
            m.setImage(ft.image());
            m.thumbnailChanged();
        });
    }

    /** Longest side of the thumbnails in the grids. */
    private static final int THUMBNAIL_SIZE = 200;

    private static Image loadFxThumbnail(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase();
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            // the read ends when the task is cancelled (folder changed)
            try (InputStream in = InterruptibleRead.open(file)) {
                return new Image(in, THUMBNAIL_SIZE, THUMBNAIL_SIZE, true, false);
            }
        }
        // not from a stream: some loaders (WebP) give the double resolution for
        // Retina screens only for an URL
        return new Image(file.toUri().toURL().toString(), THUMBNAIL_SIZE, THUMBNAIL_SIZE, true, false, false);
    }

    public void loadImage(MediaFile newMediaItem) {
        Task<Image> task = new Task<Image>() {
            @Override
            public Image call() throws Exception {
                LoadPriority.awaitBackground();
                if (this.isCancelled()) {
                    taskList.remove(newMediaItem.getName());
                    return null;
                }
                // RAW: the same decoder, profile and base look as the editor
                Image raw = EditPipeline.loadRawThumbnail(newMediaItem, THUMBNAIL_SIZE);
                if (raw != null) {
                    taskList.remove(newMediaItem.getName());
                    // the grid cells observe the loading flag: change it on the JavaFX thread
                    javafx.application.Platform.runLater(() -> {
                        newMediaItem.setImage(raw);
                        newMediaItem.setLoading(false);
                    });
                    return raw;
                }
                // loaded in this thread, not in the background: JavaFX would load the
                // thumbnails of all visible cells at once and this pool would not limit them
                final Image image;
                final boolean error;
                Throwable cause = null;
                // animations and pages (HEIF, TIFF, WebP): kind and number of frames for the
                // badge and the player; HEIF thumbnails always come from here (embedded
                // thumbnail, and JavaFX would decode every frame of a sequence)
                FrameThumbnail ft = readFrameThumbnail(newMediaItem, THUMBNAIL_SIZE);
                FrameInfo frames = ft.info();
                Image multi = ft.image();
                final FrameInfo frameInfo = frames;
                if (multi != null) {
                    image = multi;
                    error = false;
                } else if (isTiff(newMediaItem)) {
                    // read from the file, not through JavaFX: its stream buffers the whole file
                    Image tiff = null;
                    try {
                        tiff = TIFFImageLoader.loadScaled(newMediaItem.getPathStorage(), THUMBNAIL_SIZE, THUMBNAIL_SIZE);
                    } catch (IOException | RuntimeException ex) {
                        cause = ex;
                    }
                    image = tiff;
                    error = tiff == null;
                } else {
                    image = loadFxThumbnail(newMediaItem.getPathStorage());
                    error = image.isError();
                    cause = image.getException();
                }
                taskList.remove(newMediaItem.getName());
                // shut down: interrupted, maybe before the task itself was cancelled
                final boolean stopped = this.isCancelled() || executorParallel.isShutdown();
                if (error && !stopped) {
                    Logger.getLogger(MediaFileLoader.class.getName()).log(Level.WARNING,
                            "Cannot load the thumbnail of " + newMediaItem.getPathStorage()
                            + (newMediaItem.isRawImage() ? " (RAW not decoded by LibRaw, JavaFX fallback)" : ""),
                            cause);
                }
                if (error && stopped) {
                    return null;                // stopped while reading, not a broken file: it can be requested again
                }
                final int thumbnailFrame = multi != null && frameInfo.isMulti() ? newMediaItem.getSelectedFrame() : 0;
                javafx.application.Platform.runLater(() -> {
                    newMediaItem.setFrameInfo(frameInfo);
                    newMediaItem.setThumbnailFrame(thumbnailFrame);
                    newMediaItem.setImage(image);
                    newMediaItem.setLoadingError(error);
                    newMediaItem.setLoading(false);
                });
                return image;
            }
        };
        if (newMediaItem.getMediaType() == MediaFile.MediaTypes.IMAGE) {
            if (newMediaItem.getImage() == null) {
                newMediaItem.setImage(task.getValue());
                task.setOnFailed((t) -> {
                    Throwable ex = task.getException();
                    if (executorParallel.isShutdown()) {
                        // interrupted by the shutdown when the folder or module is
                        // changed: no error, the file can be requested again
                        Logger.getLogger(MediaFileLoader.class.getName()).log(Level.FINE,
                                "Stopped loading the thumbnail of " + newMediaItem.getPathStorage(), ex);
                        return;
                    }
                    Logger.getLogger(MediaFileLoader.class.getName()).log(Level.WARNING,
                            "Cannot load the thumbnail of " + newMediaItem.getPathStorage(), ex);
                    newMediaItem.setLoading(false);
                    newMediaItem.setMediaType(MediaFile.MediaTypes.NONE);
                    taskList.remove(newMediaItem.getName());
                });
                if (taskList.get(newMediaItem.getName()) == null) {
                    submit(newMediaItem.getName(), task);
                }
            }
        }
    }

    public void loadVideo(MediaFile fileItem) {
        Task<Media> task = new Task<Media>() {
            @Override
            public Media call() throws Exception {
                Media video = null;
                try {
                    video = new Media(fileItem.getPathStorage().toUri().toURL().toExternalForm());
                    fileItem.setVideoSupported(MediaFile.VideoTypes.SUPPORTED);
                } catch (MediaException e) {
                    if (e.getType() == MediaException.Type.MEDIA_UNSUPPORTED) {
                        fileItem.setVideoSupported(MediaFile.VideoTypes.UNSUPPORTED);
                    }
                } catch (MalformedURLException ex) {
                    Logger.getLogger(MediaLoadingTask.class.getName()).log(Level.SEVERE, null, ex);
                    throw new Exception("Cannot load video '" + fileItem.getPathStorage().toUri().toURL().toString() + "'!");
                }
                return video;
            }
        };
        if (fileItem.getMediaType() == MediaFile.MediaTypes.VIDEO) {
            if (fileItem.getMedia() == null) {
                fileItem.setMedia(task.getValue(), fileItem.getVideoSupported());
                task.setOnSucceeded((t) -> {
                    fileItem.setLoading(false);
                    taskList.remove(fileItem.getName());
                });
                task.setOnFailed((t) -> {
                    fileItem.setLoading(false);
                    fileItem.setMediaType(MediaFile.MediaTypes.NONE);
                    taskList.remove(fileItem.getName());
                });
                if (taskList.get(fileItem.getName()) == null) {
                    submit(fileItem.getName(), task);
                }
            }
        }
    }

    /**
     * Starts the request. After shutdown() (folder closed, app quits) grid cells
     * may still ask for thumbnails from runLater calls already queued: ignored.
     */
    private void submit(String name, Task task) {
        if (executorParallel.isShutdown()) {
            return;
        }
        taskList.put(name, task);
        try {
            executorParallel.submit(task);
        } catch (RejectedExecutionException ex) {
            // shut down between the check and the submit
            taskList.remove(name);
        }
    }

    /**
     * Drops the thumbnail request of a media file a cell does not show any more,
     * if it has not started yet. A started one finishes. JavaFX thread.
     */
    public void cancel(MediaFile m) {
        Task t = taskList.remove(m.getName());
        if (t != null) {
            t.cancel(false);
        }
    }

    public void shutdown() {
        taskList.values().parallelStream().forEach(t -> {
            t.cancel();
        });
        executorParallel.shutdownNow();
        taskList.clear();
    }

    public void cancleTasks() {
        Thread.ofVirtual().start(() -> {
            taskList.values().parallelStream().forEach(t -> {
                t.cancel();
            });
            Stream<Task> filter = taskList.values().parallelStream().filter((k) -> k.isCancelled());
            taskList.values().removeAll(filter.toList());
        });
        //executorParallel.shutdownNow();
    }
}
