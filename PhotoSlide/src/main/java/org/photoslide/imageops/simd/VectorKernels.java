package org.photoslide.imageops.simd;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.IntVector;
import jdk.incubator.vector.ShortVector;
import jdk.incubator.vector.VectorMask;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorShape;
import jdk.incubator.vector.VectorSpecies;
import org.photoslide.imageops.BlendMode;

/**
 * Simd.Kernels with the Vector API. Only loaded by Simd when the module
 * jdk.incubator.vector is present. The rest of each row (fewer values than
 * one vector) is computed scalar.
 *
 * The convolutions add the taps in the same order as the scalar loops and
 * use no fused multiply-add, so their floats are identical.
 */
final class VectorKernels implements Simd.Kernels {

    private static final VectorSpecies<Float> S = FloatVector.SPECIES_PREFERRED;
    /** ints with as many lanes as S (same bit size) */
    private static final VectorSpecies<Integer> I = VectorSpecies.of(int.class, S.vectorShape());
    /** shorts with as many lanes as S (half the bit size) */
    private static final VectorSpecies<Short> H = VectorSpecies.of(short.class,
            VectorShape.forBitSize(S.vectorBitSize() / 2));
    private static final float TO_UNIT = 1f / 65535f;

    @Override
    public void pow(float[] a, float p, float[] out, int n) {
        FloatVector vp = FloatVector.broadcast(S, p);
        int i = 0;
        for (int end = S.loopBound(n); i < end; i += S.length()) {
            FloatVector.fromArray(S, a, i).lanewise(VectorOperators.POW, vp).intoArray(out, i);
        }
        for (; i < n; i++) {
            out[i] = (float) Math.pow(a[i], p);
        }
    }

    @Override
    public void powRatio(float[] a, float[] b, float p, float q, float[] out, int n) {
        FloatVector vp = FloatVector.broadcast(S, p);
        FloatVector vq = FloatVector.broadcast(S, q);
        int i = 0;
        for (int end = S.loopBound(n); i < end; i += S.length()) {
            FloatVector va = FloatVector.fromArray(S, a, i);
            FloatVector vb = FloatVector.fromArray(S, b, i);
            va.lanewise(VectorOperators.POW, vp)
                    .mul(vb.div(va).lanewise(VectorOperators.POW, vq))
                    .intoArray(out, i);
        }
        for (; i < n; i++) {
            out[i] = (float) (Math.pow(a[i], p) * Math.pow(b[i] / a[i], q));
        }
    }

    @Override
    public void exp(float[] a, float[] out, int n) {
        int i = 0;
        for (int end = S.loopBound(n); i < end; i += S.length()) {
            FloatVector.fromArray(S, a, i).lanewise(VectorOperators.EXP).intoArray(out, i);
        }
        for (; i < n; i++) {
            out[i] = (float) Math.exp(a[i]);
        }
    }

    @Override
    public void convolve(float[] in, int inOff, float[] k, float[] out, int outOff, int n) {
        final int taps = k.length;
        int x = 0;
        for (int end = S.loopBound(n); x < end; x += S.length()) {
            FloatVector acc = FloatVector.zero(S);
            for (int t = 0; t < taps; t++) {
                acc = acc.add(FloatVector.fromArray(S, in, inOff + x + t).mul(k[t]));
            }
            acc.intoArray(out, outOff + x);
        }
        for (; x < n; x++) {
            float s = 0;
            for (int t = 0; t < taps; t++) {
                s += k[t] * in[inOff + x + t];
            }
            out[outOff + x] = s;
        }
    }

    @Override
    public void convolveRows(float[] in, int[] rowOff, float[] k, float[] out, int outOff, int n) {
        final int taps = k.length;
        int x = 0;
        for (int end = S.loopBound(n); x < end; x += S.length()) {
            FloatVector acc = FloatVector.zero(S);
            for (int t = 0; t < taps; t++) {
                acc = acc.add(FloatVector.fromArray(S, in, rowOff[t] + x).mul(k[t]));
            }
            acc.intoArray(out, outOff + x);
        }
        for (; x < n; x++) {
            float s = 0;
            for (int t = 0; t < taps; t++) {
                s += k[t] * in[rowOff[t] + x];
            }
            out[outOff + x] = s;
        }
    }

    @Override
    public void convolve16(short[] s, int[] rowOff, float[] k, int size, short[] d, int dOff, int n) {
        int j = 0;
        for (int end = S.loopBound(n); j < end; j += S.length()) {
            FloatVector acc = FloatVector.zero(S);
            for (int ty = 0, t = 0; ty < size; ty++) {
                int row = rowOff[ty] + j;
                for (int tx = 0; tx < size; tx++, t++) {
                    acc = acc.add(load16(s, row + 3 * tx).mul(k[t]));
                }
            }
            store16(acc.div(65535f), d, dOff + j);
        }
        for (; j < n; j++) {
            float a = 0;
            for (int ty = 0, t = 0; ty < size; ty++) {
                int row = rowOff[ty] + j;
                for (int tx = 0; tx < size; tx++, t++) {
                    a += k[t] * (s[row + 3 * tx] & 0xFFFF);
                }
            }
            d[dOff + j] = to16(a / 65535f);
        }
    }

    @Override
    public void blend(BlendMode mode, short[] f, short[] b, int off, int n, float[] op3, float opacity) {
        final FloatVector vop = FloatVector.broadcast(S, opacity);
        int i = 0;
        for (int end = S.loopBound(n); i < end; i += S.length()) {
            FloatVector op = op3 == null ? vop : FloatVector.fromArray(S, op3, i);
            FloatVector bv = load16(b, off + i).mul(TO_UNIT);
            FloatVector fv = load16(f, off + i).mul(TO_UNIT);
            FloatVector v = bv.add(op.mul(blend(mode, fv, bv).sub(bv)));
            // Math.round for the values that are not clamped to 0 anyway
            IntVector q = (IntVector) v.mul(65535f).add(0.5f).convertShape(VectorOperators.F2I, I, 0);
            ShortVector out = (ShortVector) q.max(0).min(65535).convertShape(VectorOperators.I2S, H, 0);
            VectorMask<Short> keep = op.compare(VectorOperators.LE, 0f).cast(H);
            out.blend(ShortVector.fromArray(H, b, off + i), keep).intoArray(f, off + i);
        }
        for (; i < n; i++) {
            float op = op3 == null ? opacity : op3[i];
            int k = off + i;
            if (op <= 0f) {
                f[k] = b[k];
                continue;
            }
            float bv = (b[k] & 0xFFFF) * TO_UNIT;
            float fv = (f[k] & 0xFFFF) * TO_UNIT;
            int q = Math.round((bv + op * (mode.blend(fv, bv) - bv)) * 65535f);
            f[k] = (short) (q < 0 ? 0 : (q > 65535 ? 65535 : q));
        }
    }

    @Override
    public void bilateral(float[] la, float[] lb, int from, int to, float[] spatial, float toIndex,
            float rangeScale, int limit, float[] outA, float[] outB) {
        final int taps = spatial.length;
        final int r = taps / 2;
        final FloatVector zero = FloatVector.zero(S);
        int k = from;
        for (int end = from + S.loopBound(to - from); k < end; k += S.length()) {
            FloatVector a0 = FloatVector.fromArray(S, la, k);
            FloatVector b0 = lb == null ? null : FloatVector.fromArray(S, lb, k);
            FloatVector numA = zero, numB = zero, den = zero;
            for (int j = 0; j < taps; j++) {
                FloatVector va = FloatVector.fromArray(S, la, k - r + j);
                FloatVector da = va.sub(a0);
                FloatVector d2 = da.mul(da);
                FloatVector vb = null;
                if (lb != null) {
                    vb = FloatVector.fromArray(S, lb, k - r + j);
                    FloatVector db = vb.sub(b0);
                    d2 = d2.add(db.mul(db));
                }
                FloatVector x = d2.mul(toIndex);
                // the table index of the scalar loop, and its entry computed directly
                FloatVector ri = (FloatVector) x.convertShape(VectorOperators.F2I, I, 0)
                        .convertShape(VectorOperators.I2F, S, 0);
                FloatVector f = expNegative(ri.mul(rangeScale)).mul(spatial[j])
                        .blend(zero, x.compare(VectorOperators.GE, (float) limit));
                numA = numA.add(f.mul(va));
                if (lb != null) {
                    numB = numB.add(f.mul(vb));
                }
                den = den.add(f);
            }
            VectorMask<Float> none = den.compare(VectorOperators.LE, 0f);
            numA.div(den).blend(a0, none).intoArray(outA, k);
            if (lb != null) {
                numB.div(den).blend(b0, none).intoArray(outB, k);
            }
        }
        for (; k < to; k++) {
            float a0 = la[k];
            float b0 = lb == null ? 0 : lb[k];
            float numA = 0, numB = 0, den = 0;
            for (int j = 0; j < taps; j++) {
                int kk = k - r + j;
                float da = la[kk] - a0;
                float d2 = da * da;
                if (lb != null) {
                    float db = lb[kk] - b0;
                    d2 += db * db;
                }
                float x = d2 * toIndex;
                if (x >= limit) {
                    continue;
                }
                float f = spatial[j] * (float) Math.exp(rangeScale * (int) x);
                numA += f * la[kk];
                if (lb != null) {
                    numB += f * lb[kk];
                }
                den += f;
            }
            outA[k] = den > 0 ? numA / den : a0;
            if (lb != null) {
                outB[k] = den > 0 ? numB / den : b0;
            }
        }
    }

    @Override
    public boolean canBlend(BlendMode mode) {
        return switch (mode) {
            case NORMAL, AVERAGE, MULTIPLY, SCREEN, DARKEN, LIGHTEN, DIFFERENCE, NEGATION, EXCLUSION,
                    OVERLAY, HARD_LIGHT, SOFT_LIGHT -> true;
            default -> false;
        };
    }

    /** BlendMode.blend in vectors, same operations in the same order. */
    private static FloatVector blend(BlendMode mode, FloatVector f, FloatVector b) {
        return switch (mode) {
            case NORMAL -> f;
            case AVERAGE -> f.add(b).mul(0.5f);
            case MULTIPLY -> f.mul(b);
            case SCREEN -> one().sub(one().sub(f).mul(one().sub(b)));
            case DARKEN -> f.min(b);
            case LIGHTEN -> f.max(b);
            case DIFFERENCE -> f.sub(b).abs();
            case NEGATION -> one().sub(one().sub(f).sub(b).abs());
            case EXCLUSION -> f.add(b).sub(f.mul(2f).mul(b));
            case OVERLAY -> overlay(f, b, b);
            case HARD_LIGHT -> overlay(f, b, f);
            case SOFT_LIGHT -> {
                FloatVector m = f.mul(b);
                FloatVector s = one().sub(one().sub(f).mul(one().sub(b)));
                yield one().sub(b).mul(m).add(b.mul(s));
            }
            default -> throw new IllegalArgumentException(mode.name());
        };
    }

    /** c < 0.5 ? 2 * f * b : 1 - 2 * (1 - f) * (1 - b) */
    private static FloatVector overlay(FloatVector f, FloatVector b, FloatVector c) {
        FloatVector low = f.mul(2f).mul(b);
        FloatVector high = one().sub(one().sub(f).mul(2f).mul(one().sub(b)));
        return high.blend(low, c.compare(VectorOperators.LT, 0.5f));
    }

    private static final float LOG2E = 1.44269504f;
    private static final float LN2 = 0.693147181f;

    /**
     * e^x for x in [-80, 0], inline instead of the library call of
     * VectorOperators.EXP: 2^n from the exponent bits times a degree 8
     * Taylor polynomial of e^g, g in (-ln 2, 0] (relative error about 1e-7).
     */
    private static FloatVector expNegative(FloatVector x) {
        FloatVector y = x.mul(LOG2E);
        IntVector n = (IntVector) y.convertShape(VectorOperators.F2I, I, 0);   // towards 0: ceil for y <= 0
        FloatVector g = y.sub((FloatVector) n.convertShape(VectorOperators.I2F, S, 0)).mul(LN2);
        FloatVector p = FloatVector.broadcast(S, 1f / 40320);
        p = p.fma(g, FloatVector.broadcast(S, 1f / 5040));
        p = p.fma(g, FloatVector.broadcast(S, 1f / 720));
        p = p.fma(g, FloatVector.broadcast(S, 1f / 120));
        p = p.fma(g, FloatVector.broadcast(S, 1f / 24));
        p = p.fma(g, FloatVector.broadcast(S, 1f / 6));
        p = p.fma(g, FloatVector.broadcast(S, 0.5f));
        p = p.fma(g, FloatVector.broadcast(S, 1f));
        p = p.fma(g, FloatVector.broadcast(S, 1f));
        FloatVector pow2n = n.add(127).lanewise(VectorOperators.LSHL, 23).reinterpretAsFloats();
        return p.mul(pow2n);
    }

    private static FloatVector one() {
        return FloatVector.broadcast(S, 1f);
    }

    /** S.length() unsigned 16 bit values from a[i] as floats 0..65535. */
    private static FloatVector load16(short[] a, int i) {
        return (FloatVector) ShortVector.fromArray(H, a, i)
                .convertShape(VectorOperators.ZERO_EXTEND_S2I, I, 0)
                .convertShape(VectorOperators.I2F, S, 0);
    }

    /** Planes.to16 of each lane into d[i..]. */
    private static void store16(FloatVector v, short[] d, int i) {
        IntVector q = (IntVector) v.mul(65535f).add(0.5f).convertShape(VectorOperators.F2I, I, 0);
        ((ShortVector) q.max(0).min(65535).convertShape(VectorOperators.I2S, H, 0)).intoArray(d, i);
    }

    /** Same as Planes.to16 (not used to keep this class free of the filter package). */
    private static short to16(float v) {
        int q = (int) (v * 65535f + 0.5f);
        return (short) (q < 0 ? 0 : (q > 65535 ? 65535 : q));
    }
}
