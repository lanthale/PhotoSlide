package org.photoslide.movie;

import java.util.stream.IntStream;

/** Converts pictures between RGB and the YUV 4:2:0 of the movie (BT.709, limited range). */
public final class Yuv {

    private Yuv() {
    }

    /** @param rgb 0xRRGGBB, width and height even @return the planes Y, U and V one after the other */
    public static byte[] fromRgb(int[] rgb, int w, int h) {
        byte[] yuv = new byte[w * h * 3 / 2];
        int u0 = w * h;
        int v0 = u0 + w * h / 4;
        IntStream.range(0, h / 2).parallel().forEach(row -> {
            for (int col = 0; col < w / 2; col++) {
                int r = 0;
                int g = 0;
                int b = 0;
                for (int i = 0; i < 4; i++) {
                    int at = (row * 2 + (i >> 1)) * w + col * 2 + (i & 1);
                    int c = rgb[at];
                    int cr = c >> 16 & 255;
                    int cg = c >> 8 & 255;
                    int cb = c & 255;
                    // 16.16 fixed point
                    yuv[at] = (byte) ((11966 * cr + 40254 * cg + 4064 * cb + (16 << 16) + 32768) >> 16);
                    r += cr;
                    g += cg;
                    b += cb;
                }
                int at = row * (w / 2) + col;
                yuv[u0 + at] = (byte) ((-6596 * r - 22189 * g + 28785 * b + (128 << 18) + 131072) >> 18);
                yuv[v0 + at] = (byte) ((28785 * r - 26145 * g - 2640 * b + (128 << 18) + 131072) >> 18);
            }
        });
        return yuv;
    }

    public static void toRgb(byte[] yuv, int w, int h, int[] rgb) {
        int u0 = w * h;
        int v0 = u0 + w * h / 4;
        IntStream.range(0, h).parallel().forEach(y -> {
            for (int x = 0; x < w; x++) {
                int c = (y >> 1) * (w / 2) + (x >> 1);
                double l = 1.164384 * ((yuv[y * w + x] & 255) - 16);
                int u = (yuv[u0 + c] & 255) - 128;
                int v = (yuv[v0 + c] & 255) - 128;
                rgb[y * w + x] = clamp(l + 1.792741 * v) << 16 | clamp(l - 0.213249 * u - 0.532909 * v) << 8 | clamp(l + 2.112402 * u);
            }
        });
    }

    private static int clamp(double d) {
        return (int) Math.clamp(d + 0.5, 0, 255);
    }
}
