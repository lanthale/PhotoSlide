package org.photoslide;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Size of exported photos (LightZone's export size fields). Photos are only
 * made smaller, never larger.
 *
 * @param mode ORIGINAL, LONG_EDGE (a = pixels of the long side) or FIT
 * (fit into a x b pixels, either orientation as given)
 */
public record ExportSize(Mode mode, int a, int b) {

    public enum Mode {
        ORIGINAL, LONG_EDGE, FIT
    }

    public static final ExportSize ORIGINAL_SIZE = new ExportSize(Mode.ORIGINAL, 0, 0);

    /** Target size {w, h} for an image of w x h pixels. */
    public int[] target(int w, int h) {
        double s = 1;
        switch (mode) {
            case LONG_EDGE -> {
                if (a > 0) {
                    s = (double) a / Math.max(w, h);
                }
            }
            case FIT -> {
                if (a > 0 && b > 0) {
                    s = Math.min((double) a / w, (double) b / h);
                }
            }
            default -> {
            }
        }
        s = Math.min(1, s);
        return new int[]{Math.max(1, (int) Math.round(w * s)), Math.max(1, (int) Math.round(h * s))};
    }

    /**
     * The image in the export size: halved step by step with bilinear
     * filtering, the last step bicubic (no aliasing of fine detail).
     */
    public BufferedImage scale(BufferedImage img) {
        int[] t = target(img.getWidth(), img.getHeight());
        if (t[0] == img.getWidth() && t[1] == img.getHeight()) {
            return img;
        }
        BufferedImage cur = img;
        int w = img.getWidth();
        int h = img.getHeight();
        while (w / 2 >= t[0] && h / 2 >= t[1]) {
            w /= 2;
            h /= 2;
            cur = draw(cur, w, h, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        }
        return draw(cur, t[0], t[1], RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    private static BufferedImage draw(BufferedImage src, int w, int h, Object interpolation) {
        int type = src.getType() == BufferedImage.TYPE_CUSTOM ? BufferedImage.TYPE_INT_RGB : src.getType();
        BufferedImage out = new BufferedImage(w, h, type);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }
}
