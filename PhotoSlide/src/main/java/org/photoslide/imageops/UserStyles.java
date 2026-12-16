package org.photoslide.imageops;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.photoslide.Utility;
import org.photoslide.datamodel.XmpSidecar;
import org.photoslide.imageops.mask.Region;

/**
 * The styles the user saved (LightZone's own templates): one XMP file per
 * style in the "styles" folder of the application data, with the tools in
 * the same format as the sidecars. Saved styles act on the whole image:
 * areas are not stored, colour selections are.
 */
public final class UserStyles {

    private static final Logger LOG = Logger.getLogger(UserStyles.class.getName());
    private static final String EXT = ".xmp";

    private UserStyles() {
    }

    private static Path folder() {
        return Path.of(Utility.getAppData(), "styles");
    }

    /** File name of a style name (characters not allowed in file names replaced). */
    public static String fileName(String name) {
        return name.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
    }

    /** true if a style with this name is saved. */
    public static boolean exists(String name) {
        return Files.isRegularFile(folder().resolve(fileName(name) + EXT));
    }

    /** Names of the saved styles, sorted. */
    public static List<String> names() {
        List<String> names = new ArrayList<>();
        Path dir = folder();
        if (!Files.isDirectory(dir)) {
            return names;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*" + EXT)) {
            for (Path p : files) {
                String n = p.getFileName().toString();
                names.add(n.substring(0, n.length() - EXT.length()));
            }
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot list the saved styles", ex);
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /**
     * The tools of a saved style, each supplier creates new instances.
     * Empty if the file cannot be read.
     */
    public static List<Supplier<AbstractImageFilter>> tools(String name) {
        List<Supplier<AbstractImageFilter>> result = new ArrayList<>();
        try {
            List<ImageFilter> tools = XmpSidecar.readTools(folder().resolve(fileName(name) + EXT));
            tools.sort(Comparator.comparingInt(ImageFilter::getPosition));
            for (ImageFilter f : tools) {
                if (f instanceof AbstractImageFilter a) {
                    result.add(() -> {
                        try {
                            return (AbstractImageFilter) a.clone();
                        } catch (CloneNotSupportedException ex) {
                            throw new IllegalStateException(ex);
                        }
                    });
                }
            }
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot read the style " + name, ex);
        }
        return result;
    }

    /** Saves (or replaces) the style with copies of the tools, without their areas. */
    public static void save(String name, List<AbstractImageFilter> tools) throws IOException {
        List<ImageFilter> copies = new ArrayList<>();
        int position = 0;
        for (AbstractImageFilter t : tools) {
            try {
                AbstractImageFilter c = (AbstractImageFilter) t.clone();
                c.setRegion(Region.EMPTY);
                c.setPosition(position++);
                copies.add(c);
            } catch (CloneNotSupportedException ex) {
                throw new IOException(ex);
            }
        }
        XmpSidecar.writeTools(folder().resolve(fileName(name) + EXT), copies);
    }

    public static void delete(String name) throws IOException {
        Files.deleteIfExists(folder().resolve(fileName(name) + EXT));
    }

    public static void rename(String oldName, String newName) throws IOException {
        Files.move(folder().resolve(fileName(oldName) + EXT), folder().resolve(fileName(newName) + EXT));
    }
}
