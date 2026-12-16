package org.photoslide.editpipeline;

import java.awt.color.ColorSpace;
import java.awt.color.ICC_ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;
import java.util.stream.IntStream;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;

/**
 * Colour management for printing (LightZone's printer profile and proof
 * button): the sRGB photo converted into the ICC profile of the
 * printer/paper, and a soft proof (sRGB -> printer -> sRGB) that shows on
 * the screen what the print loses (colours outside the gamut, paper white,
 * black point).
 *
 * The printer profile and rendering intent are remembered in the
 * preferences. One instance per profile; {@link #current()} is the chosen one.
 */
public final class ColorProof {

    private static final Logger LOG = Logger.getLogger(ColorProof.class.getName());
    private static final Preferences PREFS = Preferences.userRoot().node("org/photoslide/print");

    /** ICC rendering intents (profile header values). */
    public enum Intent {
        PERCEPTUAL(ICC_Profile.icPerceptual), RELATIVE(ICC_Profile.icRelativeColorimetric);

        final int icc;

        Intent(int icc) {
            this.icc = icc;
        }
    }

    private static final int GRID = 33;
    private static final ReadOnlyObjectWrapper<ColorProof> CURRENT = new ReadOnlyObjectWrapper<>(load());

    private final File file;
    private final Intent intent;
    private final ICC_Profile printer;
    private volatile int[] lut;            // GRID^3 proof colours, RGB

    private ColorProof(File file, ICC_Profile printer, Intent intent) {
        this.file = file;
        this.printer = printer;
        this.intent = intent;
    }

    /** The chosen printer profile, null if none. */
    public static ColorProof current() {
        return CURRENT.get();
    }

    public static ReadOnlyObjectProperty<ColorProof> currentProperty() {
        return CURRENT.getReadOnlyProperty();
    }

    /**
     * Chooses the printer profile (null = none) and intent; remembered.
     * JavaFX thread.
     *
     * @throws IOException if the file is no usable ICC profile
     */
    public static void choose(File profile, Intent intent) throws IOException {
        if (profile == null) {
            PREFS.remove("profile");
            CURRENT.set(null);
            return;
        }
        ColorProof p = open(profile, intent);
        PREFS.put("profile", profile.getAbsolutePath());
        PREFS.put("intent", intent.name());
        CURRENT.set(p);
    }

    private static ColorProof load() {
        String path = PREFS.get("profile", null);
        if (path == null) {
            return null;
        }
        try {
            Intent intent = Intent.valueOf(PREFS.get("intent", Intent.PERCEPTUAL.name()));
            return open(new File(path), intent);
        } catch (Exception ex) {
            LOG.log(Level.INFO, "Printer profile not usable: " + path, ex);
            return null;
        }
    }

    private static ColorProof open(File file, Intent intent) throws IOException {
        ICC_Profile p;
        try {
            p = ICC_Profile.getInstance(file.getAbsolutePath());
        } catch (IllegalArgumentException ex) {
            throw new IOException(ex.getMessage(), ex);
        }
        if (p.getColorSpaceType() != ColorSpace.TYPE_RGB && p.getColorSpaceType() != ColorSpace.TYPE_CMYK) {
            throw new IOException("Only RGB and CMYK printer profiles are supported");
        }
        // the rendering intent is chosen through the header of the profile
        byte[] data = p.getData();
        setIntent(data, intent.icc);
        return new ColorProof(file, ICC_Profile.getInstance(data), intent);
    }

    private static void setIntent(byte[] header, int intent) {
        header[ICC_Profile.icHdrRenderingIntent] = (byte) (intent >>> 24);
        header[ICC_Profile.icHdrRenderingIntent + 1] = (byte) (intent >>> 16);
        header[ICC_Profile.icHdrRenderingIntent + 2] = (byte) (intent >>> 8);
        header[ICC_Profile.icHdrRenderingIntent + 3] = (byte) intent;
    }

    public File file() {
        return file;
    }

    public Intent intent() {
        return intent;
    }

    /** Name of the profile (its description, else the file name). */
    public String name() {
        try {
            byte[] desc = printer.getData(ICC_Profile.icSigProfileDescriptionTag);
            if (desc != null && desc.length > 12 && desc[0] == 'd' && desc[1] == 'e' && desc[2] == 's') {
                int n = ((desc[8] & 0xFF) << 24) | ((desc[9] & 0xFF) << 16) | ((desc[10] & 0xFF) << 8) | (desc[11] & 0xFF);
                String s = new String(desc, 12, Math.max(0, Math.min(n, desc.length - 12)),
                        java.nio.charset.StandardCharsets.ISO_8859_1).trim();
                s = s.replace("\u0000", "");
                if (!s.isEmpty()) {
                    return s;
                }
            }
        } catch (RuntimeException ex) {
            // fall back to the file name
        }
        return file.getName();
    }

    /** true for RGB printer profiles: the converted image can be printed directly. */
    public boolean isRgb() {
        return printer.getColorSpaceType() == ColorSpace.TYPE_RGB;
    }

    /**
     * The image in the colours of the printer (for an RGB printer profile).
     * The printer driver must not manage colours itself then.
     */
    public BufferedImage toPrinter(BufferedImage srgb) {
        if (!isRgb()) {
            return srgb;
        }
        int w = srgb.getWidth(), h = srgb.getHeight();
        BufferedImage in = srgb;
        if (srgb.getType() != BufferedImage.TYPE_INT_RGB && srgb.getType() != BufferedImage.TYPE_INT_ARGB) {
            in = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = in.createGraphics();
            g.drawImage(srgb, 0, 0, null);
            g.dispose();
        }
        java.awt.image.ColorModel cm = new java.awt.image.ComponentColorModel(new ICC_ColorSpace(printer),
                false, false, java.awt.Transparency.OPAQUE, java.awt.image.DataBuffer.TYPE_BYTE);
        java.awt.image.WritableRaster raster = cm.createCompatibleWritableRaster(w, h);
        new java.awt.image.ColorConvertOp(null).filter(in, new BufferedImage(cm, raster, false, null));
        // the device values go to the printer unchanged (no colour management in the driver)
        byte[] dev = ((java.awt.image.DataBufferByte) raster.getDataBuffer()).getData();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] px = ((java.awt.image.DataBufferInt) out.getRaster().getDataBuffer()).getData();
        for (int i = 0, j = 0; i < px.length; i++, j += 3) {
            px[i] = ((dev[j] & 0xFF) << 16) | ((dev[j + 1] & 0xFF) << 8) | (dev[j + 2] & 0xFF);
        }
        return out;
    }

    // ------------------------------------------------------------------
    // soft proof
    // ------------------------------------------------------------------
    /** Proof colour (RGB) of an sRGB colour (RGB). */
    public int proof(int rgb) {
        int[] l = lut();
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        // trilinear interpolation in the grid
        float fr = r * (GRID - 1) / 255f, fg = g * (GRID - 1) / 255f, fb = b * (GRID - 1) / 255f;
        int r0 = Math.min(GRID - 2, (int) fr), g0 = Math.min(GRID - 2, (int) fg), b0 = Math.min(GRID - 2, (int) fb);
        float tr = fr - r0, tg = fg - g0, tb = fb - b0;
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            float c000 = ch(l, r0, g0, b0, shift), c100 = ch(l, r0 + 1, g0, b0, shift);
            float c010 = ch(l, r0, g0 + 1, b0, shift), c110 = ch(l, r0 + 1, g0 + 1, b0, shift);
            float c001 = ch(l, r0, g0, b0 + 1, shift), c101 = ch(l, r0 + 1, g0, b0 + 1, shift);
            float c011 = ch(l, r0, g0 + 1, b0 + 1, shift), c111 = ch(l, r0 + 1, g0 + 1, b0 + 1, shift);
            float c00 = c000 + (c100 - c000) * tr, c10 = c010 + (c110 - c010) * tr;
            float c01 = c001 + (c101 - c001) * tr, c11 = c011 + (c111 - c011) * tr;
            float c0 = c00 + (c10 - c00) * tg, c1 = c01 + (c11 - c01) * tg;
            int v = Math.round(c0 + (c1 - c0) * tb);
            out |= Math.max(0, Math.min(255, v)) << shift;
        }
        return out;
    }

    /** Applies the soft proof to ARGB pixels in place. */
    public void proof(int[] argb) {
        lut();
        IntStream.range(0, (argb.length + 4095) / 4096).parallel().forEach(block -> {
            int end = Math.min(argb.length, (block + 1) * 4096);
            int lastIn = -1, lastOut = 0;
            for (int i = block * 4096; i < end; i++) {
                int p = argb[i];
                if (p != lastIn) {
                    lastIn = p;
                    lastOut = (p & 0xFF000000) | proof(p & 0xFFFFFF);
                }
                argb[i] = lastOut;
            }
        });
    }

    private static float ch(int[] l, int r, int g, int b, int shift) {
        return (l[(r * GRID + g) * GRID + b] >> shift) & 0xFF;
    }

    private int[] lut() {
        int[] l = lut;
        if (l == null) {
            synchronized (this) {
                l = lut;
                if (l == null) {
                    l = buildLut();
                    lut = l;
                }
            }
        }
        return l;
    }

    /**
     * sRGB -> printer (chosen intent) -> sRGB (relative colorimetric, so the
     * paper and the lost colours show).
     */
    private int[] buildLut() {
        int n = GRID * GRID * GRID;
        BufferedImage grid = new BufferedImage(n, 1, BufferedImage.TYPE_INT_RGB);
        for (int r = 0; r < GRID; r++) {
            for (int g = 0; g < GRID; g++) {
                for (int b = 0; b < GRID; b++) {
                    int rgb = (Math.round(r * 255f / (GRID - 1)) << 16) | (Math.round(g * 255f / (GRID - 1)) << 8)
                            | Math.round(b * 255f / (GRID - 1));
                    grid.setRGB((r * GRID + g) * GRID + b, 0, rgb);
                }
            }
        }
        ICC_ColorSpace printerSpace = new ICC_ColorSpace(printer);
        float[][] printed = convert(grid, printerSpace);
        // back to the screen: relative colorimetric from the printer space
        byte[] data = printer.getData();
        setIntent(data, ICC_Profile.icRelativeColorimetric);
        ICC_ColorSpace back = new ICC_ColorSpace(ICC_Profile.getInstance(data));
        ColorSpace srgb = ColorSpace.getInstance(ColorSpace.CS_sRGB);
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            float[] c = srgb.fromCIEXYZ(back.toCIEXYZ(printed[i]));
            out[i] = (clamp(c[0]) << 16) | (clamp(c[1]) << 8) | clamp(c[2]);
        }
        return out;
    }

    /** Pixels of an sRGB image converted into a colour space: one float[] per pixel. */
    private static float[][] convert(BufferedImage srgb, ColorSpace to) {
        int w = srgb.getWidth(), h = srgb.getHeight();
        int[] px = srgb.getRGB(0, 0, w, h, null, 0, w);
        // ColorConvertOp handles the intent from the profile header
        BufferedImage in = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        in.setRGB(0, 0, w, h, px, 0, w);
        java.awt.image.ColorModel cm = new java.awt.image.ComponentColorModel(to, false, false,
                java.awt.Transparency.OPAQUE, java.awt.image.DataBuffer.TYPE_FLOAT);
        java.awt.image.WritableRaster raster = cm.createCompatibleWritableRaster(w, h);
        BufferedImage dst = new BufferedImage(cm, raster, false, null);
        new java.awt.image.ColorConvertOp(null).filter(in, dst);
        int bands = to.getNumComponents();
        float[][] rows = new float[w * h][];
        float[] tmp = new float[bands];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                rows[y * w + x] = raster.getPixel(x, y, tmp).clone();
            }
        }
        return rows;
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255)));
    }

    /** ICC files in the usual system folders (for the file chooser's start folder). */
    public static File profileFolder() {
        String os = System.getProperty("os.name", "").toLowerCase();
        List<File> candidates = new ArrayList<>();
        if (os.contains("mac")) {
            candidates.add(new File(System.getProperty("user.home"), "Library/ColorSync/Profiles"));
            candidates.add(new File("/Library/ColorSync/Profiles"));
        } else if (os.contains("win")) {
            candidates.add(new File(System.getenv().getOrDefault("WINDIR", "C:\\Windows"), "System32\\spool\\drivers\\color"));
        } else {
            candidates.add(new File(System.getProperty("user.home"), ".local/share/icc"));
            candidates.add(new File("/usr/share/color/icc"));
        }
        for (File f : candidates) {
            if (f.isDirectory()) {
                return f;
            }
        }
        return new File(System.getProperty("user.home"));
    }
}
