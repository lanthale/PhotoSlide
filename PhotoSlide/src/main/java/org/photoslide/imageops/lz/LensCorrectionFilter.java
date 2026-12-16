package org.photoslide.imageops.lz;


import org.photoslide.I18n;
import java.util.List;
import java.util.stream.IntStream;
import org.photoslide.datamodel.Filter16;
import org.photoslide.datamodel.Image16;
import org.photoslide.datamodel.RenderContext;
import org.photoslide.datamodel.WholeImageFilter16;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.ParamSpec;
import org.photoslide.imageops.lens.LensProfile;

/**
 * Lens correction: automatic from the lensfun profile of the lens
 * (distortion, colour fringes, vignetting; see LensProfile) and manual:
 * barrel / pincushion distortion (radial polynomial
 * r' = r (1 + k1 r^2 + k2 r^4), radius 1 = half the image diagonal) and
 * lateral chromatic aberration (red and blue scaled slightly against
 * green).
 *
 * Model and slider scaling as LightZone's manual mode (LensCorrectionsOperation,
 * lensfun POLY5 and linear TCA), Copyright (c) 2005-2011 Fabio Riccardi,
 * BSD-3-Clause, see THIRD-PARTY-NOTICES.md.
 */
public class LensCorrectionFilter extends AbstractImageFilter {

    public static final String NAME = "LensCorrectionFilter";

    private static final float K_SCALE = 1e-3f;
    private static final float TCA_SCALE = 1e-3f;

    /** first value of the lens profile block (values 0-3 are the manual sliders of older versions) */
    public static final int PROFILE = 4;

    private static final List<ParamSpec> PARAMS = List.of(
            ParamSpec.lens("profile", I18n.t("tool.param.lensProfile"), PROFILE, LensProfile.defaults()),
            ParamSpec.slider("k1", I18n.t("tool.param.distortionMain"), 0, -50f, 50f, 0f, 1f),
            ParamSpec.slider("k2", I18n.t("tool.param.distortionEdge"), 1, -50f, 50f, 0f, 1f),
            ParamSpec.slider("tcaRed", I18n.t("tool.param.fringeRed"), 2, -5f, 5f, 0f, 0.1f),
            ParamSpec.slider("tcaBlue", I18n.t("tool.param.fringeBlue"), 3, -5f, 5f, 0f, 0.1f));

    public LensCorrectionFilter() {
        super(NAME);
    }

    @Override
    public String displayName() {
        return I18n.t("tool.lensCorrection");
    }

    @Override
    public List<ParamSpec> params() {
        return PARAMS;
    }

    @Override
    protected Filter16 createFilter16(RenderContext ctx) {
        final float[] values = getValues();
        final double k1 = K_SCALE * values[0];
        final double k2 = K_SCALE * values[1];
        final double[] channelScale = {1 + TCA_SCALE * values[2], 1, 1 + TCA_SCALE * values[3]};
        final boolean manual = k1 != 0 || k2 != 0 || values[2] != 0 || values[3] != 0;
        final LensProfile profile = LensProfile.fromValues(values, PROFILE);
        if (!manual && profile == null) {
            return null;
        }
        final boolean useDist = values[PROFILE + LensProfile.USE_DIST] != 0;
        final boolean useTca = values[PROFILE + LensProfile.USE_TCA] != 0;
        final boolean useVig = values[PROFILE + LensProfile.USE_VIG] != 0;
        return (WholeImageFilter16) src -> {
            final int w = src.width();
            final int h = src.height();
            final LensProfile.Mapper lens = profile == null ? null : profile.mapper(w, h, useDist, useTca, useVig);
            final boolean moves = manual || (lens != null && lens.movesPixels());
            final boolean vig = lens != null && lens.changesBrightness();
            if (!moves && !vig) {
                return src;
            }
            // vignetting gain in the encoding of the data (linear light or sRGB-like)
            final double gamma = src.isLinear() ? 1 : 1 / 2.2;
            final short[] s = src.data();
            final Image16 out = Image16.blank(w, h, src.isLinear());
            final short[] d = out.data();
            final double cx = (w - 1) / 2.0;
            final double cy = (h - 1) / 2.0;
            final double norm = 1 / Math.hypot(w / 2.0, h / 2.0);
            IntStream.range(0, h).parallel().forEach(y -> {
                double[] p = new double[2];
                for (int x = 0; x < w; x++) {
                    // manual correction first (on the profile-corrected image) ...
                    double u = (x - cx) * norm;
                    double v = (y - cy) * norm;
                    double r2 = u * u + v * v;
                    double f = 1 + k1 * r2 + k2 * r2 * r2;
                    int o = (y * w + x) * 3;
                    for (int c = 0; c < 3; c++) {
                        double sx = u * f * channelScale[c] / norm + cx;
                        double sy = v * f * channelScale[c] / norm + cy;
                        // ... then the profile: position in the photo
                        if (lens != null) {
                            lens.map(sx, sy, c, p);
                            sx = p[0];
                            sy = p[1];
                        }
                        int value = sample(s, w, h, sx, sy, c) & 0xFFFF;
                        if (vig) {
                            double g = lens.gain(sx, sy);
                            if (gamma != 1) {
                                g = Math.pow(g, gamma);
                            }
                            value = (int) Math.min(65535, value * g + 0.5);
                        }
                        d[o + c] = (short) value;
                    }
                }
            });
            return out;
        };
    }

    /** Bilinear sample of one channel, edges repeated. */
    private static short sample(short[] s, int w, int h, double x, double y, int c) {
        x = Math.max(0, Math.min(w - 1, x));
        y = Math.max(0, Math.min(h - 1, y));
        int x0 = (int) x, y0 = (int) y;
        int x1 = Math.min(w - 1, x0 + 1), y1 = Math.min(h - 1, y0 + 1);
        double tx = x - x0, ty = y - y0;
        double a = (s[(y0 * w + x0) * 3 + c] & 0xFFFF) * (1 - tx) + (s[(y0 * w + x1) * 3 + c] & 0xFFFF) * tx;
        double b = (s[(y1 * w + x0) * 3 + c] & 0xFFFF) * (1 - tx) + (s[(y1 * w + x1) * 3 + c] & 0xFFFF) * tx;
        return (short) (int) (a + (b - a) * ty + 0.5);
    }
}
