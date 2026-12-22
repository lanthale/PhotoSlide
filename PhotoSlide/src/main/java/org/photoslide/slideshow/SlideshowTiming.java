package org.photoslide.slideshow;

import java.util.List;

/** The length of a show: all slides and the transitions between them. */
public final class SlideshowTiming {

    private SlideshowTiming() {
    }

    /**
     * @param slideSeconds how long each slide is shown, without transitions
     * @return seconds
     */
    public static double total(List<Double> slideSeconds, SlideTransition transition) {
        double sum = slideSeconds.stream().mapToDouble(Double::doubleValue).sum();
        return sum + Math.max(0, slideSeconds.size() - 1) * transition.seconds();
    }

    /** "6:31" or "1:02:05" */
    public static String format(double seconds) {
        long s = Math.round(seconds);
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format("%d:%02d", s / 60, s % 60);
    }
}
