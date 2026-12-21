package org.photoslide.composition;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.Accordion;
import javafx.scene.control.TitledPane;
import javafx.scene.control.TreeView;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.browsercollections.CollectionsController;
import org.photoslide.browsercollections.PathItem;
import org.photoslide.browsercollections.library.Libraries;

/**
 * The collections as trees to choose a folder or album from. The trees are
 * built by the collections browser itself ({@link
 * CollectionsController#createReadOnlyTree}), so they read folders, network
 * shares and photo libraries exactly like it; here they are only shown, read
 * only (no editing, no menus, no drag and drop).
 */
final class ReadOnlyCollectionTree {

    private final Accordion accordion;
    private final CollectionsController collections;
    private final Consumer<PathItem> onSelect;

    ReadOnlyCollectionTree(Accordion accordion, CollectionsController collections, Consumer<PathItem> onSelect) {
        this.accordion = accordion;
        this.collections = collections;
        this.onSelect = onSelect;
    }

    /** One pane per collection root (folder or photo library). */
    void load(List<String> roots) {
        accordion.getPanes().clear();
        for (String r : roots) {
            Path root = Path.of(r);
            boolean library = Libraries.isLibrary(root);
            String name = root.getFileName() == null ? root.toString() : root.getFileName().toString();
            TitledPane pane = new TitledPane(name, null);
            FontIcon icon = new FontIcon(library ? "ti-gallery" : "ti-agenda");
            pane.setGraphic(icon);
            TreeView<PathItem> tree = collections.createReadOnlyTree(r, () -> {
            });
            tree.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
                if (n != null && n.getValue() != null && !CollectionsController.isPlaceholder(n.getValue())) {
                    onSelect.accept(n.getValue());
                }
            });
            pane.setContent(tree);
            accordion.getPanes().add(pane);
        }
        if (!accordion.getPanes().isEmpty()) {
            accordion.setExpandedPane(accordion.getPanes().get(0));
        }
    }
}
