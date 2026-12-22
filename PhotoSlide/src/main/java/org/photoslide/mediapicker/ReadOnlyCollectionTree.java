package org.photoslide.mediapicker;

import java.nio.file.Path;
import java.util.ArrayList;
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
public final class ReadOnlyCollectionTree {

    private final Accordion accordion;
    private final CollectionsController collections;
    private final Consumer<PathItem> onSelect;
    private final List<CollectionsController.ReadOnlyRoot> trees = new ArrayList<>();

    public ReadOnlyCollectionTree(Accordion accordion, CollectionsController collections, Consumer<PathItem> onSelect) {
        this.accordion = accordion;
        this.collections = collections;
        this.onSelect = onSelect;
    }

    /** Ends the reading of folders (the module is left). */
    public void stop() {
        trees.forEach(CollectionsController.ReadOnlyRoot::stop);
    }

    /** The module is shown again. @return false if folders are missing because of stop(): load again */
    public boolean resume() {
        boolean complete = true;
        for (CollectionsController.ReadOnlyRoot t : trees) {
            complete &= t.resume();
        }
        return complete;
    }

    /** One pane per collection root (folder or photo library). */
    public void load(List<String> roots) {
        stop();
        trees.clear();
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
            trees.add((CollectionsController.ReadOnlyRoot) tree.getRoot());
            pane.setContent(tree);
            accordion.getPanes().add(pane);
        }
        if (!accordion.getPanes().isEmpty()) {
            accordion.setExpandedPane(accordion.getPanes().get(0));
        }
    }
}
