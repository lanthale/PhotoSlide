package org.photoslide.composition;

import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import org.photoslide.I18n;

/**
 * Frames around the whole collage, drawn with JavaFX shapes (sharp at every
 * size). Their widths are fractions of the short side of the paper, so they
 * look the same at 9 x 13 and at 60 x 90.
 */
public enum CollageFrame {
    NONE(0, 0),
    THIN_WHITE(0.03, 0.03),
    PASSEPARTOUT(0.10, 0.10),
    BLACK(0.035, 0.035),
    DOUBLE_LINE(0.05, 0.05),
    WOOD(0.06, 0.06),
    POLAROID(0.05, 0.18),
    // occasions: a coloured band with motifs, see ThemeFrames
    EASTER(0.09, 0.09),
    CHRISTMAS(0.09, 0.09),
    BIRTHDAY(0.09, 0.09),
    NAME_DAY(0.09, 0.09),
    WEDDING(0.09, 0.09),
    JUBILEE(0.09, 0.09),
    BIRTH_BOY(0.09, 0.09),
    BIRTH_GIRL(0.09, 0.09),
    BAPTISM(0.09, 0.09),
    COMMUNION(0.09, 0.09),
    CONFIRMATION(0.09, 0.09),
    SCHOOL_START(0.09, 0.09),
    VALENTINE(0.09, 0.09),
    MOTHERS_DAY(0.09, 0.09),
    SUMMER(0.09, 0.09),
    AUTUMN(0.09, 0.09),
    WINTER(0.09, 0.09),
    NEW_YEAR(0.09, 0.09),
    HALLOWEEN(0.09, 0.09);

    private final double side;
    private final double bottom;

    CollageFrame(double side, double bottom) {
        this.side = side;
        this.bottom = bottom;
    }

    /** A frame for an occasion (with motifs). */
    public boolean isTheme() {
        return ordinal() >= EASTER.ordinal();
    }

    /** The width of the frame at each edge, in the unit of w and h. */
    public Insets insets(double w, double h) {
        double s = Math.min(w, h);
        return new Insets(side * s, side * s, bottom * s, side * s);
    }

    /** The frame for a paper of w x h (null for NONE). */
    public Node build(double w, double h) {
        if (this == NONE) {
            return null;
        }
        Insets in = insets(w, h);
        if (isTheme()) {
            return ThemeFrames.build(this, w, h, in);
        }
        double s = Math.min(w, h);
        Group g = new Group();
        g.setMouseTransparent(true);
        switch (this) {
            case THIN_WHITE ->
                g.getChildren().add(ring(w, h, in, Color.WHITE));
            case PASSEPARTOUT -> {
                g.getChildren().add(ring(w, h, in, Color.web("#f6f2e9")));
                // the bevelled cut of the mat
                double b = s * 0.006;
                Rectangle cut = new Rectangle(in.getLeft() - b, in.getTop() - b,
                        w - in.getLeft() - in.getRight() + 2 * b, h - in.getTop() - in.getBottom() + 2 * b);
                cut.setFill(null);
                cut.setStroke(Color.web("#e2dccd"));
                cut.setStrokeWidth(b * 2);
                g.getChildren().add(cut);
            }
            case BLACK ->
                g.getChildren().add(ring(w, h, in, Color.web("#151515")));
            case DOUBLE_LINE -> {
                g.getChildren().add(ring(w, h, in, Color.WHITE));
                double lw = s * 0.004;
                g.getChildren().add(line(in.getLeft() * 0.35, w, h, lw));
                g.getChildren().add(line(in.getLeft() * 0.65, w, h, lw));
            }
            case WOOD -> {
                Paint grain = new LinearGradient(0, 0, s * 0.035, s * 0.012, false, CycleMethod.REFLECT,
                        new Stop(0, Color.web("#6b4226")), new Stop(0.35, Color.web("#8a5a36")),
                        new Stop(0.55, Color.web("#7a4d2d")), new Stop(1, Color.web("#5a361e")));
                g.getChildren().add(ring(w, h, in, grain));
                // light edge outside, shadow inside
                Rectangle outer = new Rectangle(0, 0, w, h);
                outer.setFill(null);
                outer.setStroke(Color.web("#a87850"));
                outer.setStrokeWidth(s * 0.004);
                Rectangle inner = new Rectangle(in.getLeft(), in.getTop(), w - in.getLeft() - in.getRight(), h - in.getTop() - in.getBottom());
                inner.setFill(null);
                inner.setStroke(Color.web("#3b2414"));
                inner.setStrokeWidth(s * 0.005);
                g.getChildren().addAll(outer, inner);
            }
            case POLAROID ->
                g.getChildren().add(ring(w, h, in, Color.web("#fbfbf8")));
            default -> {
            }
        }
        return g;
    }

    /** The paper minus the inner area. */
    private static Shape ring(double w, double h, Insets in, Paint fill) {
        Shape ring = Shape.subtract(new Rectangle(0, 0, w, h),
                new Rectangle(in.getLeft(), in.getTop(), w - in.getLeft() - in.getRight(), h - in.getTop() - in.getBottom()));
        ring.setFill(fill);
        ring.setStroke(null);
        return ring;
    }

    private static Rectangle line(double d, double w, double h, double lw) {
        Rectangle r = new Rectangle(d, d, w - 2 * d, h - 2 * d);
        r.setFill(null);
        r.setStroke(Color.web("#3a3a3a"));
        r.setStrokeWidth(lw);
        return r;
    }

    @Override
    public String toString() {
        return I18n.t("compositionView.frame." + name().toLowerCase());
    }
}
