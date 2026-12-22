package org.photoslide.slideshow;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.photoslide.datamodel.InterruptibleRead;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.XmpSidecar;
import org.photoslide.editpipeline.EditPipeline;
import org.photoslide.editpipeline.LoadPriority;

/**
 * Local copies of the photos of a slideshow, finished (developed, with all
 * edits) in the size of the screen: RAW, edited and big photos and photos on
 * a network drive are read only once.
 *
 * A copy is named {@code <hash of the path>-<hash of the state>.jpg}; the
 * state is the size and time of the photo and its sidecar and the size of the
 * copy. If the photo cannot be reached, any copy of it is used.
 */
final class SlideCache {

    private static final Logger LOG = Logger.getLogger(SlideCache.class.getName());
    private static final int MIN_SIZE = 3840;
    private static final float QUALITY = 0.92f;
    private static final String PART = ".part";

    /** long side of the copies */
    private final int size;
    private volatile Path folder;
    /** read: a copy is written; write: the folder is renamed or deleted */
    private final ReentrantReadWriteLock folderLock = new ReentrantReadWriteLock();
    private final Map<String, Object> photoLocks = new ConcurrentHashMap<>();

    // the background work
    private final BiConsumer<Integer, Integer> onProgress;
    private final Object fillLock = new Object();
    private Thread filler;
    private boolean paused;
    private volatile boolean stopped;

    /** @param onProgress called on the JavaFX thread: how many of the photos are ready, of how many that need a copy */
    SlideCache(int screenSize, BiConsumer<Integer, Integer> onProgress) {
        this.size = Math.max(MIN_SIZE, screenSize);
        this.onProgress = onProgress;
    }

    /** Runs a change of the folder (rename, delete) while no copy is written, then uses the new folder. */
    void changeFolder(FolderChange change, Path newFolder) throws IOException {
        folderLock.writeLock().lock();
        try {
            change.run();
            folder = newFolder;
        } finally {
            folderLock.writeLock().unlock();
        }
    }

    /** see {@link #changeFolder} */
    interface FolderChange {

        void run() throws IOException;
    }

    // ---------------------------------------------------------------- one photo

    private static String hash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 10);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String prefix(Path photo) {
        return hash(photo.toString()) + "-";
    }

    /** The name of the copy of the photo as it is now; throws if the photo cannot be reached. */
    private String copyName(Path photo) throws IOException {
        StringBuilder state = new StringBuilder().append(size);
        List<Path> files = new ArrayList<>(List.of(photo));
        files.addAll(XmpSidecar.existingSidecars(photo));
        for (Path f : files) {
            BasicFileAttributes a = Files.readAttributes(f, BasicFileAttributes.class);
            state.append('|').append(a.size()).append('|').append(a.lastModifiedTime().toMillis());
        }
        return prefix(photo) + hash(state.toString()) + ".jpg";
    }

    /** The local copy of the photo, null if there is none. Not on the JavaFX thread. */
    Path find(MediaFile m) {
        Path dir = folder;
        if (dir == null) {
            return null;
        }
        Path photo = m.getPathStorage();
        try {
            Path copy = dir.resolve(copyName(photo));
            return Files.isRegularFile(copy) ? copy : null;
        } catch (IOException ex) {
            return findAny(photo);
        }
    }

    /** Any copy of the photo, without access to the photo. */
    Path findAny(Path photo) {
        Path dir = folder;
        if (dir == null || !Files.isDirectory(dir)) {
            return null;
        }
        try (Stream<Path> s = Files.list(dir)) {
            String prefix = prefix(photo);
            return s.filter(p -> p.getFileName().toString().startsWith(prefix) && p.toString().endsWith(".jpg"))
                    .findFirst().orElse(null);
        } catch (IOException ex) {
            return null;
        }
    }

    static boolean isEdited(MediaFile m) {
        return !m.getFilterListWithoutImageData().isEmpty() || m.getCropView() != null
                || (m.getGeometry() != null && !m.getGeometry().isIdentity())
                || m.getRotationAngleProperty().get() % 360 != 0 || m.getSelectedFrame() > 0;
    }

    /** JavaFX can show the file as it is, fast. */
    private static boolean isDirect(MediaFile m) {
        String n = m.getName().toLowerCase(Locale.ROOT);
        return (n.endsWith(".jpg") || n.endsWith(".jpeg")) && !isEdited(m);
    }

    /** A small photo on a local disk needs no copy. */
    private boolean needsCopy(MediaFile m) {
        if (!isDirect(m) || isRemote(m.getPathStorage())) {
            return true;
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(m.getPathStorage().toFile())) {
            Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) {
                return true;
            }
            ImageReader r = readers.next();
            try {
                r.setInput(in, true, true);
                return Math.max(r.getWidth(0), r.getHeight(0)) > size;
            } finally {
                r.dispose();
            }
        } catch (IOException | RuntimeException ex) {
            return true;
        }
    }

    private static boolean isRemote(Path p) {
        if (p.toString().startsWith("\\\\")) {
            return true;
        }
        try {
            String type = Files.getFileStore(p).type().toLowerCase(Locale.ROOT);
            return type.matches(".*(smb|cifs|nfs|afp|webdav|davfs|sshfs|9p).*");
        } catch (IOException | RuntimeException ex) {
            return true;
        }
    }

    /**
     * The finished photo, at most maxSize pixels on its long side: from the
     * local copy, or from the photo itself. What takes long to develop is
     * kept as a copy. Ends early if the thread is interrupted.
     */
    Image load(MediaFile m, int maxSize) throws IOException {
        Path copy = find(m);
        if (copy == null && !isDirect(m)) {
            copy = create(m);
        }
        Path file = copy != null ? copy : m.getPathStorage();
        Image img;
        try (InputStream in = InterruptibleRead.open(file)) {
            img = new Image(in, maxSize, maxSize, true, true);
        }
        if (img.isError()) {
            if (copy != null) {
                Files.deleteIfExists(copy);               // damaged: made again next time
            }
            throw new IOException("Cannot load " + file, img.getException());
        }
        return img;
    }

    /** Makes the copy, if no other thread did meanwhile. */
    private Path create(MediaFile m) throws IOException {
        Object lock = photoLocks.computeIfAbsent(m.getPathStorage().toString(), k -> new Object());
        synchronized (lock) {
            Path existing = find(m);
            if (existing != null) {
                return existing;
            }
            String name = copyName(m.getPathStorage());
            BufferedImage img = rgb(EditPipeline.renderFinalUncached(m, size));
            folderLock.readLock().lock();
            try {
                Path dir = folder;
                if (dir == null || Thread.currentThread().isInterrupted()) {
                    throw new java.io.InterruptedIOException("Slideshow closed");
                }
                Files.createDirectories(dir);
                removeCopies(dir, prefix(m.getPathStorage()));
                Path target = dir.resolve(name);
                // the export of a movie may make the same copy
                Path part = dir.resolve(name + "-" + Thread.currentThread().threadId() + PART);
                try {
                    write(img, part);
                    Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(part);
                }
                return target;
            } finally {
                folderLock.readLock().unlock();
            }
        }
    }

    private static void removeCopies(Path dir, String prefix) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : s.filter(p -> p.getFileName().toString().startsWith(prefix)).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    /** JPEG knows no alpha channel. */
    static BufferedImage rgb(Image fx) {
        BufferedImage src = SwingFXUtils.fromFXImage(fx, null);
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    static void write(BufferedImage img, Path file) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(file.toFile())) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(QUALITY);
            writer.setOutput(out);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    // ---------------------------------------------------------------- all photos, in the background

    /** Makes the missing copies of the photos in this order; ends what was done before. */
    void fill(List<MediaFile> photos) {
        synchronized (fillLock) {
            if (stopped) {
                return;
            }
            if (filler != null) {
                filler.interrupt();
            }
            List<MediaFile> work = List.copyOf(photos);
            Thread before = filler;
            filler = Thread.ofPlatform().daemon().name("slideshowCache").start(() -> {
                try {
                    if (before != null) {
                        before.join();
                    }
                    fillAll(work);
                } catch (InterruptedException ex) {
                    // another folder, or the module was left
                } catch (IOException | RuntimeException ex) {
                    LOG.log(Level.WARNING, "Cannot make local copies of the slideshow", ex);
                }
            });
        }
    }

    private void fillAll(List<MediaFile> photos) throws InterruptedException, IOException {
        List<MediaFile> missing = new ArrayList<>();
        Set<String> prefixes = new HashSet<>();
        int total = 0;
        for (MediaFile m : photos) {
            checkStopped();
            prefixes.add(prefix(m.getPathStorage()));
            if (find(m) != null) {
                total++;
            } else if (needsCopy(m)) {
                total++;
                missing.add(m);
            }
        }
        prune(prefixes);
        int ready = total - missing.size();
        report(ready, total);
        for (MediaFile m : missing) {
            awaitFree();
            try {
                create(m);
                report(++ready, total);
            } catch (IOException | RuntimeException ex) {
                checkStopped();
                LOG.log(Level.WARNING, "No local copy of " + m.getPathStorage(), ex);
                report(ready, --total);                   // a broken photo is not waited for
            }
        }
    }

    private void checkStopped() throws InterruptedException {
        if (stopped || Thread.interrupted()) {
            throw new InterruptedException();
        }
    }

    /** A running show and the photo the user waits for come first. */
    private void awaitFree() throws InterruptedException {
        LoadPriority.awaitBackground();
        synchronized (fillLock) {
            while (paused) {
                fillLock.wait();
            }
        }
        checkStopped();
    }

    void setPaused(boolean paused) {
        synchronized (fillLock) {
            this.paused = paused;
            fillLock.notifyAll();
        }
    }

    private void report(int ready, int total) {
        Platform.runLater(() -> {
            if (!stopped) {
                onProgress.accept(ready, total);
            }
        });
    }

    /** Deletes copies of photos that are not in the event any more. */
    private void prune(Set<String> prefixes) throws IOException {
        folderLock.readLock().lock();
        try {
            Path dir = folder;
            if (dir == null || !Files.isDirectory(dir)) {
                return;
            }
            try (Stream<Path> s = Files.list(dir)) {
                for (Path p : s.toList()) {
                    String n = p.getFileName().toString();
                    int dash = n.indexOf('-');
                    if (n.endsWith(".jpg") && dash > 0 && !prefixes.contains(n.substring(0, dash + 1))) {
                        Files.deleteIfExists(p);
                    }
                }
            }
        } finally {
            folderLock.readLock().unlock();
        }
    }

    /** Ends the background work; a copy being made is dropped. */
    void stopFill() {
        synchronized (fillLock) {
            if (filler != null) {
                filler.interrupt();
            }
        }
    }

    void shutdown() {
        stopped = true;
        stopFill();
    }

    /** Bytes of the local copies in a folder. */
    static long bytes(Path dir) {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.mapToLong(p -> p.toFile().length()).sum();
        } catch (IOException ex) {
            return 0;
        }
    }
}
