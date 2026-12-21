package org.photoslide.composition;

import com.fasterxml.jackson.databind.DeserializationFeature;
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
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import org.photoslide.I18n;
import org.photoslide.Utility;

/**
 * The saved collages: one JSON file each in "compositions" of the app data
 * folder (where the search database is).
 */
public final class CollageStore {

    private static final Logger LOG = Logger.getLogger(CollageStore.class.getName());
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .enable(SerializationFeature.INDENT_OUTPUT);

    private CollageStore() {
    }

    public static Path folder() throws IOException {
        Path dir = Path.of(Utility.getAppData(), "compositions");
        Files.createDirectories(dir);
        return dir;
    }

    private static Path file(String id) throws IOException {
        return folder().resolve(id + ".json");
    }

    /** All saved collages, by name. */
    public static List<CollageModel> list() {
        List<CollageModel> result = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder())) {
            files.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                try {
                    result.add(MAPPER.readValue(p.toFile(), CollageModel.class));
                } catch (IOException ex) {
                    LOG.log(Level.WARNING, "Cannot read the collage " + p, ex);
                }
            });
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot list the collages", ex);
        }
        Collator collator = Collator.getInstance(I18n.locale());
        result.sort(Comparator.comparing((CollageModel m) -> m.name == null ? "" : m.name, collator));
        return result;
    }

    /** Writes the collage (first into a temporary file: a crash leaves the old one). */
    public static void save(CollageModel model) throws IOException {
        model.modified = System.currentTimeMillis();
        Path target = file(model.id);
        Path tmp = target.resolveSibling(model.id + ".tmp");
        MAPPER.writeValue(tmp.toFile(), model);
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public static void delete(String id) throws IOException {
        Files.deleteIfExists(file(id));
    }

    /** A deep copy (what the editor changes is not the saved state). */
    public static CollageModel copy(CollageModel model) {
        return MAPPER.convertValue(model, CollageModel.class);
    }
}
