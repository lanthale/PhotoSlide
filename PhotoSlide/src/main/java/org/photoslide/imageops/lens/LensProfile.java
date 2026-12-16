package org.photoslide.imageops.lens;

/**
 * The lens calibration for one photo (interpolated at its focal length and
 * f-number) and the correction math of lensfun (libs/lensfun/modifier.cpp,
 * mod-coord.cpp, mod-subpix.cpp, mod-color.cpp, LGPL 3; the formulas are
 * re-implemented here): coordinates are normalised to the real focal length,
 * the calibration terms (Hugin coordinates, r = 1 at half the short side of
 * the calibration sensor) are rescaled to it.
 *
 * Stored in the values of the lens correction tool ({@link #toValues},
 * {@link #fromValues}), so a photo keeps its correction without the database.
 */
public record LensProfile(String name, float focal, float aperture, float imageCrop, float calibCrop,
        float calibAspect, float realFocal, float centerX, float centerY,
        int distModel, float[] dist, int tcaModel, float[] tca, float[] vig) {

    // positions inside the block of values
    public static final int ON = 0, USE_DIST = 1, USE_TCA = 2, USE_VIG = 3, IMAGE_CROP = 4, CALIB_CROP = 5,
            CALIB_ASPECT = 6, REAL_FOCAL = 7, CENTER_X = 8, CENTER_Y = 9, DIST_MODEL = 10, DIST = 11,
            TCA_MODEL = 14, TCA = 15, HAS_VIG = 21, VIG = 22, FOCAL = 25, APERTURE = 26, HASH_HI = 27,
            HASH_LO = 28, SEARCHED = 29;
    public static final int COUNT = 30;

    /** Default block: no profile, all three corrections on once one is chosen. */
    public static float[] defaults() {
        float[] d = new float[COUNT];
        d[USE_DIST] = 1;
        d[USE_TCA] = 1;
        d[USE_VIG] = 1;
        return d;
    }

    public boolean hasDistortion() {
        return distModel != 0;
    }

    public boolean hasTca() {
        return tcaModel != 0;
    }

    public boolean hasVignetting() {
        return vig != null;
    }

    /** Writes this profile into a block (switched on, the three switches kept). */
    public void toValues(float[] v, int at) {
        v[at + ON] = 1;
        v[at + IMAGE_CROP] = imageCrop;
        v[at + CALIB_CROP] = calibCrop;
        v[at + CALIB_ASPECT] = calibAspect;
        v[at + REAL_FOCAL] = realFocal;
        v[at + CENTER_X] = centerX;
        v[at + CENTER_Y] = centerY;
        v[at + DIST_MODEL] = distModel;
        System.arraycopy(dist, 0, v, at + DIST, 3);
        v[at + TCA_MODEL] = tcaModel;
        System.arraycopy(tca, 0, v, at + TCA, 6);
        v[at + HAS_VIG] = vig == null ? 0 : 1;
        for (int i = 0; i < 3; i++) {
            v[at + VIG + i] = vig == null ? 0 : vig[i];
        }
        v[at + FOCAL] = focal;
        v[at + APERTURE] = aperture;
        int h = name == null ? 0 : name.hashCode();
        v[at + HASH_HI] = (h >>> 16) & 0xFFFF;
        v[at + HASH_LO] = h & 0xFFFF;
        v[at + SEARCHED] = 1;
    }

    /** The profile of a block, null if none is switched on. */
    public static LensProfile fromValues(float[] v, int at) {
        if (v.length < at + COUNT || v[at + ON] == 0 || v[at + REAL_FOCAL] <= 0) {
            return null;
        }
        float[] d = new float[3];
        System.arraycopy(v, at + DIST, d, 0, 3);
        float[] t = new float[6];
        System.arraycopy(v, at + TCA, t, 0, 6);
        float[] g = null;
        if (v[at + HAS_VIG] != 0) {
            g = new float[3];
            System.arraycopy(v, at + VIG, g, 0, 3);
        }
        return new LensProfile(null, v[at + FOCAL], v[at + APERTURE], v[at + IMAGE_CROP], v[at + CALIB_CROP],
                v[at + CALIB_ASPECT], v[at + REAL_FOCAL], v[at + CENTER_X], v[at + CENTER_Y],
                Math.round(v[at + DIST_MODEL]), d, Math.round(v[at + TCA_MODEL]), t, g);
    }

    /** Hash of the lens name stored in a block (0 = none). */
    public static int hash(float[] v, int at) {
        return ((Math.round(v[at + HASH_HI]) & 0xFFFF) << 16) | (Math.round(v[at + HASH_LO]) & 0xFFFF);
    }

    // ------------------------------------------------------------------
    // correction
    // ------------------------------------------------------------------
    /**
     * Correction for an image of w x h pixels.
     *
     * @param distortion correct the distortion
     * @param tca correct the lateral chromatic aberration
     * @param vignetting correct the vignetting
     */
    public Mapper mapper(int w, int h, boolean distortion, boolean tca, boolean vignetting) {
        return new Mapper(this, w, h, distortion && hasDistortion(), tca && hasTca(), vignetting && hasVignetting());
    }

    /**
     * Maps a pixel of the corrected image to its position in the photo, per
     * colour channel, and gives the brightness gain against vignetting.
     */
    public static final class Mapper {

        private final double ns;      // pixels -> normalised
        private final double cx, cy;  // lens centre, normalised
        private final int dm;
        private final double d0, d1, d2;
        private final int tm;
        private final double[] t = new double[6];
        private final boolean vig;
        private final double v0, v1, v2;
        private final boolean geometry;
        private double scale = 1;     // output zoom, so no empty edges show

        Mapper(LensProfile p, int w, int h, boolean dist, boolean tca, boolean vignetting) {
            int width = Math.max(1, w - 1);
            int height = Math.max(1, h - 1);
            double crop = p.imageCrop() > 0 ? p.imageCrop() : p.calibCrop();
            ns = Math.hypot(36, 24) / crop / Math.hypot(width + 1.0, height + 1.0) / p.realFocal();
            double size = Math.min(width, height);
            cx = (width / 2.0 + size / 2.0 * p.centerX()) * ns;
            cy = (height / 2.0 + size / 2.0 * p.centerY()) * ns;

            double hugin = Math.hypot(36, 24) / p.calibCrop() / Math.hypot(p.calibAspect(), 1) / 2.0;
            double s = p.realFocal() / hugin;
            if (dist) {
                dm = p.distModel();
                double a = p.dist()[0], b = p.dist()[1], c = p.dist()[2];
                switch (dm) {
                    case LensDatabase.Distortion.POLY3 -> {
                        double dd = 1 - a;
                        d0 = a * s * s / (dd * dd * dd);
                        d1 = 0;
                        d2 = 0;
                    }
                    case LensDatabase.Distortion.POLY5 -> {
                        d0 = a * s * s;
                        d1 = b * Math.pow(s, 4);
                        d2 = 0;
                    }
                    default -> {
                        double dd = 1 - a - b - c;
                        d0 = a * Math.pow(s, 3) / Math.pow(dd, 4);
                        d1 = b * s * s / Math.pow(dd, 3);
                        d2 = c * s / (dd * dd);
                    }
                }
            } else {
                dm = 0;
                d0 = d1 = d2 = 0;
            }
            if (tca) {
                tm = p.tcaModel();
                for (int i = 0; i < 6; i++) {
                    t[i] = p.tca()[i];
                }
                if (tm == LensDatabase.Tca.POLY3) {
                    t[2] *= s;
                    t[3] *= s;
                    t[4] *= s * s;
                    t[5] *= s * s;
                }
            } else {
                tm = 0;
            }
            vig = vignetting;
            if (vignetting) {
                double sv = p.realFocal() / (Math.hypot(36, 24) / p.calibCrop() / 2.0);
                v0 = p.vig()[0] * sv * sv;
                v1 = p.vig()[1] * Math.pow(sv, 4);
                v2 = p.vig()[2] * Math.pow(sv, 6);
            } else {
                v0 = v1 = v2 = 0;
            }
            geometry = dm != 0 || tm != 0;
            if (dm != 0) {
                scale = autoScale(w, h);
            }
        }

        /** true if pixels move (distortion or colour fringes). */
        public boolean movesPixels() {
            return geometry;
        }

        /** true if the brightness changes (vignetting). */
        public boolean changesBrightness() {
            return vig;
        }

        /**
         * Position in the photo for the pixel (x, y) of the corrected image.
         *
         * @param c colour channel 0 = red, 1 = green, 2 = blue
         * @param out receives x, y
         */
        public void map(double x, double y, int c, double[] out) {
            if (!geometry) {
                out[0] = x;
                out[1] = y;
                return;
            }
            double u = (x * ns - cx) * scale;
            double v = (y * ns - cy) * scale;
            double r2 = u * u + v * v;
            double f = switch (dm) {
                case LensDatabase.Distortion.POLY3 -> 1 + d0 * r2;
                case LensDatabase.Distortion.POLY5 -> 1 + d0 * r2 + d1 * r2 * r2;
                case LensDatabase.Distortion.PTLENS -> {
                    double r = Math.sqrt(r2);
                    yield d0 * r2 * r + d1 * r2 + d2 * r + 1;
                }
                default -> 1;
            };
            u *= f;
            v *= f;
            if (c != 1 && tm != 0) {
                double g;
                if (tm == LensDatabase.Tca.LINEAR) {
                    g = c == 0 ? t[0] : t[1];
                } else {
                    double rr2 = u * u + v * v;
                    double rr = Math.sqrt(rr2);
                    g = c == 0 ? t[4] * rr2 + t[2] * rr + t[0] : t[5] * rr2 + t[3] * rr + t[1];
                }
                u *= g;
                v *= g;
            }
            out[0] = (u + cx) / ns;
            out[1] = (v + cy) / ns;
        }

        /** Brightness factor (linear light) for a position in the photo. */
        public double gain(double x, double y) {
            if (!vig) {
                return 1;
            }
            double u = x * ns - cx;
            double v = y * ns - cy;
            double r2 = u * u + v * v;
            double c = 1 + v0 * r2 + v1 * r2 * r2 + v2 * r2 * r2 * r2;
            return c <= 0.05 ? 20 : 1 / c;
        }

        /**
         * Largest zoom factor (at most 1.5) for which every border pixel of
         * the corrected image maps into the photo, so no empty or smeared
         * edge shows.
         */
        private double autoScale(int w, int h) {
            double lo = 0.5, hi = 1.5;
            double[] o = new double[2];
            for (int it = 0; it < 32; it++) {
                double mid = (lo + hi) / 2;
                scale = mid;
                if (inside(w, h, o)) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            return lo;
        }

        private boolean inside(int w, int h, double[] o) {
            int n = 32;
            for (int i = 0; i <= n; i++) {
                double fx = (w - 1) * (double) i / n;
                double fy = (h - 1) * (double) i / n;
                double[][] pts = {{fx, 0}, {fx, h - 1}, {0, fy}, {w - 1, fy}};
                for (double[] p : pts) {
                    map(p[0], p[1], 1, o);
                    if (o[0] < -0.5 || o[1] < -0.5 || o[0] > w - 0.5 || o[1] > h - 0.5) {
                        return false;
                    }
                }
            }
            return true;
        }
    }
}
