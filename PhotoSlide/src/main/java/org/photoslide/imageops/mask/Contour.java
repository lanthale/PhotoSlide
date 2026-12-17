package org.photoslide.imageops.mask;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * One closed outline of a region, in pixels of the original image.
 *
 * @param points outline points (at least 3)
 * @param feather width of the soft edge in pixels of the original
 * @param smooth true = smooth curve through the points, false = polygon
 * @param sourceX for clone and spot: centre of the area copied into this
 * outline, NaN if not used
 * @param sourceY see sourceX
 * @param handles Bézier curve (LightZone's CubicBezierCurve): 2 * n points,
 * handles[2i] = handle "in" and handles[2i+1] = handle "out" of point i;
 * null = no Bézier curve (polygon or smooth spline)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Contour(List<Point> points, float feather, boolean smooth, double sourceX, double sourceY,
        List<Point> handles) {

    public record Point(double x, double y) {
    }

    public Contour {
        points = List.copyOf(points);
        handles = handles == null || handles.size() != 2 * points.size() ? null : List.copyOf(handles);
    }

    /** An outline without Bézier handles. */
    public Contour(List<Point> points, float feather, boolean smooth, double sourceX, double sourceY) {
        this(points, feather, smooth, sourceX, sourceY, null);
    }

    @JsonIgnore
    public boolean isBezier() {
        return handles != null;
    }

    public Contour withHandles(List<Point> h) {
        return new Contour(points, feather, smooth, sourceX, sourceY, h);
    }

    public Contour withPoints(List<Point> pts, List<Point> h) {
        return new Contour(pts, feather, smooth, sourceX, sourceY, h);
    }

    /** Handle "in" (side of the previous point) of point i; the point itself without Bézier. */
    public Point handleIn(int i) {
        return handles == null ? points.get(i) : handles.get(2 * i);
    }

    /** Handle "out" (side of the next point) of point i. */
    public Point handleOut(int i) {
        return handles == null ? points.get(i) : handles.get(2 * i + 1);
    }

    /**
     * The same outline as a Bézier curve: a smooth spline gets exactly the
     * control points it is drawn with, a polygon handles on its points, so
     * the shape does not change.
     */
    public Contour toBezier() {
        if (handles != null) {
            return this;
        }
        int n = points.size();
        List<Point> h = new ArrayList<>(2 * n);
        for (int i = 0; i < n; i++) {
            Point p = points.get(i);
            if (!smooth || n < 3) {
                h.add(p);
                h.add(p);
                continue;
            }
            Point prev = points.get((i - 1 + n) % n), next = points.get((i + 1) % n);
            double tx = (next.x() - prev.x()) / 6, ty = (next.y() - prev.y()) / 6;
            h.add(new Point(p.x() - tx, p.y() - ty));
            h.add(new Point(p.x() + tx, p.y() + ty));
        }
        return new Contour(points, feather, false, sourceX, sourceY, h);
    }

    /** Points, handles and clone source mapped with f (move, resize). */
    public Contour transformed(UnaryOperator<Point> f) {
        List<Point> pts = new ArrayList<>(points.size());
        for (Point p : points) {
            pts.add(f.apply(p));
        }
        List<Point> h = null;
        if (handles != null) {
            h = new ArrayList<>(handles.size());
            for (Point p : handles) {
                h.add(f.apply(p));
            }
        }
        double sx = sourceX, sy = sourceY;
        if (hasSource()) {
            Point s = f.apply(new Point(sourceX, sourceY));
            sx = s.x();
            sy = s.y();
        }
        return new Contour(pts, feather, smooth, sx, sy, h);
    }

    public boolean hasSource() {
        return !Double.isNaN(sourceX) && !Double.isNaN(sourceY);
    }

    public Contour withFeather(float f) {
        return new Contour(points, f, smooth, sourceX, sourceY, handles);
    }

    public Contour withSource(double x, double y) {
        return new Contour(points, feather, smooth, x, y, handles);
    }

    /** Centre of the bounding box (target of a clone). */
    public Point center() {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (Point p : points) {
            minX = Math.min(minX, p.x());
            minY = Math.min(minY, p.y());
            maxX = Math.max(maxX, p.x());
            maxY = Math.max(maxY, p.y());
        }
        return new Point((minX + maxX) / 2, (minY + maxY) / 2);
    }

    /** A circle (for spots), approximated by 24 points on a smooth curve. */
    public static Contour circle(double cx, double cy, double radius, float feather) {
        Point[] pts = new Point[24];
        for (int i = 0; i < pts.length; i++) {
            double a = 2 * Math.PI * i / pts.length;
            pts[i] = new Point(cx + radius * Math.cos(a), cy + radius * Math.sin(a));
        }
        return new Contour(List.of(pts), feather, true, Double.NaN, Double.NaN);
    }

    /**
     * Outline as a Java2D shape, transformed with x' = x * scale - offsetX
     * (smooth = closed Catmull-Rom spline through the points).
     */
    public Path2D.Double shape(double scale, double offsetX, double offsetY) {
        Path2D.Double path = new Path2D.Double(Path2D.WIND_NON_ZERO);
        int n = points.size();
        double[] xs = new double[n];
        double[] ys = new double[n];
        for (int i = 0; i < n; i++) {
            xs[i] = points.get(i).x() * scale - offsetX;
            ys[i] = points.get(i).y() * scale - offsetY;
        }
        path.moveTo(xs[0], ys[0]);
        if (handles != null) {
            for (int i = 0; i < n; i++) {
                int i1 = (i + 1) % n;
                Point o = handles.get(2 * i + 1), in = handles.get(2 * i1);
                path.curveTo(o.x() * scale - offsetX, o.y() * scale - offsetY,
                        in.x() * scale - offsetX, in.y() * scale - offsetY, xs[i1], ys[i1]);
            }
            path.closePath();
            return path;
        }
        for (int i = 0; i < n; i++) {
            int i1 = (i + 1) % n;
            if (!smooth || n < 3) {
                path.lineTo(xs[i1], ys[i1]);
                continue;
            }
            int i0 = (i - 1 + n) % n;
            int i2 = (i + 2) % n;
            path.curveTo(
                    xs[i] + (xs[i1] - xs[i0]) / 6, ys[i] + (ys[i1] - ys[i0]) / 6,
                    xs[i1] - (xs[i2] - xs[i]) / 6, ys[i1] - (ys[i2] - ys[i]) / 6,
                    xs[i1], ys[i1]);
        }
        path.closePath();
        return path;
    }
}
