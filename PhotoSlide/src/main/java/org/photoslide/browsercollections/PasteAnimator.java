package org.photoslide.browsercollections;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PathTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.QuadCurveTo;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Shows where a pasted (copied or moved) event came from and where it went:
 * a chip with the name of the event flies in an arc from the place of the
 * source to the row of the new event, which then flashes. The animation runs
 * in a layer above the window (unmanaged children of the root of the scene).
 * Anchors are scene coordinates: the left end of the text of a row,
 * vertically centered. JavaFX thread.
 */
final class PasteAnimator {

    private static final Color ACCENT = Color.web("#e17c08");

    private PasteAnimator() {
    }

    /** The visible row of the item in the tree, or null. */
    static TreeCell<?> cellOf(TreeView<?> tree, TreeItem<?> item) {
        if (item == null) {
            return null;
        }
        for (Node n : tree.lookupAll(".tree-cell")) {
            if (n instanceof TreeCell<?> c && c.isVisible() && !c.isEmpty() && c.getTreeItem() == item) {
                return c;
            }
        }
        return null;
    }

    /** True if the row is completely inside the visible area of the tree. */
    static boolean fullyVisible(TreeView<?> tree, Node cell) {
        Bounds t = tree.localToScene(tree.getBoundsInLocal());
        Bounds c = cell.localToScene(cell.getBoundsInLocal());
        return c.getMinY() >= t.getMinY() - 0.5 && c.getMaxY() <= t.getMaxY() + 0.5;
    }

    /** Anchor of a row: the start of its text. */
    static Point2D anchorOf(TreeCell<?> cell) {
        Bounds row = cell.localToScene(cell.getBoundsInLocal());
        Node text = cell.lookup(".text");
        double x = text != null ? text.localToScene(text.getBoundsInLocal()).getMinX() : row.getMinX() + 20;
        return new Point2D(x, row.getCenterY());
    }

    /** Anchor of any other node, e.g. the header of a collection. */
    static Point2D anchorOf(Node node, double indent) {
        Bounds b = node.localToScene(node.getBoundsInLocal());
        return new Point2D(b.getMinX() + indent, b.getCenterY());
    }

    /**
     * Flies the chip from the anchor to the row, then flashes the row. Without
     * a start (source not visible any more) only the row flashes.
     */
    static void play(Parent root, String name, boolean moved, Point2D from, TreeCell<?> target) {
        if (!(root instanceof Pane layer) || target == null) {
            return;
        }
        Point2D to = anchorOf(target);
        Rectangle flash = flashOver(layer, target);
        if (from == null || from.distance(to) < 4) {
            flash(flash, layer).play();
            return;
        }
        Label chip = chip(name, moved);
        layer.getChildren().add(chip);
        chip.applyCss();
        chip.autosize();
        double w = chip.getWidth();
        Point2D a = layer.sceneToLocal(from.getX() + w / 2, from.getY());
        Point2D b = layer.sceneToLocal(to.getX() + w / 2, to.getY());
        chip.relocate(0, 0);
        chip.setTranslateX(a.getX() - w / 2);
        chip.setTranslateY(a.getY() - chip.getHeight() / 2);

        // an arc bulging to the right of the line between start and end
        double dist = a.distance(b);
        double bulge = Math.min(140, 30 + dist * 0.25);
        Point2D mid = a.midpoint(b);
        Point2D dir = b.subtract(a).normalize();
        Point2D normal = new Point2D(-dir.getY(), dir.getX());
        if (normal.getX() < 0) {
            normal = normal.multiply(-1);
        }
        Point2D ctrl = mid.add(normal.multiply(bulge));
        javafx.scene.shape.Path arc = new javafx.scene.shape.Path(
                new MoveTo(a.getX(), a.getY()),
                new QuadCurveTo(ctrl.getX(), ctrl.getY(), b.getX(), b.getY()));

        Duration flight = Duration.millis(Math.max(380, Math.min(850, dist * 1.1)));
        chip.setOpacity(0);
        chip.setScaleX(0.7);
        chip.setScaleY(0.7);
        FadeTransition appear = new FadeTransition(Duration.millis(140), chip);
        appear.setToValue(1);
        ScaleTransition grow = new ScaleTransition(Duration.millis(140), chip);
        grow.setToX(1.08);
        grow.setToY(1.08);
        PathTransition fly = new PathTransition(flight, arc, chip);
        fly.setInterpolator(Interpolator.EASE_BOTH);
        ScaleTransition shrink = new ScaleTransition(flight, chip);
        shrink.setToX(0.9);
        shrink.setToY(0.9);
        FadeTransition vanish = new FadeTransition(Duration.millis(220), chip);
        vanish.setToValue(0);

        SequentialTransition all = new SequentialTransition(
                new ParallelTransition(appear, grow),
                new ParallelTransition(fly, shrink),
                new ParallelTransition(vanish, flash(flash, layer)));
        all.setOnFinished(e -> layer.getChildren().remove(chip));
        all.play();
    }

    private static Label chip(String name, boolean moved) {
        FontIcon icon = new FontIcon(moved ? "ti-folder" : "ti-files");
        icon.setIconColor(Color.WHITE);
        icon.setIconSize(13);
        Label chip = new Label(name, icon);
        chip.setGraphicTextGap(6);
        chip.setPadding(new Insets(3, 9, 3, 7));
        chip.setStyle("-fx-background-color: rgba(225,124,8,0.92); -fx-background-radius: 10;"
                + " -fx-text-fill: white; -fx-font-weight: bold;"
                + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.45), 8, 0.2, 0, 2);");
        chip.setManaged(false);
        chip.setMouseTransparent(true);
        return chip;
    }

    /** A transparent bar over the row, shown by {@link #flash}. */
    private static Rectangle flashOver(Pane layer, Node row) {
        Bounds b = row.localToScene(row.getBoundsInLocal());
        Point2D p = layer.sceneToLocal(b.getMinX(), b.getMinY());
        Rectangle r = new Rectangle(b.getWidth(), b.getHeight());
        r.setArcWidth(6);
        r.setArcHeight(6);
        r.setFill(ACCENT.deriveColor(0, 1, 1, 0.45));
        r.setStroke(ACCENT);
        r.setStrokeWidth(1);
        r.setManaged(false);
        r.setMouseTransparent(true);
        r.setOpacity(0);
        r.relocate(p.getX(), p.getY());
        return r;
    }

    private static FadeTransition flash(Rectangle r, Pane layer) {
        layer.getChildren().add(r);
        FadeTransition f = new FadeTransition(Duration.millis(260), r);
        f.setFromValue(0);
        f.setToValue(1);
        f.setAutoReverse(true);
        f.setCycleCount(4);
        f.setOnFinished(e -> layer.getChildren().remove(r));
        return f;
    }
}
