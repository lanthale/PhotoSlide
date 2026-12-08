package org.photoslide.map;

import java.time.LocalDateTime;

/**
 * A media file of the search index with its GPS position.
 *
 * @param path the file (PATHSTORAGE of the search index)
 * @param lat latitude in degrees
 * @param lon longitude in degrees
 * @param time when the photo was taken (or the file created), may be null
 */
public record GeoPhoto(String path, double lat, double lon, LocalDateTime time) {

    /** Valid coordinates; 0/0 is what broken GPS tags write. */
    public static boolean isValid(double lat, double lon) {
        return Double.isFinite(lat) && Double.isFinite(lon)
                && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180
                && !(lat == 0 && lon == 0);
    }
}
