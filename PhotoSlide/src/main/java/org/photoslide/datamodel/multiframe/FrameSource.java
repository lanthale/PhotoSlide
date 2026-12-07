package org.photoslide.datamodel.multiframe;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * A file with more than one image: an animation (HEIF/AVIF sequence,
 * animated WebP) or pages (multipage TIFF, HEIF file with several images
 * such as a burst). One interface for all formats, so the thumbnails, the
 * badge in the grid and the frame player of the viewer do not need to know
 * the format.
 * <p>
 * A source is opened for one file, is not thread safe and must be closed.
 */
public interface FrameSource extends AutoCloseable {

    /** HEIF/AVIF endings, incl. the sequence endings of HEIF and AVIF. */
    Set<String> HEIF_ENDINGS = Set.of("heic", "heif", "heix", "hif", "heics", "heifs", "avif", "avifs");
    Set<String> TIFF_ENDINGS = Set.of("tif", "tiff");
    Set<String> WEBP_ENDINGS = Set.of("webp");

    /**
     * @return kind and number of frames, read when the source was opened
     */
    FrameInfo info();

    /**
     * Number of times an animation is played, 0 = endless. Pages: 1.
     */
    default int loopCount() {
        return 1;
    }

    /**
     * Reads a frame. Frames of an animation are full frames (already
     * composited on the canvas), in sRGB.
     *
     * @param index 0.. (0 = the first frame / page)
     * @param maxSize longest side of the result, 0 = full size
     * @return the frame or null if the index is behind the last frame
     */
    Frame read(int index, int maxSize) throws IOException;

    @Override
    void close();

    /**
     * @return true if the file name has an ending that can contain several
     * frames
     */
    static boolean isCandidate(String fileName) {
        String e = ending(fileName);
        return HEIF_ENDINGS.contains(e) || TIFF_ENDINGS.contains(e) || WEBP_ENDINGS.contains(e);
    }

    static boolean isHeif(String fileName) {
        return HEIF_ENDINGS.contains(ending(fileName));
    }

    /**
     * Opens the file with the source of its format.
     *
     * @return the source or null if the format cannot contain several frames
     */
    static FrameSource open(Path file) throws IOException {
        String e = ending(file.getFileName().toString());
        if (HEIF_ENDINGS.contains(e)) {
            return HeifFrameSource.open(file);
        }
        if (TIFF_ENDINGS.contains(e)) {
            return TiffFrameSource.open(file);
        }
        if (WEBP_ENDINGS.contains(e)) {
            return WebpFrameSource.open(file);
        }
        return null;
    }

    /**
     * Only the kind and number of frames, the source is closed again.
     *
     * @return the info, {@link FrameInfo#SINGLE} for other formats
     */
    static FrameInfo probe(Path file) throws IOException {
        try (FrameSource s = open(file)) {
            return s == null ? FrameInfo.SINGLE : s.info();
        }
    }

    private static String ending(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
