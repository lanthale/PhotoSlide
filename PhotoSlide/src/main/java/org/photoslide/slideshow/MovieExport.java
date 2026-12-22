package org.photoslide.slideshow;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import org.photoslide.BackgroundPause;
import org.photoslide.I18n;
import org.photoslide.ThreadFactoryBuilder;
import org.photoslide.movie.MovieSource;
import org.photoslide.movie.MovieWriter;
import org.photoslide.movie.Yuv;
import org.photoslide.slideshow.SlideshowPlayer.Slide;

/**
 * Writes a slideshow as a movie, in the background: with the same slides,
 * transitions and lengths as the live show, not in real time. It keeps no
 * reference to the slideshow module, which may be left meanwhile. The result
 * is the number of slides that had to be left out.
 */
final class MovieExport extends Task<Integer> {

    private static final Logger LOG = Logger.getLogger(MovieExport.class.getName());
    private static final int FPS = MovieSettings.FPS;
    private static final int SAMPLES = MovieWriter.SAMPLE_RATE / FPS;
    private static final short[] SILENCE = new short[SAMPLES * 2];
    /** one movie after the other */
    private static ExecutorService executor;
    private static volatile MovieExport running;

    private final List<Slide> slides;
    private final SlideshowModel show;
    private final MovieSettings settings;
    private final SlideCache cache;
    private final double seconds;
    private final int w;
    private final int h;
    private final ExecutorService loader;
    private final BufferedImage canvas;
    private MovieWriter writer;
    private boolean sound;
    private long frames;

    /** @param seconds the expected length, negative = not known */
    MovieExport(List<Slide> slides, SlideshowModel show, MovieSettings settings, Path cacheFolder, double seconds) {
        this.slides = List.copyOf(slides);
        this.show = show.copy();
        this.settings = settings;
        this.seconds = seconds;
        this.w = settings.width();
        this.h = settings.height();
        this.canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        // of its own: the module may show another slideshow meanwhile
        this.cache = new SlideCache(0, (a, b) -> {
        });
        try {
            cache.changeFolder(() -> {
            }, cacheFolder);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);          // nothing is done that could fail
        }
        loader = Executors.newSingleThreadExecutor(new ThreadFactoryBuilder().setNamePrefix("movieLoader").setDaemon(true).build());
        updateTitle(I18n.t("slideshowView.movieTitle", settings.file().getFileName()));
        updateMessage(I18n.t("slideshowView.moviePreparing"));
    }

    void start() {
        synchronized (MovieExport.class) {
            if (executor == null) {
                executor = Executors.newSingleThreadExecutor(new ThreadFactoryBuilder().setNamePrefix("movieExport").setDaemon(true).build());
            }
        }
        executor.submit(this);
    }

    /** The program ends: stops the movie and waits a moment until its unfinished file is deleted. */
    static void stopAll() {
        ExecutorService e = executor;
        if (e == null) {
            return;
        }
        MovieExport r = running;
        if (r != null) {
            r.cancel(true);
        }
        e.shutdownNow();
        try {
            e.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    protected Integer call() throws Exception {
        running = this;
        Path target = settings.file();
        Path part = target.resolveSibling(target.getFileName() + ".part");
        try {
            sound = slides.stream().anyMatch(s -> s.media().isVideoFile());
            writer = new MovieWriter(part, settings.codec(), w, h, FPS, sound);
            int leftOut = write();
            if (frames == 0) {
                throw new IOException(I18n.t("slideshowView.nothingShown"));
            }
            writer.finish();
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
            return leftOut;
        } catch (LinkageError ex) {
            throw new IOException(ex.getMessage(), ex);
        } finally {
            if (writer != null) {
                writer.close();
            }
            loader.shutdownNow();
            Files.deleteIfExists(part);
            running = null;
        }
    }

    // ---------------------------------------------------------------- the slides

    /** A slide ready to be shown: a photo, or a video with its first picture. */
    private final class Loaded implements AutoCloseable {

        /** the photo or first picture, RGB, in the size of the movie */
        private final BufferedImage picture;
        private byte[] first;
        private MovieSource video;
        private MovieSource audio;

        Loaded(Slide s) throws IOException, InterruptedException {
            if (!s.media().isVideoFile()) {
                Image img = cache.load(s.media(), Math.max(w, h));
                picture = s.title() ? titleSlide(img) : fit(SwingFXUtils.fromFXImage(img, null));
                return;
            }
            Path file = s.media().getPathStorage();
            try {
                int turned = (int) Math.round(s.media().getRotationAngleProperty().get() / 90) * 90;
                video = MovieSource.pictures(file, w, h, FPS, turned);
                audio = MovieSource.sound(file);
                first = video.nextPicture();
                if (first == null) {
                    throw new IOException("No pictures in " + file);
                }
                picture = picture(first);
            } catch (IOException | RuntimeException ex) {
                close();
                throw ex;
            }
        }

        @Override
        public void close() {
            if (video != null) {
                video.close();
            }
            if (audio != null) {
                audio.close();
            }
        }
    }

    private int write() throws IOException, InterruptedException {
        int leftOut = 0;
        BufferedImage before = null;
        CompletableFuture<Loaded> next = load(0);
        try {
            for (int i = 0; i < slides.size(); i++) {
                Loaded slide;
                try {
                    slide = next.join();
                } catch (CompletionException ex) {
                    checkStopped();
                    LOG.log(Level.WARNING, "Slide left out of the movie: " + slides.get(i).media().getPathStorage(), ex.getCause());
                    leftOut++;
                    next = load(i + 1);
                    continue;
                }
                next = load(i + 1);
                try (slide) {
                    if (before != null) {
                        transition(before, slide.picture);
                    }
                    before = slide.video == null ? photo(slide.picture) : video(slide);
                }
            }
            return leftOut;
        } finally {
            next.thenAccept(l -> {
                if (l != null) {
                    l.close();
                }
            });
        }
    }

    /** The next slide is loaded while the one before is written. */
    private CompletableFuture<Loaded> load(int index) {
        if (index >= slides.size()) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                return new Loaded(slides.get(index));
            } catch (IOException ex) {
                throw new CompletionException(ex);
            } catch (InterruptedException ex) {
                throw new CancellationException();
            }
        }, loader);
    }

    private BufferedImage photo(BufferedImage picture) throws IOException, InterruptedException {
        writer.setPicture(Yuv.fromRgb(pixels(picture), w, h));
        for (int i = 0; i < show.seconds * FPS; i++) {
            still(SILENCE);
        }
        return picture;
    }

    /** @return the last picture */
    private BufferedImage video(Loaded v) throws IOException, InterruptedException {
        short[] stereo = new short[SAMPLES * 2];
        writer.setPicture(v.first);
        still(sound(v, stereo));
        while (v.video.copyPicture(writer)) {
            written(sound(v, stereo));
            checkStopped();
        }
        return picture(v.video.lastPicture());
    }

    private short[] sound(Loaded v, short[] stereo) throws IOException {
        if (v.audio == null) {
            return SILENCE;
        }
        v.audio.nextSound(stereo);
        return stereo;
    }

    private void transition(BufferedImage before, BufferedImage after) throws IOException, InterruptedException {
        SlideTransition t = show.transition.pick();
        int n = (int) Math.round(t.seconds() * FPS);
        for (int i = 0; i < n; i++) {
            SlideTransition.Frame f = t.at((i + 0.5) / n);
            Graphics2D g = canvas.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(java.awt.Color.BLACK);
            g.fillRect(0, 0, w, h);
            draw(g, before, f.out());
            draw(g, after, f.in());
            g.dispose();
            writer.setPicture(Yuv.fromRgb(pixels(canvas), w, h));
            still(SILENCE);
        }
    }

    /** Like SlideshowPlayer.SlideNode.apply(). */
    private void draw(Graphics2D g, BufferedImage img, SlideTransition.Look l) {
        if (l.opacity() <= 0 || l.visible() <= 0) {
            return;
        }
        AffineTransform saved = g.getTransform();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, l.opacity())));
        g.translate(l.x() * w, 0);
        g.translate(w / 2.0, h / 2.0);
        g.scale(l.scale(), l.scale());
        g.translate(-w / 2.0, -h / 2.0);
        if (l.visible() < 1) {
            g.setClip(0, 0, (int) Math.round(l.visible() * w), h);
        }
        g.drawImage(img, 0, 0, null);
        g.setClip(null);
        g.setTransform(saved);
    }

    // ---------------------------------------------------------------- pictures

    /** Writes the picture that was set in the writer. */
    private void still(short[] stereo) throws IOException, InterruptedException {
        writer.writePicture();
        written(stereo);
        checkStopped();
    }

    private void written(short[] stereo) throws IOException {
        if (sound) {
            writer.writeSound(stereo, SAMPLES);
        }
        frames++;
        if (frames % 10 == 0) {
            if (seconds > 0) {
                updateProgress(Math.min(frames, seconds * FPS), seconds * FPS);
            }
            updateMessage(I18n.t("slideshowView.movieWriting", SlideshowTiming.format((double) frames / FPS),
                    seconds > 0 ? SlideshowTiming.format(seconds) : "?"));
        }
    }

    /** Ends a cancelled export; a running show comes first. */
    private void checkStopped() throws InterruptedException {
        if (BackgroundPause.isPaused()) {
            BackgroundPause.awaitResumed(this::isCancelled);
        }
        if (isCancelled() || Thread.interrupted()) {
            throw new InterruptedException();
        }
    }

    private static int[] pixels(BufferedImage img) {
        return ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    }

    private BufferedImage picture(byte[] yuv) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Yuv.toRgb(yuv, w, h, pixels(img));
        return img;
    }

    /** The photo wholly visible on black. */
    private BufferedImage fit(BufferedImage photo) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        double s = Math.min((double) w / photo.getWidth(), (double) h / photo.getHeight());
        int pw = (int) Math.round(photo.getWidth() * s);
        int ph = (int) Math.round(photo.getHeight() * s);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(photo, (w - pw) / 2, (h - ph) / 2, pw, ph, null);
        g.dispose();
        return img;
    }

    /** The title slide exactly as in the show: drawn by JavaFX. */
    private BufferedImage titleSlide(Image photo) throws IOException, InterruptedException {
        FutureTask<BufferedImage> f = new FutureTask<>(() -> {
            SlideView v = new SlideView(new ImageView(photo), 0, show);
            v.resize(w, h);
            new Scene(v, w, h, Color.BLACK);
            v.layout();
            javafx.scene.SnapshotParameters p = new javafx.scene.SnapshotParameters();
            p.setFill(Color.BLACK);
            p.setViewport(new javafx.geometry.Rectangle2D(0, 0, w, h));
            return SwingFXUtils.fromFXImage(v.snapshot(p, null), null);
        });
        Platform.runLater(f);
        try {
            return fit(f.get());
        } catch (ExecutionException ex) {
            throw new IOException("Cannot draw the title slide", ex.getCause());
        }
    }
}
