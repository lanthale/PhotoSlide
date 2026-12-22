package org.photoslide.movie;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The formats of a movie. H.264 and H.265 are encoded by the operating system
 * (VideoToolbox, Media Foundation); on Linux, which has no encoder of its
 * own for all computers, there is AV1.
 */
public enum MovieCodec {
    H264("H.264", 0.19),
    H265("H.265 (HEVC)", 0.115),
    AV1("AV1", 0.09);

    private static final Logger LOG = Logger.getLogger(MovieCodec.class.getName());
    private static List<MovieCodec> available;

    private final String title;
    private final double bitsPerPixel;

    MovieCodec(String title, double bitsPerPixel) {
        this.title = title;
        this.bitsPerPixel = bitsPerPixel;
    }

    /** null: not on this system */
    String encoder() {
        boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
        boolean win = FF.isWindows();
        return switch (this) {
            case H264 -> mac ? "h264_videotoolbox" : win ? "h264_mf" : null;
            case H265 -> mac ? "hevc_videotoolbox" : win ? "hevc_mf" : null;
            case AV1 -> mac || win ? null : "libsvtav1";
        };
    }

    /** The encoder of the sound that goes with it. */
    static String audioEncoder() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac") ? "aac_at" : FF.isWindows() ? "aac_mf" : "libopus";
    }

    /** Bits per second; big pictures need less for each pixel. */
    public long bitRate(int width, int height, int fps) {
        double pixels = (double) width * height;
        double hd = 1920 * 1080;
        return Math.round(hd * Math.pow(pixels / hd, 0.8) * fps * bitsPerPixel);
    }

    /**
     * The formats this computer can encode, tried once: H.265 needs suitable
     * hardware on Windows. Takes a moment, not on the JavaFX thread.
     */
    public static synchronized List<MovieCodec> available() {
        if (available == null) {
            List<MovieCodec> found = new ArrayList<>();
            for (MovieCodec c : values()) {
                try {
                    if (c.encoder() != null && MovieWriter.canEncode(c)) {
                        found.add(c);
                    }
                } catch (LinkageError ex) {
                    LOG.log(Level.WARNING, "FFmpeg cannot be used", ex);
                    break;
                }
            }
            available = List.copyOf(found);
        }
        return available;
    }

    @Override
    public String toString() {
        return title;
    }
}
