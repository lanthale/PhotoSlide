package org.photoslide.composition;

import java.util.Random;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.effect.BlendMode;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.ImagePattern;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import org.photoslide.I18n;

/**
 * Effects over the whole collage (above the photos, below frame and titles),
 * drawn with JavaFX shapes and gradients.
 */
public enum CollageOverlay {
    NONE,
    VIGNETTE,
    PAPER,
    PHOTO_CORNERS,
    FILMSTRIP,
    LIGHT_LEAK;

    private static WritableImage noise;

    /** The overlay for a paper of w x h whose inner area (inside the frame) is given by in. */
    public Node build(double w, double h, Insets in) {
        if (this == NONE) {
            return null;
        }
        double x0 = in.getLeft();
        double y0 = in.getTop();
        double iw = w - in.getLeft() - in.getRight();
        double ih = h - in.getTop() - in.getBottom();
        double s = Math.min(iw, ih);
        Group g = new Group();
        g.setMouseTransparent(true);
        switch (this) {
            case VIGNETTE -> {
                Rectangle r = new Rectangle(x0, y0, iw, ih);
                r.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.75, true, CycleMethod.NO_CYCLE,
                        new Stop(0.55, Color.TRANSPARENT), new Stop(1, Color.rgb(0, 0, 0, 0.6))));
                g.getChildren().add(r);
            }
            case PAPER -> {
                Rectangle r = new Rectangle(x0, y0, iw, ih);
                double tile = s * 0.25;
                r.setFill(new ImagePattern(noise(), x0, y0, tile, tile, false));
                r.setOpacity(0.22);
                r.setBlendMode(BlendMode.OVERLAY);
                // warm, slightly yellowed paper
                Rectangle tint = new Rectangle(x0, y0, iw, ih);
                tint.setFill(Color.rgb(240, 225, 190, 0.12));
                g.getChildren().addAll(r, tint);
            }
            case PHOTO_CORNERS -> {
                double c = s * 0.07;
                g.getChildren().addAll(
                        corner(x0, y0, c, c, c),
                        corner(x0 + iw, y0, -c, c, c),
                        corner(x0, y0 + ih, c, -c, c),
                        corner(x0 + iw, y0 + ih, -c, -c, c));
            }
            case FILMSTRIP -> {
                double band = s * 0.07;
                g.getChildren().add(strip(x0, y0, iw, band));
                g.getChildren().add(strip(x0, y0 + ih - band, iw, band));
            }
            case LIGHT_LEAK -> {
                Rectangle a = new Rectangle(x0, y0, iw, ih);
                a.setFill(new RadialGradient(0, 0, 0.0, 0.1, 0.6, true, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.rgb(255, 120, 40, 0.75)), new Stop(1, Color.TRANSPARENT)));
                a.setBlendMode(BlendMode.SCREEN);
                Rectangle b = new Rectangle(x0, y0, iw, ih);
                b.setFill(new RadialGradient(0, 0, 1.0, 0.95, 0.45, true, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.rgb(255, 60, 90, 0.45)), new Stop(1, Color.TRANSPARENT)));
                b.setBlendMode(BlendMode.SCREEN);
                g.getChildren().addAll(a, b);
            }
            default -> {
            }
        }
        return g;
    }

    /** A black photo corner at (x, y), its legs along dx and dy. */
    private static Polygon corner(double x, double y, double dx, double dy, double c) {
        Polygon p = new Polygon(x, y, x + dx, y, x, y + dy);
        p.setFill(Color.web("#1b1b1b"));
        p.setStroke(Color.web("#000000", 0.4));
        p.setStrokeWidth(Math.abs(c) * 0.03);
        return p;
    }

    /** A black film band with sprocket holes. */
    private static Group strip(double x, double y, double w, double band) {
        Group g = new Group();
        Rectangle r = new Rectangle(x, y, w, band);
        r.setFill(Color.web("#121212"));
        g.getChildren().add(r);
        double holeW = band * 0.45;
        double holeH = band * 0.38;
        double step = band * 0.9;
        int n = Math.max(1, (int) ((w - step * 0.5) / step));
        double start = x + (w - n * step) / 2 + (step - holeW) / 2;
        for (int i = 0; i < n; i++) {
            Rectangle hole = new Rectangle(start + i * step, y + (band - holeH) / 2, holeW, holeH);
            hole.setArcWidth(holeW * 0.35);
            hole.setArcHeight(holeW * 0.35);
            hole.setFill(Color.web("#e9e4d6"));
            g.getChildren().add(hole);
        }
        return g;
    }

    /** A grey noise tile (the same each time). */
    private static synchronized WritableImage noise() {
        if (noise == null) {
            int n = 256;
            WritableImage img = new WritableImage(n, n);
            PixelWriter pw = img.getPixelWriter();
            Random rnd = new Random(42);
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    int v = 128 + (int) (rnd.nextGaussian() * 40);
                    v = Math.max(0, Math.min(255, v));
                    pw.setArgb(x, y, 0xff000000 | v << 16 | v << 8 | v);
                }
            }
            noise = img;
        }
        return noise;
    }

    @Override
    public String toString() {
        return I18n.t("compositionView.overlay." + name().toLowerCase());
    }
}
