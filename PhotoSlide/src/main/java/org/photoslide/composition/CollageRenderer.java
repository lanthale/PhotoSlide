package org.photoslide.composition;

import java.util.function.Function;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.TextBoundsType;
import javafx.scene.transform.Rotate;
import org.photoslide.composition.CollageModel.Item;
import org.photoslide.composition.CollageModel.Title;

/**
 * Builds a collage as JavaFX nodes. The same code draws the editor, the
 * printed page and the exported JPG, so they look alike.
 */
public final class CollageRenderer {

    /** paper colour */
    static final Color PAPER = Color.WHITE;
    private static final int TILE = 2048;

    private CollageRenderer() {
    }

    /** The whole collage at w x h; images gives the rendered photo of a path (may be null). */
    public static Group buildPaper(CollageModel m, double w, double h, Function<String, Image> images) {
        Group paper = new Group();
        Rectangle bg = new Rectangle(0, 0, w, h);
        bg.setFill(PAPER);
        paper.getChildren().add(bg);
        for (Item it : m.items) {
            if (it.path != null) {
                paper.getChildren().add(photo(it, images.apply(it.path), w, h));
            }
        }
        addDecoration(paper, m, w, h);
        for (Title t : m.titles) {
            paper.getChildren().add(title(t, w, h));
        }
        paper.setClip(new Rectangle(0, 0, w, h));
        return paper;
    }

    /** Overlay and frame (in this order) of the collage. */
    static void addDecoration(Group target, CollageModel m, double w, double h) {
        Node overlay = m.overlay.build(w, h, m.frame.insets(w, h));
        if (overlay != null) {
            target.getChildren().add(overlay);
        }
        Node frame = m.frame.build(w, h);
        if (frame != null) {
            target.getChildren().add(frame);
        }
    }

    /** The box of an item in pixels: x, y, w, h. */
    static double[] box(Item it, double w, double h) {
        return new double[]{it.x * w, it.y * h, it.w * w, it.h * h};
    }

    /** The part of the box filled by the photo: x, y, width, height (inside the border of a polaroid). */
    static double[] photoArea(Item it, double w, double h) {
        double[] b = box(it, w, h);
        if (it.polaroid) {
            double m = Math.min(b[2], b[3]);
            double side = m * 0.05;
            double bottom = m * 0.17;
            return new double[]{b[0] + side, b[1] + side, b[2] - 2 * side, b[3] - side - bottom};
        }
        return b;
    }

    /** How far the photo reaches beyond its area: width, height (0 = shown completely in this direction). */
    static double[] hidden(Item it, Image img, double w, double h) {
        double[] a = photoArea(it, w, h);
        if (img == null || img.getWidth() <= 0 || a[2] <= 0 || a[3] <= 0) {
            return new double[]{0, 0};
        }
        double scale = Math.max(a[2] / img.getWidth(), a[3] / img.getHeight());
        return new double[]{img.getWidth() * scale - a[2], img.getHeight() * scale - a[3]};
    }

    /** A photo in its box, cropped to fill it (null image: a grey placeholder). */
    public static Group photo(Item it, Image img, double w, double h) {
        double[] b = box(it, w, h);
        double s = Math.min(w, h);
        Group g = new Group();
        double[] area = photoArea(it, w, h);
        double ix = area[0], iy = area[1], iw = area[2], ih = area[3];
        if (it.polaroid) {
            Rectangle card = new Rectangle(b[0], b[1], b[2], b[3]);
            card.setFill(Color.web("#fbfbf8"));
            DropShadow shadow = new DropShadow(Math.min(127, s * 0.012), Color.rgb(0, 0, 0, 0.45));
            shadow.setOffsetX(s * 0.002);
            shadow.setOffsetY(s * 0.004);
            card.setEffect(shadow);
            g.getChildren().add(card);
        }
        if (iw > 0 && ih > 0) {
            if (img == null || img.getWidth() <= 0) {
                Rectangle ph = new Rectangle(ix, iy, iw, ih);
                ph.setFill(Color.web("#c8c8c8"));
                g.getChildren().add(ph);
            } else {
                ImageView v = new ImageView(img);
                v.setViewport(cover(img.getWidth(), img.getHeight(), iw / ih, it.cropX, it.cropY));
                v.setPreserveRatio(false);
                v.setSmooth(true);
                v.setX(ix);
                v.setY(iy);
                v.setFitWidth(iw);
                v.setFitHeight(ih);
                g.getChildren().add(v);
            }
        }
        if (it.rotation != 0) {
            g.getTransforms().add(new Rotate(it.rotation, b[0] + b[2] / 2, b[1] + b[3] / 2));
        }
        return g;
    }

    /** The centred part of an image of iw x ih with the given shape. */
    static Rectangle2D cover(double iw, double ih, double aspect, double cropX, double cropY) {
        if (iw / ih > aspect) {
            double vw = ih * aspect;
            return new Rectangle2D((iw - vw) * Math.clamp(cropX, 0, 1), 0, vw, ih);
        }
        double vh = iw / aspect;
        return new Rectangle2D(0, (ih - vh) * Math.clamp(cropY, 0, 1), iw, vh);
    }

    /**
     * A title, centred on its position. In a text field of a template it is
     * made smaller until it fits the field.
     */
    public static Text title(Title t, double w, double h) {
        String content = t.text == null ? "" : t.text;
        if (t.vertical) {
            // one letter below the other
            StringBuilder sb = new StringBuilder();
            content.codePoints().forEach(cp -> {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.appendCodePoint(cp);
            });
            content = sb.toString();
        }
        Text text = new Text(content);
        text.setTextAlignment(TextAlignment.CENTER);
        double size = Math.max(1, t.size * Math.min(w, h));
        text.setFont(font(t, size));
        text.setBoundsType(TextBoundsType.VISUAL);
        if (t.boxW > 0 && t.boxH > 0) {
            Bounds b = text.getLayoutBounds();
            double k = Math.min(1, Math.min(t.boxW * w * 0.88 / Math.max(1, b.getWidth()),
                    t.boxH * h * 0.88 / Math.max(1, b.getHeight())));
            if (k < 1) {
                size = Math.max(1, size * k);
                text.setFont(font(t, size));
            }
        }
        Color c;
        try {
            c = Color.web(t.color);
        } catch (IllegalArgumentException | NullPointerException ex) {
            c = Color.WHITE;
        }
        text.setFill(c);
        if (t.shadow) {
            DropShadow shadow = new DropShadow(Math.min(127, size * 0.18),
                    c.getBrightness() > 0.5 ? Color.rgb(0, 0, 0, 0.7) : Color.rgb(255, 255, 255, 0.7));
            shadow.setOffsetY(size * 0.03);
            text.setEffect(shadow);
        }
        Bounds lb = text.getLayoutBounds();
        text.setX(t.x * w - lb.getWidth() / 2 - lb.getMinX());
        text.setY(t.y * h - lb.getHeight() / 2 - lb.getMinY());
        return text;
    }

    private static Font font(Title t, double size) {
        return Font.font(t.fontFamily, t.bold ? FontWeight.BOLD : FontWeight.NORMAL, size);
    }

    /** An empty photo field of a template in the editor: a photo can be dropped onto it. */
    static Group emptyField(Item it, double w, double h) {
        double[] b = box(it, w, h);
        Rectangle r = new Rectangle(b[0], b[1], b[2], b[3]);
        r.setFill(Color.web("#e6e6e6"));
        r.setStroke(Color.web("#9a9a9a"));
        r.getStrokeDashArray().addAll(6.0, 4.0);
        Text hint = new Text(org.photoslide.I18n.t("compositionView.dropHere"));
        hint.setFill(Color.web("#7a7a7a"));
        hint.setFont(Font.font(Math.max(8, Math.min(13, b[2] / 10))));
        hint.setWrappingWidth(b[2] * 0.9);
        hint.setTextAlignment(TextAlignment.CENTER);
        Bounds hb = hint.getLayoutBounds();
        hint.setX(b[0] + (b[2] - hint.getWrappingWidth()) / 2);
        hint.setY(b[1] + b[3] / 2 - hb.getHeight() / 2 - hb.getMinY());
        Group g = new Group(r, hint);
        if (b[3] < hb.getHeight() * 1.5) {
            hint.setVisible(false);
        }
        return g;
    }

    /**
     * The pixels of a node of w x h (opaque, ARGB), taken in tiles: one
     * snapshot is limited by the size of a texture. JavaFX thread.
     *
     * @param target receives the pixels, w * h long
     * @param progress called after each tile with the done fraction (may be null)
     */
    public static void snapshot(Group paper, int w, int h, int[] target, java.util.function.DoubleConsumer progress) {
        // a scene: CSS and fonts of the nodes are set up as on screen
        Group root = new Group(paper);
        new Scene(root, 1, 1);
        root.applyCss();
        root.layout();
        int tilesX = (w + TILE - 1) / TILE;
        int tilesY = (h + TILE - 1) / TILE;
        int done = 0;
        for (int ty = 0; ty < tilesY; ty++) {
            for (int tx = 0; tx < tilesX; tx++) {
                int x = tx * TILE, y = ty * TILE;
                int tw = Math.min(TILE, w - x), th = Math.min(TILE, h - y);
                SnapshotParameters p = new SnapshotParameters();
                p.setFill(PAPER);
                p.setViewport(new Rectangle2D(x, y, tw, th));
                WritableImage tile = paper.snapshot(p, new WritableImage(tw, th));
                tile.getPixelReader().getPixels(0, 0, tw, th, PixelFormat.getIntArgbInstance(), target, y * w + x, w);
                done++;
                if (progress != null) {
                    progress.accept((double) done / (tilesX * tilesY));
                }
            }
        }
        root.getChildren().clear();
    }
}
