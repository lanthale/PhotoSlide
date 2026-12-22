package org.photoslide.mediapicker;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.photoslide.browsercollections.FilenameComparator;
import org.photoslide.browsercollections.PathItem;
import org.photoslide.browsercollections.library.Libraries;
import org.photoslide.datamodel.FileTypes;
import org.photoslide.datamodel.MediaFile;

/**
 * Reads the media files of a folder or of an album of a photo library, for
 * the modules that choose them in a {@link ReadOnlyCollectionTree}. All
 * methods access the file system: not on the JavaFX thread.
 */
public final class MediaFileReader {

    private static final Logger LOG = Logger.getLogger(MediaFileReader.class.getName());

    private MediaFileReader() {
    }

    /**
     * The photos (and videos) of the folder by name, or of the album in its order.
     *
     * @param cancelled checked between the files: true returns what was read so far
     * @param create the media file of a path; the second argument are the
     * names of the edit files of the folder, null if they are not known (see
     * {@link #read})
     */
    public static List<MediaFile> list(PathItem item, boolean withVideos, BooleanSupplier cancelled,
            BiFunction<Path, Set<String>, MediaFile> create) throws IOException {
        return list(item.getFilePath(), item.getLibraryNode() != null, withVideos, cancelled, create);
    }

    /** @param library the path is an album of a photo library, not a folder */
    public static List<MediaFile> list(Path path, boolean library, boolean withVideos, BooleanSupplier cancelled,
            BiFunction<Path, Set<String>, MediaFile> create) throws IOException {
        List<MediaFile> result = new ArrayList<>();
        if (library) {
            Libraries.NodeRef ref = Libraries.nodeOf(path);
            if (ref == null) {
                return result;
            }
            for (Path p : ref.provider().assets(ref.nodeId())) {
                if (cancelled.getAsBoolean()) {
                    return result;
                }
                if (accepted(p.getFileName().toString(), withVideos)) {
                    MediaFile m = create.apply(p, null);
                    m.setLibraryName(ref.provider().displayName(p));
                    result.add(m);
                }
            }
            return result;
        }
        // names only, like the lighttable: every further access per
        // file is a round trip on a network share
        List<Path> files = new ArrayList<>();
        Set<String> editFileNames = new HashSet<>();
        try (DirectoryStream<Path> s = Files.newDirectoryStream(path)) {
            for (Path p : s) {
                if (cancelled.getAsBoolean()) {
                    return result;
                }
                String name = p.getFileName().toString();
                String lower = name.toLowerCase();
                if (lower.endsWith(".xmp") || lower.endsWith(".edit")) {
                    editFileNames.add(lower);
                } else if (!name.startsWith(".") && accepted(name, withVideos)) {
                    files.add(p);
                }
            }
        }
        files.sort(new FilenameComparator());
        for (Path p : files) {
            if (cancelled.getAsBoolean()) {
                return result;
            }
            result.add(create.apply(p, editFileNames));
        }
        return result;
    }

    private static boolean accepted(String name, boolean withVideos) {
        return FileTypes.isValidImage(name) || (withVideos && isVideo(name));
    }

    private static boolean isVideo(String name) {
        return FileTypes.isValidType(name) && FileTypes.isValidVideo(name);
    }

    /**
     * A new media file with its edits.
     *
     * @param editFileNames the names of the edit files of the folder if it
     * was listed (lower case), else null
     */
    public static MediaFile read(Path p, Set<String> editFileNames) {
        MediaFile m = new MediaFile();
        m.setName(p.getFileName().toString());
        m.setPathStorage(p);
        m.setMediaType(isVideo(m.getName()) ? MediaFile.MediaTypes.VIDEO : MediaFile.MediaTypes.IMAGE);
        try {
            if (editFileNames == null) {
                m.readEdits();
            } else {
                m.readEdits(editFileNames);
            }
        } catch (RuntimeException ex) {
            LOG.log(Level.FINE, "No edits for " + p, ex);
        }
        if (Thread.currentThread().isInterrupted()) {
            // stopped while reading: the edits may be missing, do not keep it
            throw new CancellationException("Reading stopped: " + p);
        }
        return m;
    }
}
