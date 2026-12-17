package org.photoslide.imageops.simd;

import java.util.logging.Level;
import org.photoslide.imageops.BlendMode;
import java.util.logging.Logger;

/**
 * Per element math on float rows with the SIMD units of the CPU (Vector API,
 * module jdk.incubator.vector). pow and exp in float vectors are several
 * times faster than Math.pow / Math.exp in double, with an error below one
 * 16 bit step. The convolutions (Gaussian blur, hi pass) give the same
 * floats as the scalar loops (same order of additions, no fused
 * multiply-add); blending differs by at most one 16 bit step.
 *
 * Only enabled if the module is in the boot layer (java --add-modules
 * jdk.incubator.vector) and a short measurement shows that it is faster on
 * this CPU (without vector math intrinsics it is slower). Filters check
 * {@link #ENABLED} and otherwise keep their scalar code. Switch off with
 * -Dphotoslide.simd=false.
 */
public final class Simd {

    private static final Logger LOG = Logger.getLogger(Simd.class.getName());

    /** The math of one implementation. */
    interface Kernels {

        /** out[i] = a[i]^p (a[i] >= 0) */
        void pow(float[] a, float p, float[] out, int n);

        /** out[i] = a[i]^p * (b[i] / a[i])^q (a[i] > 0, b[i] >= 0) */
        void powRatio(float[] a, float[] b, float p, float q, float[] out, int n);

        /** out[i] = e^a[i] */
        void exp(float[] a, float[] out, int n);

        /** out[outOff + x] = sum over t of k[t] * in[inOff + x + t], for x in [0, n) */
        void convolve(float[] in, int inOff, float[] k, float[] out, int outOff, int n);

        /** out[outOff + x] = sum over t of k[t] * in[rowOff[t] + x], for x in [0, n) */
        void convolveRows(float[] in, int[] rowOff, float[] k, float[] out, int outOff, int n);

        /**
         * 2D convolution of interleaved 16 bit RGB, size x size taps:
         * d[dOff + j] = to16(sum over (ty, tx) of k[ty * size + tx]
         * * u16(s[rowOff[ty] + j + 3 * tx]) / 65535), for j in [0, n).
         */
        void convolve16(short[] s, int[] rowOff, float[] k, int size, short[] d, int dOff, int n);

        /**
         * f[i] = round16(b + op * (mode(f, b) - b)) on values 0..1, for i in
         * [off, off + n); op = op3[i - off] or opacity if op3 is null; where
         * op <= 0 f[i] = b[i]. Only for modes where canBlend is true.
         */
        void blend(BlendMode mode, short[] f, short[] b, int off, int n, float[] op3, float opacity);

        /** @return true if blend supports the mode */
        boolean canBlend(BlendMode mode);

        /**
         * One line of SeparableBilateral for the positions k in [from, to),
         * whose taps k - r .. k + r (r = spatial.length / 2) lie in the line:
         * weights spatial[j] * e^(rangeScale * (int) (d2 * toIndex)), 0 where
         * d2 * toIndex >= limit; d2 is the squared distance of la (and lb)
         * to the centre. Writes the weighted means to outA (and outB), or
         * the centre value where all weights are 0. lb and outB may be null.
         */
        void bilateral(float[] la, float[] lb, int from, int to, float[] spatial, float toIndex,
                float rangeScale, int limit, float[] outA, float[] outB);
    }

    /** Measurements before the Vector API counts as slower (see load). */
    private static final int MEASURE_ROUNDS = 4;

    private static final Kernels KERNELS = load();

    /** true = the methods of this class use the Vector API. */
    public static final boolean ENABLED = KERNELS != null;

    private Simd() {
    }

    public static void pow(float[] a, float p, float[] out, int n) {
        KERNELS.pow(a, p, out, n);
    }

    public static void powRatio(float[] a, float[] b, float p, float q, float[] out, int n) {
        KERNELS.powRatio(a, b, p, q, out, n);
    }

    public static void exp(float[] a, float[] out, int n) {
        KERNELS.exp(a, out, n);
    }

    /** See {@link Kernels#convolve}; same result as the scalar loop. */
    public static void convolve(float[] in, int inOff, float[] k, float[] out, int outOff, int n) {
        KERNELS.convolve(in, inOff, k, out, outOff, n);
    }

    /** See {@link Kernels#convolveRows}; same result as the scalar loop. */
    public static void convolveRows(float[] in, int[] rowOff, float[] k, float[] out, int outOff, int n) {
        KERNELS.convolveRows(in, rowOff, k, out, outOff, n);
    }

    /** See {@link Kernels#convolve16}; same result as the scalar loop. */
    public static void convolve16(short[] s, int[] rowOff, float[] k, int size, short[] d, int dOff, int n) {
        KERNELS.convolve16(s, rowOff, k, size, d, dOff, n);
    }

    /** See {@link Kernels#blend}; at most one 16 bit step from the scalar loop. */
    public static void blend(BlendMode mode, short[] f, short[] b, int off, int n, float[] op3, float opacity) {
        KERNELS.blend(mode, f, b, off, n, op3, opacity);
    }

    /** See {@link Kernels#bilateral}; at most one 16 bit step from the table of the scalar loop. */
    public static void bilateral(float[] la, float[] lb, int from, int to, float[] spatial, float toIndex,
            float rangeScale, int limit, float[] outA, float[] outB) {
        KERNELS.bilateral(la, lb, from, to, spatial, toIndex, rangeScale, limit, outA, outB);
    }

    /** @return true if SIMD is enabled and blend supports the mode */
    public static boolean canBlend(BlendMode mode) {
        return ENABLED && KERNELS.canBlend(mode);
    }

    private static Kernels load() {
        if (!Boolean.parseBoolean(System.getProperty("photoslide.simd", "true"))
                || ModuleLayer.boot().findModule("jdk.incubator.vector").isEmpty()) {
            LOG.log(Level.INFO, "Vector API not used (start with --add-modules jdk.incubator.vector)");
            return null;
        }
        try {
            // loaded by name: the class needs the module, which may be missing
            Kernels vector = (Kernels) Class.forName("org.photoslide.imageops.simd.VectorKernels")
                    .getDeclaredConstructor().newInstance();
            Kernels scalar = new ScalarKernels();
            long tv = measure(vector);
            long ts = measure(scalar);
            // under load (first filter while thumbnails load) the JIT may not have compiled
            // the vector loop yet, and the interpreted Vector API is very slow: measure again
            int rounds = 1;
            while (tv >= ts && rounds < MEASURE_ROUNDS) {
                tv = Math.min(tv, measure(vector));
                ts = Math.min(ts, measure(scalar));
                rounds++;
            }
            boolean faster = tv < ts;
            LOG.log(Level.INFO, "Vector API {0}: pow {1} µs vector, {2} µs scalar ({3} rounds)",
                    new Object[]{faster ? "used" : "not used (slower on this CPU)", tv / 1000, ts / 1000, rounds});
            return faster ? vector : null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            LOG.log(Level.WARNING, "Vector API not available", ex);
            return null;
        }
    }

    /** Best time of a few runs of powRatio on one row of 16k values (includes warm up). */
    private static long measure(Kernels k) {
        int n = 16384;
        float[] a = new float[n];
        float[] b = new float[n];
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            a[i] = 0.001f + (i % 1000) / 1000f;
            b[i] = 0.002f + (i % 777) / 777f;
        }
        long best = Long.MAX_VALUE;
        for (int r = 0; r < 40; r++) {
            long t0 = System.nanoTime();
            k.powRatio(a, b, 0.33f, 1.5f, out, n);
            best = Math.min(best, System.nanoTime() - t0);
        }
        return best;
    }

    /** Scalar reference, only used to measure (the filters keep their own scalar code). */
    static final class ScalarKernels implements Kernels {

        @Override
        public void pow(float[] a, float p, float[] out, int n) {
            for (int i = 0; i < n; i++) {
                out[i] = (float) Math.pow(a[i], p);
            }
        }

        @Override
        public void powRatio(float[] a, float[] b, float p, float q, float[] out, int n) {
            for (int i = 0; i < n; i++) {
                out[i] = (float) (Math.pow(a[i], p) * Math.pow(b[i] / a[i], q));
            }
        }

        @Override
        public void exp(float[] a, float[] out, int n) {
            for (int i = 0; i < n; i++) {
                out[i] = (float) Math.exp(a[i]);
            }
        }

        // not measured: the filters keep their own scalar code for these

        @Override
        public void convolve(float[] in, int inOff, float[] k, float[] out, int outOff, int n) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void convolveRows(float[] in, int[] rowOff, float[] k, float[] out, int outOff, int n) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void convolve16(short[] s, int[] rowOff, float[] k, int size, short[] d, int dOff, int n) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void blend(BlendMode mode, short[] f, short[] b, int off, int n, float[] op3, float opacity) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean canBlend(BlendMode mode) {
            return false;
        }

        @Override
        public void bilateral(float[] la, float[] lb, int from, int to, float[] spatial, float toIndex,
                float rangeScale, int limit, float[] outA, float[] outB) {
            throw new UnsupportedOperationException();
        }
    }
}
