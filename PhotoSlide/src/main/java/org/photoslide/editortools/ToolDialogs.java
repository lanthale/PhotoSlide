package org.photoslide.editortools;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.photoslide.I18n;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.ImageFilter;

/**
 * The dialogs of copying tools and saving styles: LightZone's "Lift Tools"
 * choice (which tools) and the name of a style.
 */
public final class ToolDialogs {

    private ToolDialogs() {
    }

    /** The tools of the file in their order (bottom first). */
    public static List<AbstractImageFilter> toolsOf(MediaFile file) {
        List<AbstractImageFilter> tools = new ArrayList<>();
        if (file == null) {
            return tools;
        }
        List<ImageFilter> sorted = new ArrayList<>(file.getFilterList());
        sorted.sort(Comparator.comparingInt(ImageFilter::getPosition));
        for (ImageFilter f : sorted) {
            if (f instanceof AbstractImageFilter a) {
                tools.add(a);
            }
        }
        return tools;
    }

    /**
     * Lets the user choose tools (all chosen at first).
     *
     * @return the chosen tools, empty if cancelled or none chosen
     */
    public static List<AbstractImageFilter> chooseTools(Node owner, String title, List<AbstractImageFilter> tools) {
        Dialog<ButtonType> dialog = new Dialog<>();
        style(dialog, owner);
        dialog.setTitle(title);
        dialog.setHeaderText(I18n.t("toolChooser.header"));
        VBox box = new VBox(6);
        List<CheckBox> checks = new ArrayList<>();
        for (AbstractImageFilter t : tools) {
            StringBuilder text = new StringBuilder(t.title());
            if (!t.getRegion().isEmpty()) {
                text.append("  (").append(I18n.t("toolChooser.area")).append(')');
            }
            if (t.getColorSelection().isActive()) {
                text.append("  (").append(I18n.t("tools.color")).append(')');
            }
            if (!t.isActive()) {
                text.append("  – ").append(I18n.t("toolChooser.off"));
            }
            CheckBox c = new CheckBox(text.toString());
            c.setSelected(true);
            checks.add(c);
            box.getChildren().add(c);
        }
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        List<AbstractImageFilter> chosen = new ArrayList<>();
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            for (int i = 0; i < tools.size(); i++) {
                if (checks.get(i).isSelected()) {
                    chosen.add(tools.get(i));
                }
            }
        }
        return chosen;
    }

    /** Asks for a style name; empty if cancelled or blank. */
    public static Optional<String> askName(Node owner, String title, String initial) {
        TextInputDialog dialog = new TextInputDialog(initial);
        style(dialog, owner);
        dialog.setTitle(title);
        dialog.setHeaderText(I18n.t("styles.name"));
        return dialog.showAndWait().map(String::trim).filter(s -> !s.isEmpty());
    }

    /** Yes/no question; true = yes. */
    public static boolean confirm(Node owner, String text) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.YES, ButtonType.NO);
        style(alert, owner);
        alert.setHeaderText(null);
        return alert.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    /** Shows an information. */
    public static void inform(Node owner, String text) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, text, ButtonType.OK);
        style(alert, owner);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    /** The app's dialog look (Dialogs.css, icon) and owner window. */
    public static void style(Dialog<?> dialog, Node owner) {
        dialog.getDialogPane().getStylesheets().add(
                ToolDialogs.class.getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        Stage stage = (Stage) dialog.getDialogPane().getScene().getWindow();
        stage.getIcons().add(new Image(ToolDialogs.class.getResourceAsStream("/org/photoslide/img/Installericon.png")));
        if (owner != null && owner.getScene() != null) {
            dialog.initOwner(owner.getScene().getWindow());
        }
        // long lists stay usable
        dialog.getDialogPane().setMaxHeight(720);
    }
}
