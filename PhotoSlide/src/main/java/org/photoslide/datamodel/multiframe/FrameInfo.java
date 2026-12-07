package org.photoslide.datamodel.multiframe;

/**
 * Kind and number of frames of a file.
 *
 * @param kind single image, animation or pages
 * @param count number of frames, -1 if not known without decoding all of
 * them (HEIF sequences do not store it)
 */
public record FrameInfo(Kind kind, int count) {

    public enum Kind {
        /** one image */
        SINGLE,
        /** frames with a duration that are played (HEIF/AVIF sequence, animated WebP) */
        ANIMATION,
        /** independent images that are paged through (multipage TIFF, HEIF burst/collection) */
        PAGES
    }

    public static final FrameInfo SINGLE = new FrameInfo(Kind.SINGLE, 1);

    /**
     * @return true for animations and files with several pages
     */
    public boolean isMulti() {
        return kind != Kind.SINGLE;
    }

    public boolean isAnimation() {
        return kind == Kind.ANIMATION;
    }
}
