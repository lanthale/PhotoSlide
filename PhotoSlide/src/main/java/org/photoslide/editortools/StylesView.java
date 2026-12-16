package org.photoslide.editortools;


import org.photoslide.I18n;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.photoslide.imageops.UserStyles;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.Styles;

/**
 * The styles of LightZone in a tree grouped by category (like the directory
 * tree of the browser): a click on a style adds its tools on top of the
 * tools of the shown photo. Shown expanded.
 */
public final class StylesView {

    private static final Logger LOG = Logger.getLogger(StylesView.class.getName());

    /** A tree row: a category (style == null) or a style. */
    private record Entry(String label, Styles.Style style) {
    }

    private final TitledPane pane = new TitledPane();
    private final TreeView<Entry> tree = new TreeView<>();
    private MediaFile file;
    private final Button saveAs = new Button(I18n.t("styles.saveAs"));
    private final Button deleteStyleButton = new Button(I18n.t("styles.delete"));

    public StylesView() {
        rebuild(null);
        tree.setShowRoot(false);
        tree.setPrefHeight(260);
        tree.setCellFactory(t -> new TreeCell<>() {
            {
                setOnMouseClicked(m -> {
                    if (m.getButton() == MouseButton.PRIMARY && m.getClickCount() == 1
                            && !isEmpty() && getItem().style() != null) {
                        apply(getItem().style());
                    }
                });
            }

            private ContextMenu ownMenu(Styles.Style style) {
                MenuItem rename = new MenuItem(I18n.t("styles.rename"));
                rename.setOnAction(e -> renameStyle(style));
                MenuItem delete = new MenuItem(I18n.t("styles.delete"));
                delete.setOnAction(e -> deleteStyle(style));
                return new ContextMenu(rename, delete);
            }

            @Override
            protected void updateItem(Entry item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setTooltip(null);
                } else {
                    setText(item.label());
                    setTooltip(item.style() == null ? null : new Tooltip(describe(item.style())));
                    setContextMenu(item.style() != null && item.style().own() ? ownMenu(item.style()) : null);
                }
            }
        });
        tree.setOnKeyPressed(k -> {
            TreeItem<Entry> selected = tree.getSelectionModel().getSelectedItem();
            if (k.getCode() == KeyCode.ENTER && selected != null && selected.getValue().style() != null) {
                apply(selected.getValue().style());
            }
        });
        pane.setText(I18n.t("styles.title"));
        pane.setGraphic(new FontIcon("fa-magic"));
        // flat like the other tool buttons; no gap of its own between button and tree
        saveAs.setGraphic(new FontIcon("fa-save"));
        saveAs.setId("toolbutton");
        saveAs.setOnAction(e -> saveStyle());
        // deletes the own style selected in the tree
        deleteStyleButton.setGraphic(new FontIcon("fa-trash"));
        deleteStyleButton.setId("toolbutton");
        deleteStyleButton.setTooltip(new Tooltip(I18n.t("styles.deleteTip")));
        deleteStyleButton.setDisable(true);
        deleteStyleButton.setOnAction(e -> {
            Styles.Style style = selectedOwnStyle();
            if (style != null) {
                deleteStyle(style);
            }
        });
        tree.getSelectionModel().selectedItemProperty().addListener(
                (o, old, item) -> deleteStyleButton.setDisable(selectedOwnStyle() == null));
        HBox buttons = new HBox(4, saveAs, deleteStyleButton);
        buttons.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(0, buttons, tree);
        box.setStyle("-fx-background-color: transparent; -fx-padding: 0;");
        // dark like the rest of the panel (the default tree background is light grey)
        tree.setStyle("-fx-background-color: transparent; -fx-background-insets: 0;");
        VBox.setVgrow(tree, Priority.ALWAYS);
        pane.setContent(box);
        pane.setAnimated(false);
        pane.setExpanded(true);
        pane.setDisable(true);
    }

    public TitledPane node() {
        return pane;
    }

    /** The photo the styles are applied to (null = none). */
    public void setFile(MediaFile f) {
        file = f;
        pane.setDisable(f == null);
    }

    /** The own style selected in the tree, or null. */
    private Styles.Style selectedOwnStyle() {
        TreeItem<Entry> item = tree.getSelectionModel().getSelectedItem();
        Styles.Style style = item == null ? null : item.getValue().style();
        return style != null && style.own() ? style : null;
    }

    /** Fills the tree again (after a style was saved, renamed or deleted). */
    private void rebuild(String expandCategory) {
        TreeItem<Entry> root = new TreeItem<>(new Entry(I18n.t("styles.title"), null));
        for (Map.Entry<String, List<Styles.Style>> e : Styles.byCategory().entrySet()) {
            TreeItem<Entry> category = new TreeItem<>(new Entry(e.getKey(), null));
            for (Styles.Style style : e.getValue()) {
                category.getChildren().add(new TreeItem<>(new Entry(style.name(), style)));
            }
            category.setExpanded(e.getKey().equals(expandCategory));
            root.getChildren().add(category);
        }
        tree.setRoot(root);
    }

    /** LightZone's "Save Style": chosen tools of the photo under a name. */
    private void saveStyle() {
        List<AbstractImageFilter> tools = ToolDialogs.toolsOf(file);
        if (tools.isEmpty()) {
            ToolDialogs.inform(saveAs, I18n.t("tools.noToolsToCopy"));
            return;
        }
        List<AbstractImageFilter> chosen = ToolDialogs.chooseTools(saveAs, I18n.t("styles.saveAs"), tools);
        if (chosen.isEmpty()) {
            return;
        }
        Optional<String> name = ToolDialogs.askName(saveAs, I18n.t("styles.saveAs"), "");
        if (name.isEmpty()) {
            return;
        }
        if (UserStyles.exists(name.get())
                && !ToolDialogs.confirm(saveAs, I18n.t("styles.exists", UserStyles.fileName(name.get())))) {
            return;
        }
        try {
            UserStyles.save(name.get(), chosen);
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot save the style", ex);
            ToolDialogs.inform(saveAs, I18n.t("styles.saveFailed"));
        }
        rebuild(I18n.t("styles.own"));
    }

    private void renameStyle(Styles.Style style) {
        Optional<String> name = ToolDialogs.askName(tree, I18n.t("styles.rename"), style.name());
        if (name.isEmpty() || UserStyles.fileName(name.get()).equals(style.name())) {
            return;
        }
        if (UserStyles.exists(name.get())) {
            ToolDialogs.inform(tree, I18n.t("styles.nameTaken", UserStyles.fileName(name.get())));
            return;
        }
        try {
            UserStyles.rename(style.name(), name.get());
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot rename the style", ex);
            ToolDialogs.inform(tree, I18n.t("styles.saveFailed"));
        }
        rebuild(I18n.t("styles.own"));
    }

    private void deleteStyle(Styles.Style style) {
        if (!ToolDialogs.confirm(tree, I18n.t("styles.deleteConfirm", style.name()))) {
            return;
        }
        try {
            UserStyles.delete(style.name());
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot delete the style", ex);
        }
        rebuild(I18n.t("styles.own"));
    }

    private void apply(Styles.Style style) {
        if (file != null) {
            Styles.apply(file, style);
        }
    }

    private static String describe(Styles.Style style) {
        StringBuilder b = new StringBuilder(I18n.t("styles.adds"));
        for (int i = 0; i < style.tools().size(); i++) {
            AbstractImageFilter f = style.tools().get(i).get();
            b.append(i == 0 ? "" : ", ").append(f.displayName());
        }
        return b.toString();
    }
}
