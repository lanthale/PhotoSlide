package org.photoslide.slideshow;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.collections.FXCollections;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.stage.Screen;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.editortools.ToolDialogs;

/** Asks for the monitor before the show starts and shows how long it will take. */
final class StartShowDialog {

    private record Monitor(Screen screen, String name) {

        @Override
        public String toString() {
            return name;
        }
    }

    private StartShowDialog() {
    }

    /** @param totalSeconds the length with the transitions, negative = not known yet */
    static Optional<Screen> show(Node owner, SlideshowModel show, int slides, double totalSeconds) {
        Screen own = SlideshowPlayer.screenOf(owner.getScene().getWindow());
        List<Monitor> monitors = new ArrayList<>();
        Monitor chosen = null;
        for (Screen s : Screen.getScreens()) {
            Rectangle2D b = s.getBounds();
            String name = I18n.t("slideshowView.monitor", monitors.size() + 1,
                    Math.round(b.getWidth() * s.getOutputScaleX()), Math.round(b.getHeight() * s.getOutputScaleY()));
            if (s.equals(Screen.getPrimary())) {
                name += " " + I18n.t("slideshowView.mainMonitor");
            }
            Monitor m = new Monitor(s, name);
            monitors.add(m);
            // the show goes to the other monitor: a projector or TV
            if (chosen == null || (chosen.screen().equals(own) && !s.equals(own))) {
                chosen = m;
            }
        }
        Dialog<ButtonType> d = new Dialog<>();
        ToolDialogs.style(d, owner);
        d.setTitle(I18n.t("slideshowView.start"));
        d.setHeaderText(null);
        d.setGraphic(new FontIcon("ti-control-play:30"));
        ComboBox<Monitor> combo = new ComboBox<>(FXCollections.observableArrayList(monitors));
        combo.setValue(chosen);
        GridPane g = new GridPane(16, 10);
        g.addRow(0, new Label(I18n.t("slideshowView.output")), combo);
        g.addRow(1, new Label(I18n.t("slideshowView.slides")), new Label(Integer.toString(slides)));
        g.addRow(2, new Label(I18n.t("slideshowView.duration")), new Label(I18n.t("slideshowView.secondsValue", show.seconds)));
        g.addRow(3, new Label(I18n.t("slideshowView.transition")), new Label(show.transition.toString()));
        Label total = new Label(totalSeconds < 0 ? I18n.t("slideshowView.calculating") : SlideshowTiming.format(totalSeconds));
        total.setStyle("-fx-font-weight: bold;");
        g.addRow(4, new Label(I18n.t("slideshowView.total")), total);
        Label keys = new Label(I18n.t("slideshowView.keys"));
        g.add(keys, 0, 5, 2, 1);
        d.getDialogPane().setContent(g);
        ButtonType start = new ButtonType(I18n.t("slideshowView.start"), ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(start, ButtonType.CANCEL);
        return d.showAndWait().filter(b -> b == start).map(b -> combo.getValue().screen());
    }
}
