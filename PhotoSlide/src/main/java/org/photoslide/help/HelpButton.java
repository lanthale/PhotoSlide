package org.photoslide.help;

import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;

/** Opens the help about a dialog or a tool from there. */
public final class HelpButton {

    private HelpButton() {
    }

    /** @param from a node of the window with the menu */
    public static MenuItem menuItem(Node from, String topic) {
        MenuItem item = new MenuItem(I18n.t("mainView.help"), new FontIcon("ti-help-alt"));
        item.setOnAction(e -> show(from, topic));
        return item;
    }

    /** Adds a help button to the buttons of a dialog; F1 opens the same topic. The dialog stays open. */
    public static void addTo(DialogPane pane, String topic) {
        ButtonType help = new ButtonType(I18n.t("mainView.help"), ButtonBar.ButtonData.HELP_2);
        pane.getButtonTypes().add(help);
        Node button = pane.lookupButton(help);
        button.setFocusTraversable(false);               // it is the first one, but not the one to start with
        button.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            show(pane, topic);
        });
        onF1(pane, topic);
    }

    /** F1 opens the topic while the focus is in this part of a window. */
    public static void onF1(Node node, String topic) {
        node.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.F1) {
                e.consume();
                show(node, topic);
            }
        });
    }

    private static void show(Node from, String topic) {
        HelpWindow.show(from.getScene().getWindow(), topic);
    }
}
