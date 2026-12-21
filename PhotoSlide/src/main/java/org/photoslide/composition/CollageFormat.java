package org.photoslide.composition;

import org.photoslide.I18n;

/**
 * Print sizes of photo labs and poster services (portrait: width &lt;= height).
 * The orientation of a collage turns them.
 */
public enum CollageFormat {
    F9x13(9, 13),
    F10x15(10, 15),
    F13x18(13, 18),
    F15x20(15, 20),
    F20x30(20, 30),
    A4(21, 29.7),
    F30x40(30, 40),
    F30x45(30, 45),
    A3(29.7, 42),
    F40x50(40, 50),
    F40x60(40, 60),
    F50x70(50, 70),
    F60x90(60, 90);

    public static final CollageFormat DEFAULT = F10x15;

    private final double widthCm;
    private final double heightCm;

    CollageFormat(double widthCm, double heightCm) {
        this.widthCm = widthCm;
        this.heightCm = heightCm;
    }

    public double widthCm(boolean landscape) {
        return landscape ? heightCm : widthCm;
    }

    public double heightCm(boolean landscape) {
        return landscape ? widthCm : heightCm;
    }

    /** Pixels per inch of the JPG export: big posters are viewed from further away. */
    public int exportPpi() {
        return heightCm >= 70 ? 200 : 300;
    }

    @Override
    public String toString() {
        String size = num(widthCm) + " × " + num(heightCm) + " cm";
        return switch (this) {
            case A4 -> "DIN A4 (" + size + ")";
            case A3 -> "DIN A3 (" + size + ")";
            default -> size;
        };
    }

    private static String num(double v) {
        if (v == Math.rint(v)) {
            return Integer.toString((int) v);
        }
        return String.format(I18n.locale(), "%.1f", v);
    }
}
