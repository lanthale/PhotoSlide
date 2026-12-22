package org.photoslide.slideshow;

import java.util.concurrent.ThreadLocalRandom;
import org.photoslide.I18n;

/**
 * The change from one slide to the next. A transition is only a function of
 * its progress; the player applies the result to the two slides.
 */
public enum SlideTransition {
    NONE, CROSSFADE, FADE_BLACK, PUSH, WIPE, ZOOM, RANDOM;

    /** how long each transition takes (NONE: 0) */
    private static final double SECONDS = 1;

    /**
     * How a slide is drawn: x is its offset as a fraction of the width,
     * visible the part of its width that is shown (from the left).
     */
    public record Look(double opacity, double x, double scale, double visible) {

        static final Look FULL = new Look(1, 0, 1, 1);
    }

    /** The slide that goes (below) and the one that comes (above). */
    public record Frame(Look out, Look in) {
    }

    public double seconds() {
        return this == NONE ? 0 : SECONDS;
    }

    /** RANDOM: one of the others, else this. */
    public SlideTransition pick() {
        if (this != RANDOM) {
            return this;
        }
        SlideTransition[] real = {CROSSFADE, FADE_BLACK, PUSH, WIPE, ZOOM};
        return real[ThreadLocalRandom.current().nextInt(real.length)];
    }

    /** @param progress 0 (only the old slide) to 1 (only the new one) */
    public Frame at(double progress) {
        double p = Math.clamp(progress, 0, 1);
        double e = p * p * (3 - 2 * p);                   // starts and ends softly
        return switch (this) {
            case NONE -> new Frame(Look.FULL, new Look(p < 1 ? 0 : 1, 0, 1, 1));
            case CROSSFADE, RANDOM -> new Frame(Look.FULL, new Look(e, 0, 1, 1));
            case FADE_BLACK -> new Frame(new Look(Math.max(0, 1 - 2 * p), 0, 1, 1), new Look(Math.max(0, 2 * p - 1), 0, 1, 1));
            case PUSH -> new Frame(new Look(1, -e, 1, 1), new Look(1, 1 - e, 1, 1));
            case WIPE -> new Frame(Look.FULL, new Look(1, 0, 1, e));
            case ZOOM -> new Frame(new Look(1, 0, 1 + 0.25 * e, 1), new Look(e, 0, 0.7 + 0.3 * e, 1));
        };
    }

    @Override
    public String toString() {
        return I18n.t("slideshowView.transition." + name().toLowerCase());
    }
}
