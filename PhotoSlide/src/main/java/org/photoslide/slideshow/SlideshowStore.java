package org.photoslide.slideshow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;
import java.util.stream.Stream;
import org.photoslide.I18n;
import org.photoslide.Utility;

/**
 * The slideshows in "slideshows" of the app data folder: a folder each with
 * the title of the show as its name, holding the show (slideshow.json), its
 * unsaved changes (draft.json) and the local copies of its photos (cache,
 * see SlideCache). A show without title is in the folder "Unbenannt".
 */
public final class SlideshowStore {

    private static final Logger LOG = Logger.getLogger(SlideshowStore.class.getName());
    public static final String UNNAMED = "Unbenannt";
    private static final String SHOW = "slideshow.json";
    private static final String DRAFT = "draft.json";
    private static final String CACHE = "cache";
    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private final Path root;

    public SlideshowStore() {
        this(Path.of(Utility.getAppData(), "slideshows"));
    }

    SlideshowStore(Path root) {
        this.root = root;
    }

    /** The title as a folder name for all file systems. */
    static String folderName(String title) {
        if (title == null) {
            return UNNAMED;
        }
        String s = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
        s = s.replaceAll("^\\.+|[. ]+$", "_");
        if (s.length() > 120) {
            s = s.substring(0, 120).strip();
        }
        if (s.toUpperCase(Locale.ROOT).matches("(CON|PRN|AUX|NUL|COM\\d|LPT\\d)(\\..*)?")) {
            s = "_" + s;
        }
        return s.isEmpty() ? "_" : s;
    }

    public Path folder(String name) {
        return root.resolve(folderName(name));
    }

    public Path cacheFolder(String name) {
        return folder(name).resolve(CACHE);
    }

    /** The picture of the map slide of the show (see MapSlide); does not have to exist. */
    public Path mapFile(String name) {
        return folder(name).resolve("map.jpg");
    }

    /** The title cannot be used: it stands for shows without title. */
    public static boolean isReserved(String name) {
        return folderName(name).equalsIgnoreCase(UNNAMED);
    }

    public boolean exists(String name) {
        return Files.exists(folder(name));
    }

    /** True if both titles have the same folder (also on a file system that ignores the case). */
    public boolean sameFolder(String a, String b) {
        Path pa = folder(a);
        Path pb = folder(b);
        try {
            return pa.equals(pb) || (Files.exists(pa) && Files.exists(pb) && Files.isSameFile(pa, pb));
        } catch (IOException ex) {
            return false;
        }
    }

    /** The titles of the saved shows. */
    public List<String> names() {
        List<String> result = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            return result;
        }
        try (Stream<Path> dirs = Files.list(root)) {
            dirs.filter(d -> !d.getFileName().toString().equalsIgnoreCase(UNNAMED)).forEach(d -> {
                SlideshowModel m = read(d.resolve(SHOW));
                if (m != null && m.name != null) {
                    result.add(m.name);
                }
            });
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot list the slideshows", ex);
        }
        result.sort(Comparator.comparing(s -> s, Collator.getInstance(I18n.locale())));
        return result;
    }

    /** The show with its unsaved changes, null if it does not exist. */
    public SlideshowModel load(String name) {
        SlideshowModel draft = read(folder(name).resolve(DRAFT));
        return draft != null ? draft : read(folder(name).resolve(SHOW));
    }

    private static SlideshowModel read(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return MAPPER.readValue(file.toFile(), SlideshowModel.class);
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot read the slideshow " + file, ex);
            return null;
        }
    }

    public void save(SlideshowModel m) throws IOException {
        m.changed = false;
        write(m, folder(m.name).resolve(SHOW));
        Files.deleteIfExists(folder(m.name).resolve(DRAFT));
    }

    /** Keeps the changes that were not saved, for the next time the module is used. */
    public void saveDraft(SlideshowModel m) throws IOException {
        if (m.name == null) {
            write(m, folder(null).resolve(SHOW));
        } else if (m.changed) {
            write(m, folder(m.name).resolve(DRAFT));
        }
    }

    public void discardDraft(SlideshowModel m) throws IOException {
        if (m.name != null) {
            Files.deleteIfExists(folder(m.name).resolve(DRAFT));
        }
    }

    /** First into a temporary file: a crash leaves the old one. */
    private static void write(SlideshowModel m, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        MAPPER.writeValue(tmp.toFile(), m);
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * Gives the folder of a show (null: the one without title) another
     * title; its local copies stay. A show that has the title is replaced.
     */
    public void rename(String from, String to) throws IOException {
        Path source = folder(from);
        Path target = folder(to);
        if (source.equals(target)) {
            return;
        }
        if (!sameFolder(from, to)) {
            delete(to);
        }
        if (Files.exists(source)) {
            Files.move(source, target);
        }
    }

    /** Deletes the folder of the show, never its photos. */
    public void delete(String name) throws IOException {
        deleteFolder(folder(name));
    }

    static void deleteFolder(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        List<Path> all;
        try (Stream<Path> s = Files.walk(dir)) {
            all = s.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path p : all) {
            Files.deleteIfExists(p);
        }
    }

    // ---- the show to open when the module is used the next time

    private static Preferences prefs() {
        return Preferences.userRoot().node("org/photoslide/slideshow");
    }

    /** @param name null = the show without title */
    public static void rememberLast(String name) {
        if (name == null) {
            prefs().remove("last");
        } else {
            prefs().put("last", name);
        }
    }

    public static String last() {
        return prefs().get("last", null);
    }
}
