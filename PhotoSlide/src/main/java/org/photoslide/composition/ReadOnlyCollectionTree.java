package org.photoslide.composition;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.control.Accordion;
import javafx.scene.control.TitledPane;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.browsercollections.FilenameComparator;
import org.photoslide.browsercollections.PathItem;
import org.photoslide.browsercollections.library.Libraries;
import org.photoslide.browsercollections.library.LibraryNode;
import org.photoslide.browsercollections.library.LibraryProvider;

/**
 * The collections of the browser as trees to choose a folder or album from:
 * read only (no editing, no menus, no drag and drop). Sub folders are read
 * when a node is expanded the first time.
 */
final class ReadOnlyCollectionTree {

    private static final Logger LOG = Logger.getLogger(ReadOnlyCollectionTree.class.getName());

    private final Accordion accordion;
    private final ExecutorService executor;
    private final Consumer<PathItem> onSelect;

    ReadOnlyCollectionTree(Accordion accordion, ExecutorService executor, Consumer<PathItem> onSelect) {
        this.accordion = accordion;
        this.executor = executor;
        this.onSelect = onSelect;
    }

    /** One pane per collection root (folder or photo library). */
    void load(List<String> roots) {
        accordion.getPanes().clear();
        for (String r : roots) {
            Path root = Path.of(r);
            boolean library = Libraries.isLibrary(root);
            TreeItem<PathItem> rootItem = new TreeItem<>(new PathItem(root));
            TreeView<PathItem> tree = new TreeView<>(rootItem);
            tree.setEditable(false);
            tree.setShowRoot(false);
            tree.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
                if (n != null && n.getValue() != null && !isPlaceholder(n)) {
                    onSelect.accept(n.getValue());
                }
            });
            String name = root.getFileName() == null ? root.toString() : root.getFileName().toString();
            TitledPane pane = new TitledPane(name, tree);
            pane.setGraphic(new FontIcon(library ? "ti-gallery" : "ti-agenda"));
            accordion.getPanes().add(pane);
            rootItem.setExpanded(true);
            executor.submit(() -> {
                try {
                    if (library) {
                        LibraryProvider provider = Libraries.provider(root);
                        List<LibraryNode> nodes = provider.topLevel();
                        Platform.runLater(() -> {
                            nodes.forEach(n -> rootItem.getChildren().add(libraryItem(provider, n)));
                            tree.setShowRoot(rootItem.getChildren().isEmpty());
                        });
                    } else {
                        List<Child> dirs = subFolders(root);
                        Platform.runLater(() -> {
                            dirs.forEach(c -> rootItem.getChildren().add(folderItem(c)));
                            tree.setShowRoot(rootItem.getChildren().isEmpty());
                        });
                    }
                } catch (IOException | RuntimeException ex) {
                    LOG.log(Level.WARNING, "Cannot read the collection " + root, ex);
                    Platform.runLater(() -> tree.setShowRoot(true));
                }
            });
        }
        if (!accordion.getPanes().isEmpty()) {
            accordion.setExpandedPane(accordion.getPanes().get(0));
        }
    }

    private record Child(Path path, boolean hasChildren) {
    }

    /** The entry shown while the sub nodes are read. */
    private static final class Waiting extends PathItem {

        Waiting() {
            super(Path.of(I18n.t("coll.pleaseWait")));
        }
    }

    private static boolean isPlaceholder(TreeItem<PathItem> item) {
        return item.getValue() instanceof Waiting;
    }

    private static TreeItem<PathItem> placeholder() {
        return new TreeItem<>(new Waiting());
    }

    private TreeItem<PathItem> folderItem(Child c) {
        TreeItem<PathItem> item = new TreeItem<>(new PathItem(c.path()));
        if (!c.hasChildren()) {
            return item;
        }
        TreeItem<PathItem> wait = placeholder();
        item.getChildren().add(wait);
        EventHandler<TreeItem.TreeModificationEvent<PathItem>> onExpand = new EventHandler<>() {
            @Override
            public void handle(TreeItem.TreeModificationEvent<PathItem> event) {
                if (event.getTreeItem() != item) {
                    return;
                }
                item.removeEventHandler(TreeItem.branchExpandedEvent(), this);
                executor.submit(() -> {
                    try {
                        List<Child> dirs = subFolders(c.path());
                        Platform.runLater(() -> {
                            item.getChildren().remove(wait);
                            dirs.forEach(d -> item.getChildren().add(folderItem(d)));
                        });
                    } catch (IOException | RuntimeException ex) {
                        LOG.log(Level.WARNING, "Cannot read " + c.path(), ex);
                        Platform.runLater(() -> {
                            item.getChildren().remove(wait);
                            item.addEventHandler(TreeItem.branchExpandedEvent(), this);
                        });
                    }
                });
            }
        };
        item.addEventHandler(TreeItem.branchExpandedEvent(), onExpand);
        return item;
    }

    private TreeItem<PathItem> libraryItem(LibraryProvider provider, LibraryNode node) {
        TreeItem<PathItem> item = new TreeItem<>(new PathItem(Libraries.virtualPath(provider.root(), node.id()), node));
        item.setGraphic(new FontIcon(switch (node.kind()) {
            case FOLDER -> "ti-folder";
            case ALBUM -> "ti-gallery";
            case EVENT -> "ti-calendar";
        }));
        if (!node.hasChildren()) {
            return item;
        }
        TreeItem<PathItem> wait = placeholder();
        item.getChildren().add(wait);
        EventHandler<TreeItem.TreeModificationEvent<PathItem>> onExpand = new EventHandler<>() {
            @Override
            public void handle(TreeItem.TreeModificationEvent<PathItem> event) {
                if (event.getTreeItem() != item) {
                    return;
                }
                item.removeEventHandler(TreeItem.branchExpandedEvent(), this);
                executor.submit(() -> {
                    try {
                        List<LibraryNode> children = provider.children(node.id());
                        Platform.runLater(() -> {
                            item.getChildren().remove(wait);
                            children.forEach(n -> item.getChildren().add(libraryItem(provider, n)));
                        });
                    } catch (IOException | RuntimeException ex) {
                        LOG.log(Level.WARNING, "Cannot read the library node " + node.name(), ex);
                        Platform.runLater(() -> {
                            item.getChildren().remove(wait);
                            item.addEventHandler(TreeItem.branchExpandedEvent(), this);
                        });
                    }
                });
            }
        };
        item.addEventHandler(TreeItem.branchExpandedEvent(), onExpand);
        return item;
    }

    /** The visible sub folders (same rules as the collections browser), sorted. */
    private static List<Child> subFolders(Path dir) throws IOException {
        List<Path> dirs = new ArrayList<>();
        try (DirectoryStream<Path> s = Files.newDirectoryStream(dir, ReadOnlyCollectionTree::visibleFolder)) {
            s.forEach(dirs::add);
        }
        dirs.sort(new FilenameComparator());
        List<Child> result = new ArrayList<>(dirs.size());
        for (Path d : dirs) {
            result.add(new Child(d, hasSubFolder(d)));
        }
        return result;
    }

    private static boolean hasSubFolder(Path dir) {
        try (DirectoryStream<Path> s = Files.newDirectoryStream(dir, ReadOnlyCollectionTree::visibleFolder)) {
            return s.iterator().hasNext();
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    private static boolean visibleFolder(Path p) {
        String name = p.getFileName().toString();
        if (name.startsWith(".") || name.startsWith("@") || name.startsWith("Ω")) {
            return false;
        }
        return Files.isDirectory(p);
    }
}
