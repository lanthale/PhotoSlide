package org.photoslide.slideshow;

import java.util.Locale;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import org.photoslide.I18n;

/**
 * Frames for the photo of the title slide, drawn with JavaFX shapes (sharp at
 * every size). All widths are fractions of the short side of the slide. The
 * first ones are lines on the photo, the others are put around it.
 */
public enum TitleFrame {
    NONE(0, 0),
    FINE_LINE(0, 0),
    GOLD_LINES(0, 0),
    CORNERS(0, 0),
    GALLERY(0.085, 0.045),
    BLACK_MAT(0.09, 0.045),
    WALNUT(0.105, 0.04),
    GOLD(0.06, 0.05),
    ALUMINIUM(0.028, 0.06);

    private final double width;
    private final double margin;

    TitleFrame(double width, double margin) {
        this.width = width;
        this.margin = margin;
    }

    /** The width of the frame around the photo. @param unit the short side of the slide */
    double width(double unit) {
        return width * unit;
    }

    /** The space that stays free outside the frame. */
    double margin(double unit) {
        return margin * unit;
    }

    /**
     * @param w width of the photo with the frame
     * @param h height of the photo with the frame
     * @param unit the short side of the slide
     * @return null for NONE
     */
    Node build(double w, double h, double unit) {
        if (this == NONE) {
            return null;
        }
        double in = width(unit);
        Group g = new Group();
        switch (this) {
            case FINE_LINE ->
                g.getChildren().add(line(w, h, unit * 0.04, unit * 0.003, Color.rgb(255, 255, 255, 0.92)));
            case GOLD_LINES ->
                g.getChildren().addAll(line(w, h, unit * 0.034, unit * 0.005, gold()),
                        line(w, h, unit * 0.048, unit * 0.0016, gold()));
            case CORNERS -> {
                double d = unit * 0.045;
                double l = Math.min(unit * 0.13, Math.min(w, h) / 3);
                double[][] corners = {{d, d, 1, 1}, {w - d, d, -1, 1}, {w - d, h - d, -1, -1}, {d, h - d, 1, -1}};
                for (double[] c : corners) {
                    Polyline p = new Polyline(c[0], c[1] + c[3] * l, c[0], c[1], c[0] + c[2] * l, c[1]);
                    p.setStroke(Color.rgb(255, 255, 255, 0.95));
                    p.setStrokeWidth(unit * 0.005);
                    p.setStrokeLineCap(StrokeLineCap.SQUARE);
                    p.setFill(null);
                    g.getChildren().add(p);
                }
            }
            case GALLERY -> {
                double wood = unit * 0.016;
                moulding(g, w, h, 0, wood, Color.web("#2b2b2b"));
                mat(g, w, h, wood, in, unit, Color.web("#f8f7f3"));
            }
            case BLACK_MAT -> {
                moulding(g, w, h, 0, unit * 0.008, Color.web("#4a4a4a"));
                mat(g, w, h, unit * 0.008, in, unit, Color.web("#1b1b1c"));
                g.getChildren().add(line(w, h, in - unit * 0.006, unit * 0.0035, gold()));
            }
            case WALNUT -> {
                double wood = unit * 0.04;
                moulding(g, w, h, 0, wood * 0.7, Color.web("#5d3a22"));
                moulding(g, w, h, wood * 0.7, wood, Color.web("#7d5233"));
                mat(g, w, h, wood, in, unit, Color.web("#f3eee2"));
            }
            case GOLD -> {
                moulding(g, w, h, 0, in * 0.18, Color.web("#8a6a24"));
                moulding(g, w, h, in * 0.18, in * 0.62, Color.web("#c79f45"));
                moulding(g, w, h, in * 0.62, in * 0.8, Color.web("#7b5c1d"));
                moulding(g, w, h, in * 0.8, in, Color.web("#dcb75e"));
                shade(g, w, h, in, unit);
            }
            case ALUMINIUM -> {
                moulding(g, w, h, 0, in * 0.8, Color.web("#b9bcc0"));
                moulding(g, w, h, in * 0.8, in, Color.web("#7d8085"));
                shade(g, w, h, in, unit);
            }
            default -> {
            }
        }
        g.setMouseTransparent(true);
        return g;
    }

    private static Paint gold() {
        return new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#f3dc9b")), new Stop(0.25, Color.web("#c79a3c")), new Stop(0.5, Color.web("#f6e3a8")),
                new Stop(0.75, Color.web("#b48731")), new Stop(1, Color.web("#ecd08a")));
    }

    /** A line at the distance d from the edge (its middle). */
    private static Rectangle line(double w, double h, double d, double thick, Paint paint) {
        Rectangle r = new Rectangle(d, d, Math.max(0, w - 2 * d), Math.max(0, h - 2 * d));
        r.setFill(null);
        r.setStroke(paint);
        r.setStrokeWidth(thick);
        return r;
    }

    /** Four mitred strips between the distances a and b from the edge, lit from above left. */
    private static void moulding(Group g, double w, double h, double a, double b, Color c) {
        strip(g, c.deriveColor(0, 1, 1.22, 1), a, a, w - a, a, w - b, b, b, b);
        strip(g, c.deriveColor(0, 1, 1.06, 1), a, a, b, b, b, h - b, a, h - a);
        strip(g, c.deriveColor(0, 1, 0.84, 1), w - a, a, w - a, h - a, w - b, h - b, w - b, b);
        strip(g, c.deriveColor(0, 1, 0.7, 1), a, h - a, b, h - b, w - b, h - b, w - a, h - a);
    }

    private static void strip(Group g, Color c, double... points) {
        Polygon p = new Polygon(points);
        p.setFill(c);
        // closes the seams of the smoothed edges
        p.setStroke(c);
        p.setStrokeWidth(0.5);
        g.getChildren().add(p);
    }

    /** A passepartout between the distances a and b, with its bevelled cut. */
    private static void mat(Group g, double w, double h, double a, double b, double unit, Color c) {
        Shape ring = Shape.subtract(new Rectangle(a, a, w - 2 * a, h - 2 * a), new Rectangle(b, b, w - 2 * b, h - 2 * b));
        ring.setFill(c);
        g.getChildren().add(ring);
        // the shadow of the moulding on the mat
        g.getChildren().add(line(w, h, a + unit * 0.002, unit * 0.004, Color.rgb(0, 0, 0, 0.18)));
        moulding(g, w, h, b - unit * 0.004, b, c.deriveColor(0, 1, 0.88, 1));
        shade(g, w, h, b, unit);
    }

    /** The shadow of the frame on the photo. */
    private static void shade(Group g, double w, double h, double at, double unit) {
        for (int i = 0; i < 3; i++) {
            double t = unit * 0.002;
            g.getChildren().add(line(w, h, at + t * (i + 0.5), t, Color.rgb(0, 0, 0, 0.36 - 0.12 * i)));
        }
    }

    @Override
    public String toString() {
        return I18n.t("slideshowView.titleFrame." + name().toLowerCase(Locale.ROOT));
    }
}
