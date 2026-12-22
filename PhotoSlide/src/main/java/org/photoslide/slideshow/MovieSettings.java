package org.photoslide.slideshow;

import java.nio.file.Path;
import org.photoslide.I18n;
import org.photoslide.movie.MovieCodec;

/** What the user chose for the movie of a slideshow. */
record MovieSettings(MovieCodec codec, int width, int height, Path file) {

    static final int FPS = 30;

    /** The size of the movie; the picture has the format of the show and fits into it, also upright. */
    enum Size {
        HD(1280, 720), FULL_HD(1920, 1080), UHD(3840, 2160);

        private final int longSide;
        private final int shortSide;

        Size(int longSide, int shortSide) {
            this.longSide = longSide;
            this.shortSide = shortSide;
        }

        /** {width, height}, both even as the encoders need it. */
        int[] of(SlideFormat f) {
            double[] s = f.ratio() >= 1 ? f.fit(longSide, shortSide) : f.fit(shortSide, longSide);
            return new int[]{(int) Math.round(s[0] / 2) * 2, (int) Math.round(s[1] / 2) * 2};
        }

        @Override
        public String toString() {
            return I18n.t("slideshowView.movieSize." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }
}
