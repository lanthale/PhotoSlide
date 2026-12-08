package org.photoslide.map;

import java.awt.image.BufferedImage;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;

/**
 * The event flag, the same on the 2D map, the globe and the route image: a
 * pole with an orange pennant. Its foot (the position) is at
 * ({@link #FOOT_X}, {@link #HEIGHT}).
 */
final class FlagShape {

    static final double WIDTH = 26;
    static final double HEIGHT = 34;
    static final double FOOT_X = 3.5;
    private static final Color POLE = Color.rgb(50, 50, 50);
    private static final Color ORANGE = Color.web("#e17c08");

    private FlagShape() {
    }

    /** A node of the flag, origin top left. */
    static Node node() {
        Line pole = new Line(FOOT_X, 1, FOOT_X, HEIGHT);
        pole.setStroke(POLE);
        pole.setStrokeWidth(2.5);
        Polygon pennant = new Polygon(FOOT_X, 1, WIDTH, 8, FOOT_X, 16);
        pennant.setFill(ORANGE);
        pennant.setStroke(Color.WHITE);
        pennant.setStrokeWidth(1.2);
        return new Group(pole, pennant);
    }

    /** Draws the flag with its foot at (footX, footY). */
    static void drawAtFoot(GraphicsContext g, double footX, double footY, double scale) {
        double x = footX - FOOT_X * scale;
        double y = footY - HEIGHT * scale;
        g.setStroke(POLE);
        g.setLineWidth(2.5 * scale);
        g.strokeLine(x + FOOT_X * scale, y + scale, x + FOOT_X * scale, y + HEIGHT * scale);
        double[] xs = {x + FOOT_X * scale, x + WIDTH * scale, x + FOOT_X * scale};
        double[] ys = {y + scale, y + 8 * scale, y + 16 * scale};
        g.setFill(ORANGE);
        g.fillPolygon(xs, ys, 3);
        g.setStroke(Color.WHITE);
        g.setLineWidth(1.2 * scale);
        g.strokePolygon(xs, ys, 3);
    }

    /**
     * The flag as image for the globe (WorldWind takes AWT images), drawn with
     * JavaFX; scale 2 for a Retina screen. Call on the JavaFX thread.
     */
    static BufferedImage image(double scale) {
        Canvas canvas = new Canvas(Math.ceil((WIDTH + 2) * scale), Math.ceil(HEIGHT * scale));
        drawAtFoot(canvas.getGraphicsContext2D(), FOOT_X * scale, HEIGHT * scale, scale);
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return SwingFXUtils.fromFXImage(canvas.snapshot(params, null), null);
    }
}
