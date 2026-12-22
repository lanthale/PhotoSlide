package org.photoslide.slideshow;

/** The shape of the picture area of a slideshow; what is left of the screen stays black. */
public enum SlideFormat {
    F16_9(16, 9),
    F21_9(21, 9),
    F16_10(16, 10),
    F4_3(4, 3),
    F3_2(3, 2),
    F1_1(1, 1),
    F9_16(9, 16);

    private final int w;
    private final int h;

    SlideFormat(int w, int h) {
        this.w = w;
        this.h = h;
    }

    /** width / height */
    public double ratio() {
        return (double) w / h;
    }

    /** The biggest area of this shape in the given space: {width, height}. */
    public double[] fit(double width, double height) {
        double aw = Math.min(width, height * ratio());
        return new double[]{aw, aw / ratio()};
    }

    @Override
    public String toString() {
        return w + ":" + h;
    }
}
