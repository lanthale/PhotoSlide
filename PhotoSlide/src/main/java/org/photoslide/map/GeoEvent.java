package org.photoslide.map;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * An event (first-level folder of a collection) with the photos of it that
 * have a GPS position, sorted by the time they were taken.
 */
public final class GeoEvent {

    /** Photos within this distance of the flag are joined by lines. */
    static final double TRACK_RADIUS_KM = 10;

    private static final Comparator<GeoPhoto> BY_TIME = Comparator
            .comparing(GeoPhoto::time, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(GeoPhoto::path);

    private final String name;
    private final Path folder;
    private final List<GeoPhoto> photos;
    private final GeoPhoto flagPhoto;
    private final double minLat, maxLat, minLon, maxLon;

    public GeoEvent(Path folder, List<GeoPhoto> photos) {
        if (photos.isEmpty()) {
            throw new IllegalArgumentException("An event needs photos");
        }
        this.folder = folder;
        Path fileName = folder.getFileName();
        this.name = fileName != null ? fileName.toString() : folder.toString();
        this.photos = photos.stream().sorted(BY_TIME).toList();
        double sumLat = 0, sumLon = 0;
        double lat0 = 90, lat1 = -90, lon0 = 180, lon1 = -180;
        for (GeoPhoto p : this.photos) {
            sumLat += p.lat();
            sumLon += p.lon();
            lat0 = Math.min(lat0, p.lat());
            lat1 = Math.max(lat1, p.lat());
            lon0 = Math.min(lon0, p.lon());
            lon1 = Math.max(lon1, p.lon());
        }
        minLat = lat0;
        maxLat = lat1;
        minLon = lon0;
        maxLon = lon1;
        // the flag stands at the photo nearest to the mean position: always a
        // place where photos were taken, also for a journey around a lake
        double meanLat = sumLat / this.photos.size();
        double meanLon = sumLon / this.photos.size();
        flagPhoto = this.photos.stream()
                .min(Comparator.comparingDouble(p -> sq(p.lat() - meanLat) + sq(p.lon() - meanLon)))
                .orElseThrow();
    }

    private static double sq(double v) {
        return v * v;
    }

    public String getName() {
        return name;
    }

    public Path getFolder() {
        return folder;
    }

    /** The photos with GPS position, sorted by time. */
    public List<GeoPhoto> getPhotos() {
        return photos;
    }

    public double getFlagLat() {
        return flagPhoto.lat();
    }

    public double getFlagLon() {
        return flagPhoto.lon();
    }

    public double getMinLat() {
        return minLat;
    }

    public double getMaxLat() {
        return maxLat;
    }

    public double getMinLon() {
        return minLon;
    }

    public double getMaxLon() {
        return maxLon;
    }

    public LocalDateTime getStart() {
        return photos.getFirst().time();
    }

    public LocalDateTime getEnd() {
        LocalDateTime end = null;
        for (GeoPhoto p : photos) {
            if (p.time() != null) {
                end = p.time();
            }
        }
        return end;
    }

    /**
     * The photos near the flag, in the order they were taken: joined by an
     * open line (no loop back). Photos farther away than
     * {@link #TRACK_RADIUS_KM} are left out, so no line runs across the map
     * to other places (or flags). Empty if fewer than two are near.
     */
    public List<GeoPhoto> getTrack() {
        List<GeoPhoto> track = photos.stream()
                .filter(p -> MapMath.distanceKm(flagPhoto.lat(), flagPhoto.lon(), p.lat(), p.lon()) <= TRACK_RADIUS_KM)
                .toList();
        return track.size() > 1 ? track : List.of();
    }

    /** The month (1-12) most of the photos were taken in, 0 if none has a time. */
    public int getMainMonth() {
        return mainMonth(photos);
    }

    /** The month (1-12) most of these photos were taken in, 0 if none has a time. */
    static int mainMonth(Iterable<GeoPhoto> photos) {
        int[] count = new int[13];
        for (GeoPhoto p : photos) {
            if (p.time() != null) {
                count[p.time().getMonthValue()]++;
            }
        }
        int best = 0;
        for (int m = 1; m <= 12; m++) {
            if (count[m] > count[best]) {
                best = m;
            }
        }
        return best;
    }

    /** Length of the route (photos in time order) in kilometers. */
    public double getRouteLengthKm() {
        double km = 0;
        for (int i = 1; i < photos.size(); i++) {
            km += MapMath.distanceKm(photos.get(i - 1).lat(), photos.get(i - 1).lon(),
                    photos.get(i).lat(), photos.get(i).lon());
        }
        return km;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof GeoEvent other && folder.equals(other.folder);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(folder);
    }

    @Override
    public String toString() {
        return name + " (" + photos.size() + ")";
    }
}
