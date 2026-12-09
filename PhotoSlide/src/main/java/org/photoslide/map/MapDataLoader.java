package org.photoslide.map;

import com.adobe.internal.xmp.XMPException;
import com.adobe.internal.xmp.XMPMeta;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.photoslide.App;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.XmpSidecar;

/**
 * Reads all GPS positions of the search index and groups them by event: the
 * first-level folder below the collection root (COLLECTIONNAME is the root
 * path); files directly in the root belong to the collection itself.
 * Files that are gone or marked as deleted are left out.
 */
public final class MapDataLoader {

    private static final Logger LOG = Logger.getLogger(MapDataLoader.class.getName());
    private static final String SQL = "SELECT PATHSTORAGE, COLLECTIONNAME, RECORDTIME, CREATIONTIME, GPSPOSITION "
            + "FROM MEDIAFILES WHERE GPSPOSITION IS NOT NULL";

    private MapDataLoader() {
    }

    /** Runs the query; call it off the JavaFX thread. Events sorted by their first photo, newest first. */
    public static List<GeoEvent> load() throws SQLException {
        Map<Path, List<GeoPhoto>> byEvent = new LinkedHashMap<>();
        try (Connection con = App.openSearchDBConnection();
                PreparedStatement stm = con.prepareStatement(SQL);
                ResultSet rs = stm.executeQuery()) {
            while (rs.next()) {
                String path = rs.getString(1);
                double[] latLon = parse(rs.getString(5));
                if (path == null || latLon == null) {
                    continue;
                }
                LocalDateTime time = rs.getObject(3, LocalDateTime.class);
                if (time == null) {
                    time = rs.getObject(4, LocalDateTime.class);
                }
                Path eventFolder = eventFolder(path, rs.getString(2));
                if (eventFolder == null || !isShown(path)) {
                    continue;
                }
                byEvent.computeIfAbsent(eventFolder, k -> new ArrayList<>())
                        .add(new GeoPhoto(path, latLon[0], latLon[1], time));
            }
        }
        List<GeoEvent> events = new ArrayList<>(byEvent.size());
        byEvent.forEach((folder, photos) -> events.add(new GeoEvent(folder, photos)));
        events.sort(Comparator.comparing(GeoEvent::getStart,
                Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())));
        return events;
    }

    /**
     * False for a file that is gone (the index may be older) or marked as
     * deleted: that mark is only in its XMP sidecar, not in the index.
     */
    static boolean isShown(String file) {
        try {
            Path path = Path.of(file);
            if (!Files.isRegularFile(path)) {
                return false;
            }
            MediaFile m = new MediaFile();
            m.setPathStorage(path);
            XMPMeta meta = XmpSidecar.readSidecar(m);
            return meta == null || !Boolean.TRUE.equals(meta.getPropertyBoolean(XmpSidecar.NS_PHOTOSLIDE, "Deleted"));
        } catch (InvalidPathException | IOException | XMPException ex) {
            LOG.log(Level.FINE, "Cannot read the sidecar of " + file, ex);
            return true;
        }
    }

    /** "lat;lon" as SearchIndex writes it; null for anything unusable. */
    static double[] parse(String gps) {
        if (gps == null) {
            return null;
        }
        int sep = gps.indexOf(';');
        if (sep < 0) {
            return null;
        }
        try {
            double lat = Double.parseDouble(gps.substring(0, sep).trim());
            double lon = Double.parseDouble(gps.substring(sep + 1).trim());
            return GeoPhoto.isValid(lat, lon) ? new double[]{lat, lon} : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static Path eventFolder(String file, String collectionRoot) {
        try {
            Path path = Path.of(file);
            if (collectionRoot != null) {
                Path root = Path.of(collectionRoot);
                if (path.startsWith(root)) {
                    Path rel = root.relativize(path);
                    return rel.getNameCount() > 1 ? root.resolve(rel.getName(0)) : root;
                }
            }
            return path.getParent();
        } catch (InvalidPathException ex) {
            LOG.log(Level.FINE, "Invalid path in the search index: " + file, ex);
            return null;
        }
    }
}
