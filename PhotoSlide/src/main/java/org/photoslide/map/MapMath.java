package org.photoslide.map;

/** Web Mercator helpers for the 2D map (256 px tiles, as Gluon Maps uses them). */
public final class MapMath {

    public static final int TILE_SIZE = 256;
    public static final int MIN_ZOOM = 2;
    public static final int MAX_ZOOM = 17;

    private MapMath() {
    }

    /** x in [0, 1] of the whole world. */
    public static double mercatorX(double lon) {
        return (lon + 180.0) / 360.0;
    }

    /** y in [0, 1] of the whole world (0 = north). */
    public static double mercatorY(double lat) {
        double clamped = Math.max(-85.05112878, Math.min(85.05112878, lat));
        double sin = Math.sin(Math.toRadians(clamped));
        return 0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI);
    }

    public static double latFromMercatorY(double y) {
        double n = Math.PI - 2.0 * Math.PI * y;
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    /** The center (lat, lon) of a bounding box, in the Mercator projection. */
    public static double[] center(double minLat, double maxLat, double minLon, double maxLon) {
        double y = (mercatorY(minLat) + mercatorY(maxLat)) / 2;
        return new double[]{latFromMercatorY(y), (minLon + maxLon) / 2};
    }

    /** The largest zoom level at which the bounding box fits into width x height (minus padding). */
    public static int fitZoom(double minLat, double maxLat, double minLon, double maxLon,
            double width, double height, double padding) {
        double dx = Math.abs(mercatorX(maxLon) - mercatorX(minLon));
        double dy = Math.abs(mercatorY(minLat) - mercatorY(maxLat));
        double w = Math.max(1, width - 2 * padding);
        double h = Math.max(1, height - 2 * padding);
        double zx = dx <= 0 ? MAX_ZOOM : log2(w / (dx * TILE_SIZE));
        double zy = dy <= 0 ? MAX_ZOOM : log2(h / (dy * TILE_SIZE));
        int zoom = (int) Math.floor(Math.min(zx, zy));
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    private static double log2(double v) {
        return Math.log(v) / Math.log(2);
    }

    /** Great circle distance (haversine). */
    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371.0088 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
