package org.photoslide.map;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.concurrent.Task;
import javafx.scene.image.Image;
import org.photoslide.App;
import org.photoslide.browsermetadata.MetadataController;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.mediapicker.MediaFileReader;

/** The 2D map with the route of some photos as a picture, for a slide of a slideshow. */
public final class EventMapImage {

    private static final Logger LOG = Logger.getLogger(EventMapImage.class.getName());

    private EventMapImage() {
    }

    /**
     * Draws the map; not on the JavaFX thread, ends early if the thread is
     * interrupted.
     *
     * @param title written on the map
     * @param width of the map, height likewise; the picture has twice as many
     * pixels, so that the route and the text are sharp on a big screen
     * @return null if no photo has a position
     * @throws IOException if the map cannot be loaded
     */
    public static Image draw(Task<?> task, Path event, String title, List<Path> photos, MetadataController metadata,
            int width, int height) throws IOException, InterruptedException {
        List<GeoPhoto> found = positions(task, photos, metadata);
        if (found.isEmpty()) {
            return null;
        }
        try {
            return RouteImageExporter.slide(new GeoEvent(event, found), title, width, height);
        } catch (ExecutionException ex) {
            throw ex.getCause() instanceof IOException io ? io : new IOException(ex.getCause());
        }
    }

    /** From the search index; a file that is not in it (yet) is read. */
    private static List<GeoPhoto> positions(Task<?> task, List<Path> photos, MetadataController metadata) throws InterruptedException {
        List<GeoPhoto> result = new ArrayList<>();
        Set<String> indexed = new HashSet<>();
        try (Connection con = App.openSearchDBConnection();
                PreparedStatement stm = con.prepareStatement(
                        "SELECT PATHSTORAGE, RECORDTIME, CREATIONTIME, GPSPOSITION FROM MEDIAFILES WHERE PATHSTORAGE = ANY(?)")) {
            stm.setArray(1, con.createArrayOf("VARCHAR", photos.stream().map(Path::toString).toArray()));
            try (ResultSet rs = stm.executeQuery()) {
                while (rs.next()) {
                    String path = rs.getString(1);
                    indexed.add(path);
                    double[] latLon = MapDataLoader.parse(rs.getString(4));
                    if (latLon != null) {
                        LocalDateTime time = rs.getObject(2, LocalDateTime.class);
                        result.add(new GeoPhoto(path, latLon[0], latLon[1],
                                time != null ? time : rs.getObject(3, LocalDateTime.class)));
                    }
                }
            }
        } catch (SQLException ex) {
            LOG.log(Level.WARNING, "Cannot read the positions from the search index", ex);
        }
        for (Path p : photos) {
            if (indexed.contains(p.toString())) {
                continue;
            }
            if (Thread.interrupted()) {
                throw new InterruptedException();
            }
            try {
                MediaFile m = MediaFileReader.read(p, null);
                metadata.readMetadata(task, m);
                if (m.hasGpsPosition() && GeoPhoto.isValid(m.getGpsLatPosAsDouble(), m.getGpsLonPosAsDouble())) {
                    result.add(new GeoPhoto(p.toString(), m.getGpsLatPosAsDouble(), m.getGpsLonPosAsDouble(), m.getRecordTime()));
                }
            } catch (IOException | RuntimeException | LinkageError ex) {
                // like in the search index: one unreadable file does not matter
                LOG.log(Level.FINE, "No position of " + p, ex);
            }
        }
        return result;
    }
}
