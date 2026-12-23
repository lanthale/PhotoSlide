package org.photoslide.composition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import org.photoslide.I18n;
import org.photoslide.help.HelpButton;
import org.photoslide.help.HelpTopics;

/**
 * The dialog of "Arrange": first which photos (all or only the marked
 * ones), then the layout, an automatic pattern or a ready-made template.
 * Templates for the number of photos come first.
 */
final class LayoutChooser {

    /** what was chosen: exactly one of pattern and template is set */
    record Choice(boolean all, CollagePattern pattern, CollageTemplate template) {
    }

    private static final double TILE_W = 120;

    private LayoutChooser() {
    }

    static Optional<Choice> show(Dialog<ButtonType> d, CollageModel m, int total, int marked) {
        d.setTitle(I18n.t("compositionView.arrange"));
        d.setHeaderText(null);

        ToggleGroup which = new ToggleGroup();
        RadioButton all = new RadioButton(I18n.t("compositionView.useAllCount", total));
        RadioButton onlyMarked = new RadioButton(I18n.t("compositionView.useMarkedCount", marked));
        all.setToggleGroup(which);
        onlyMarked.setToggleGroup(which);
        onlyMarked.setDisable(marked == 0);
        all.setSelected(true);
        Label question = new Label(I18n.t("compositionView.useAllQuestionShort"));
        HBox photos = new HBox(16, all, onlyMarked);

        ToggleGroup layouts = new ToggleGroup();
        FlowPane tiles = new FlowPane(10, 10);
        tiles.setPadding(new Insets(6));
        tiles.setPrefWrapLength(4 * (TILE_W + 30));
        ScrollPane scroll = new ScrollPane(tiles);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(420);
        scroll.setPrefViewportWidth(4 * (TILE_W + 30) + 20);

        boolean portrait = m.heightCm() > m.widthCm();
        Runnable fill = () -> {
            Object before = layouts.getSelectedToggle() == null ? currentChoice(m) : layouts.getSelectedToggle().getUserData();
            int n = all.isSelected() ? total : marked;
            tiles.getChildren().clear();
            List<CollageTemplate> sorted = new ArrayList<>(CollageTemplate.ALL);
            sorted.sort(Comparator.comparingLong((CollageTemplate t) -> Math.abs(t.photos() - n))
                    .thenComparingLong(CollageTemplate::photos));
            for (CollageTemplate t : sorted) {
                tiles.getChildren().add(tile(layouts, t, templatePreview(t, portrait), t.displayName(), t.photos() == n));
            }
            for (CollagePattern p : CollagePattern.values()) {
                tiles.getChildren().add(tile(layouts, p, patternPreview(p, portrait),
                        p + " " + I18n.t("compositionView.automatic"), true));
            }
            ToggleButton select = null;
            for (Node node : tiles.getChildren()) {
                ToggleButton b = (ToggleButton) node;
                if (b.getUserData().equals(before)) {
                    select = b;
                }
            }
            if (select == null) {
                select = (ToggleButton) tiles.getChildren().get(0);
            }
            select.setSelected(true);
        };
        which.selectedToggleProperty().addListener((o, a, b) -> {
            if (b == null) {
                a.setSelected(true);
            } else {
                fill.run();
            }
        });
        // nothing chosen is not possible
        layouts.selectedToggleProperty().addListener((o, a, b) -> {
            if (b == null && a != null) {
                a.setSelected(true);
            }
        });
        fill.run();

        Label layoutLabel = new Label(I18n.t("compositionView.chooseLayout"));
        VBox box = new VBox(10, question, photos, layoutLabel, scroll);
        box.setPadding(new Insets(4));
        d.getDialogPane().setContent(box);
        d.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        HelpButton.addTo(d.getDialogPane(), HelpTopics.COLLAGE_LAYOUT);
        d.getDialogPane().setMaxHeight(Double.MAX_VALUE);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK || layouts.getSelectedToggle() == null) {
            return Optional.empty();
        }
        Object data = layouts.getSelectedToggle().getUserData();
        return Optional.of(new Choice(all.isSelected(),
                data instanceof CollagePattern p ? p : null,
                data instanceof CollageTemplate t ? t : null));
    }

    /** The layout of the collage, to be preselected. */
    private static Object currentChoice(CollageModel m) {
        CollageTemplate t = m.template == null ? null : CollageTemplate.byId(m.template);
        return t != null ? t : (m.arranged ? m.pattern : null);
    }

    private static ToggleButton tile(ToggleGroup group, Object data, Node preview, String text, boolean fits) {
        ToggleButton b = new ToggleButton(text, preview);
        b.setUserData(data);
        b.setToggleGroup(group);
        b.setContentDisplay(ContentDisplay.TOP);
        b.setPrefWidth(TILE_W + 24);
        b.setWrapText(true);
        b.setAlignment(Pos.TOP_CENTER);
        b.getStyleClass().add("collage-layout-tile");
        b.setOpacity(fits ? 1 : 0.6);
        return b;
    }

    /** The fields of a template, small: photos grey, text fields with a "T". */
    private static Node templatePreview(CollageTemplate t, boolean portrait) {
        double uw = portrait ? CollageTemplate.UNITS_H : CollageTemplate.UNITS_W;
        double uh = portrait ? CollageTemplate.UNITS_W : CollageTemplate.UNITS_H;
        double w = portrait ? TILE_W * 0.55 : TILE_W;
        double h = w * uh / uw;
        double k = w / uw;
        Group g = paper(w, h);
        for (CollageTemplate.Slot s : t.slots()) {
            double x = (portrait ? s.y() : s.x()) * k, y = (portrait ? s.x() : s.y()) * k;
            double sw = (portrait ? s.h() : s.w()) * k, sh = (portrait ? s.w() : s.h()) * k;
            Rectangle r = new Rectangle(x + 1.5, y + 1.5, Math.max(1, sw - 3), Math.max(1, sh - 3));
            if (s.text()) {
                r.setFill(Color.WHITE);
                r.setStroke(Color.web("#9db1e0"));
                r.setStrokeWidth(0.8);
                Text tt = new Text("T");
                tt.setFont(Font.font("Georgia", FontPosture.ITALIC, Math.min(12, Math.min(sw, sh) * 0.7)));
                tt.setFill(Color.web("#1f3a93"));
                tt.setX(x + sw / 2 - tt.getLayoutBounds().getWidth() / 2);
                tt.setY(y + sh / 2 + tt.getLayoutBounds().getHeight() / 3);
                g.getChildren().addAll(r, tt);
            } else {
                r.setFill(Color.web("#8aa0b4"));
                g.getChildren().add(r);
            }
        }
        return g;
    }

    /** A sketch of an automatic pattern. */
    private static Node patternPreview(CollagePattern p, boolean portrait) {
        double w = portrait ? TILE_W * 0.55 : TILE_W;
        double h = portrait ? w * 1.5 : w / 1.5;
        Group g = paper(w, h);
        Color c = Color.web("#b0a089");
        switch (p) {
            case GRID -> {
                int cols = portrait ? 2 : 3, rows = portrait ? 3 : 2;
                double cw = (w - 4) / cols, ch = (h - 4) / rows;
                for (int r = 0; r < rows; r++) {
                    for (int col = 0; col < cols; col++) {
                        g.getChildren().add(rect(2 + col * cw + 1.5, 2 + r * ch + 1.5, cw - 3, ch - 3, c));
                    }
                }
            }
            case MOSAIC -> {
                double[][] rowsW = {{0.4, 0.6}, {0.65, 0.35}, {0.3, 0.3, 0.4}};
                double rh = (h - 4) / 3;
                for (int r = 0; r < 3; r++) {
                    double x = 2;
                    for (double f : rowsW[r]) {
                        double cw = (w - 4) * f;
                        g.getChildren().add(rect(x + 1.5, 2 + r * rh + 1.5, cw - 3, rh - 3, c));
                        x += cw;
                    }
                }
            }
            case POLAROID -> {
                double cw = w / 2.6, ch = h / 2.4;
                double[][] pos = {{0.08, 0.06, -6}, {0.52, 0.1, 5}, {0.12, 0.52, 4}, {0.5, 0.55, -4}};
                for (double[] q : pos) {
                    Rectangle card = rect(q[0] * w, q[1] * h, cw, ch, Color.WHITE);
                    card.setStroke(Color.web("#c9c9c9"));
                    Rectangle img = rect(q[0] * w + cw * 0.08, q[1] * h + cw * 0.08, cw * 0.84, ch - cw * 0.3, c);
                    Group one = new Group(card, img);
                    one.getTransforms().add(new Rotate(q[2], q[0] * w + cw / 2, q[1] * h + ch / 2));
                    g.getChildren().add(one);
                }
            }
        }
        return g;
    }

    private static Group paper(double w, double h) {
        Rectangle bg = new Rectangle(0, 0, w, h);
        bg.setFill(Color.web("#f4f4f4"));
        bg.setStroke(Color.web("#707070"));
        bg.setStrokeWidth(0.5);
        Group g = new Group(bg);
        g.setClip(new Rectangle(0, 0, w, h));
        return g;
    }

    private static Rectangle rect(double x, double y, double w, double h, Color c) {
        Rectangle r = new Rectangle(x, y, Math.max(1, w), Math.max(1, h));
        r.setFill(c);
        return r;
    }
}
