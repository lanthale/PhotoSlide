package org.photoslide.movie;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes a short movie in each format of this computer, reads it again and
 * compares length, colours and sound. Run as a main class; arguments: videos
 * that are read too (first picture, number of pictures, loudness).
 */
public class MovieVerify {

    private static final int W = 640;
    private static final int H = 360;
    private static boolean failed;

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "ok: " : "FAILED: ") + what);
        failed |= !ok;
    }

    public static void main(String[] args) throws Exception {
        int[] colors = {0xffffff, 0x000000, 0xc03020, 0x20a040, 0x3050c8, 0xd0a878};
        check("formats " + MovieCodec.available(), !MovieCodec.available().isEmpty());
        for (MovieCodec codec : MovieCodec.available()) {
            Path file = Files.createTempFile("movie\u00e4 " + codec.name(), ".mp4");
            try {
                try (MovieWriter w = new MovieWriter(file, codec, W, H, 30, true)) {
                    int[] rgb = new int[W * H];
                    short[] tone = new short[1600 * 2];
                    for (int c = 0; c < colors.length; c++) {
                        java.util.Arrays.fill(rgb, colors[c]);
                        w.setPicture(Yuv.fromRgb(rgb, W, H));
                        for (int i = 0; i < 15; i++) {
                            w.writePicture();
                            for (int s = 0; s < 1600; s++) {
                                double a = c % 2 == 0 ? 0 : 8000 * Math.sin(2 * Math.PI * 440 * s / 48000);
                                tone[s * 2] = tone[s * 2 + 1] = (short) a;
                            }
                            w.writeSound(tone, 1600);
                        }
                    }
                    w.finish();
                }
                int frames = 0;
                int worst = 0;
                try (MovieSource s = MovieSource.pictures(file, W, H, 30, 0)) {
                    int[] rgb = new int[W * H];
                    for (byte[] yuv; (yuv = s.nextPicture()) != null; frames++) {
                        if (frames % 15 == 7) {
                            Yuv.toRgb(yuv, W, H, rgb);
                            int is = rgb[W * H / 2 + W / 2];
                            int is0 = colors[Math.min(5, frames / 15)];
                            for (int shift = 0; shift < 24; shift += 8) {
                                worst = Math.max(worst, Math.abs((is >> shift & 255) - (is0 >> shift & 255)));
                            }
                        }
                    }
                }
                check(codec + ": 90 pictures, is " + frames, frames == 90);
                check(codec + ": colours, biggest difference " + worst, worst <= 5);
                try (MovieSource s = MovieSource.sound(file)) {
                    short[] part = new short[24000 * 2];
                    boolean right = true;
                    StringBuilder levels = new StringBuilder();
                    for (int c = 0; c < colors.length; c++) {
                        s.nextSound(part);
                        double level = level(part, 4000, 20000);
                        levels.append(' ').append(Math.round(level));
                        right &= c % 2 == 0 ? level < 100 : level > 5000 && level < 6300;
                    }
                    check(codec + ": sound at the right time, levels" + levels, right);
                }
            } finally {
                Files.deleteIfExists(file);
            }
        }
        for (String a : args) {
            Path p = Path.of(a);
            long t = System.nanoTime();
            try (MovieSource s = MovieSource.pictures(p, W, H, 30, 0); MovieSource snd = MovieSource.sound(p)) {
                byte[] first = s.nextPicture();
                int n = 1;
                while (s.next() != null) {
                    n++;
                }
                int[] rgb = new int[W * H];
                Yuv.toRgb(first, W, H, rgb);
                String level = "no sound";
                if (snd != null) {
                    short[] part = new short[48000];
                    snd.nextSound(part);
                    level = "level " + Math.round(level(part, 0, 24000));
                }
                System.out.printf("%s: %d pictures, corner %06x, left above %06x, centre %06x, %s, %d ms%n", p.getFileName(), n, rgb[0],
                        rgb[W * (H / 4) + W / 2 - H / 8], rgb[W * H / 2 + W / 2], level, (System.nanoTime() - t) / 1000000);
            }
        }
        System.out.println(failed ? "FAILED" : "Movie OK");
        System.exit(failed ? 1 : 0);
    }

    private static double level(short[] stereo, int from, int to) {
        double sum = 0;
        for (int i = from; i < to; i++) {
            sum += (double) stereo[i * 2] * stereo[i * 2];
        }
        return Math.sqrt(sum / (to - from));
    }
}
