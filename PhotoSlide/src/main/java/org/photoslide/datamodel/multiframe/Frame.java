package org.photoslide.datamodel.multiframe;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;

/**
 * One decoded frame, sRGB, 0xAARRGGBB per pixel, rows without padding.
 *
 * @param durationMillis how long an animation frame is shown, 0 for pages
 */
public record Frame(int[] argb, int width, int height, int durationMillis) {

    /** Shortest duration of a frame: browsers use 100 ms for 0 and 10 ms. */
    private static final int MIN_DURATION = 20;

    /**
     * @return the duration for playing, short durations (0, 10 ms) as
     * browsers do
     */
    public int playMillis() {
        return durationMillis < MIN_DURATION ? 100 : durationMillis;
    }

    public WritableImage toFxImage() {
        WritableImage img = new WritableImage(width, height);
        img.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), argb, 0, width);
        return img;
    }

    /**
     * @return this frame scaled down so that the longest side is at most
     * maxSize (this frame if it is small enough or maxSize is 0)
     */
    public Frame fit(int maxSize) {
        if (maxSize <= 0 || Math.max(width, height) <= maxSize) {
            return this;
        }
        double s = (double) maxSize / Math.max(width, height);
        int tw = Math.max(1, (int) Math.round(width * s));
        int th = Math.max(1, (int) Math.round(height * s));
        BufferedImage cur = toBufferedImage();
        int cw = width;
        int ch = height;
        // halve first: a single bilinear step would skip pixels (aliasing)
        while (cw / 2 >= tw && ch / 2 >= th) {
            cw /= 2;
            ch /= 2;
            cur = draw(cur, cw, ch);
        }
        if (cw != tw || ch != th) {
            cur = draw(cur, tw, th);
        }
        return new Frame(((DataBufferInt) cur.getRaster().getDataBuffer()).getData(), tw, th, durationMillis);
    }

    public BufferedImage toBufferedImage() {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, width, height, argb, 0, width);
        return img;
    }

    /**
     * @return the frame of an image read by ImageIO (any colour model)
     */
    public static Frame of(BufferedImage img, int durationMillis) {
        int w = img.getWidth();
        int h = img.getHeight();
        return new Frame(img.getRGB(0, 0, w, h, null, 0, w), w, h, durationMillis);
    }

    private static BufferedImage draw(BufferedImage src, int w, int h) {
        BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return dst;
    }
}
