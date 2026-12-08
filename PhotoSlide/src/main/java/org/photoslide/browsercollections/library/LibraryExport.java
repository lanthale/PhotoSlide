package org.photoslide.browsercollections.library;

import java.io.IOException;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import org.photoslide.Utility;
import org.photoslide.datamodel.XmpSidecar;

/**
 * Copies files of a photo library out of the library: under their original
 * file name (the library stores them under an id) and together with the
 * sidecars PhotoSlide keeps for them in the application folder, renamed to
 * match. The library itself is only read.
 */
public final class LibraryExport {

    private static final Logger LOG = Logger.getLogger(LibraryExport.class.getName());
    private static final String EDIT_PREFIX = "Ω_";
    /** staging folders of the clipboard older than this are removed */
    private static final Duration STAGING_KEEP = Duration.ofDays(1);

    private LibraryExport() {
    }

    /**
     * A folder name for a node of a library: its name without the count
     * suffix of years and months ("2023 (412)") and without characters that
     * are not allowed in file names.
     */
    public static String folderName(String nodeName) {
        String name = nodeName == null ? "" : nodeName.replaceAll("\\s*\\(\\d+\\)$", "");
        name = sanitize(name).strip();
        return name.isEmpty() ? "Photos" : name;
    }

    /**
     * Copies an image of a library and its sidecars into the folder, the
     * image under its original name (or its own name if that is not known),
     * with the extension of the file actually copied: it may be a local
     * preview instead of the original. Names used before in the same copy
     * ({@code used}, lower case base names) get a suffix "_1", "_2", ...
     *
     * @return the copied files, the image first
     */
    public static List<Path> copyWithOriginalName(Path image, String originalName, Path folder,
            Set<String> used, CopyOption... options) throws IOException {
        String base = uniqueBase(baseName(image, originalName), used);
        String fileName = image.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String extension = dot > 0 ? fileName.substring(dot) : "";
        List<Path> copied = new ArrayList<>(3);
        Path target = folder.resolve(base + extension);
        Files.copy(image, target, options);
        copied.add(target);
        for (Path sidecar : XmpSidecar.existingSidecars(image)) {
            String sidecarName = sidecar.getFileName().toString();
            Path sidecarTarget = sidecarName.startsWith(EDIT_PREFIX)
                    ? folder.resolve(EDIT_PREFIX + base + ".edit")
                    : folder.resolve(base + ".xmp");
            Files.copy(sidecar, sidecarTarget, options);
            copied.add(sidecarTarget);
        }
        return copied;
    }

    /**
     * A new, empty folder in the application data for files of a library
     * put on the clipboard. Folders of earlier copies older than a day are
     * removed (the clipboard may still point to the recent ones).
     */
    public static Path newStagingFolder() throws IOException {
        Path base = Path.of(Utility.getAppData(), "library-export");
        Files.createDirectories(base);
        removeOldStaging(base);
        Path folder = base.resolve(Long.toString(System.currentTimeMillis()));
        for (int i = 1; Files.exists(folder); i++) {
            folder = base.resolve(System.currentTimeMillis() + "-" + i);
        }
        return Files.createDirectories(folder);
    }

    /** Copy options for an export: replace, keep the dates of the file. */
    public static CopyOption[] defaultOptions() {
        return new CopyOption[]{StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES};
    }

    private static void removeOldStaging(Path base) {
        Instant limit = Instant.now().minus(STAGING_KEEP);
        try (Stream<Path> folders = Files.list(base)) {
            for (Path folder : folders.toList()) {
                FileTime modified = Files.getLastModifiedTime(folder);
                if (modified.toInstant().isBefore(limit)) {
                    deleteTree(folder);
                }
            }
        } catch (IOException ex) {
            LOG.log(Level.FINE, "Cannot clean the library export folder", ex);
        }
    }

    private static void deleteTree(Path folder) throws IOException {
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    private static String baseName(Path image, String originalName) {
        String name = originalName != null && !originalName.isBlank() ? originalName : image.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        base = sanitize(base).strip();
        return base.isEmpty() ? "image" : base;
    }

    private static String uniqueBase(String base, Set<String> used) {
        String candidate = base;
        for (int i = 1; !used.add(candidate.toLowerCase(Locale.ROOT)); i++) {
            candidate = base + "_" + i;
        }
        return candidate;
    }

    private static String sanitize(String name) {
        return name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
    }
}
