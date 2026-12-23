package org.photoslide.help;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;

/**
 * The help: chapters and full text search on the left, the topic on the
 * right. One window for the whole program, which stays open beside it.
 */
public final class HelpWindow {

    private static final Logger LOG = Logger.getLogger(HelpWindow.class.getName());
    private static final Preferences PREFS = Preferences.userRoot().node("PhotoSlide");
    private static final String LANGUAGE = "HELP_LANGUAGE";
    private static final String FONT_SIZE = "HELP_FONT_SIZE";
    private static final int DEFAULT_FONT = 14;
    private static final int MIN_FONT = 10;
    private static final int MAX_FONT = 24;
    private static final KeyCombination FIND = new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN);

    private static HelpWindow instance;

    private record Place(String topic, String anchor) {
    }

    private Stage stage;
    private final BorderPane root = new BorderPane();
    private final TextField searchField = new TextField();
    private final TreeView<Object> tree = new TreeView<>();
    private final ListView<HelpSearch.Hit> hitList = new ListView<>();
    private final Label nothingFound = new Label();
    private final ScrollPane page = new ScrollPane();
    private final Button back = new Button(null, new FontIcon("ti-arrow-left"));
    private final Button forward = new Button(null, new FontIcon("ti-arrow-right"));
    private final PauseTransition typing = new PauseTransition(Duration.millis(200));
    private final Map<String, TreeItem<Object>> treeItems = new HashMap<>();
    private final Deque<Place> backward = new ArrayDeque<>();
    private final Deque<Place> ahead = new ArrayDeque<>();
    private HelpContent content;
    private CompletableFuture<HelpSearch> search;
    private Place shown;
    private int fontSize = Math.clamp(PREFS.getInt(FONT_SIZE, DEFAULT_FONT), MIN_FONT, MAX_FONT);
    /** the selection of the tree or list is set by the program, not by the user */
    private boolean selecting;

    private HelpWindow() {
        build();
        String saved = PREFS.get(LANGUAGE, I18n.locale().getLanguage());
        load(saved.equals("de") ? "de" : "en");
    }

    /**
     * Shows the help (JavaFX thread).
     *
     * @param from the window it is opened from; if that one is modal, the help
     * belongs to it (it could not be used otherwise)
     * @param topic a topic of help/index.json with an optional "#anchor"; an
     * unknown one shows the first topic
     */
    public static void show(Window from, String topic) {
        if (instance == null) {
            instance = new HelpWindow();
        }
        instance.open(from);
        instance.clearSearch();                          // the chapters show where the topic is
        instance.go(topic);
    }

    /** Closes the help, e.g. with the main window. */
    public static void close() {
        if (instance != null && instance.stage != null) {
            instance.stage.close();
        }
    }

    // ------------------------------------------------------------------
    // window
    // ------------------------------------------------------------------
    private void open(Window from) {
        Window owner = from instanceof Stage s && s.getModality() != Modality.NONE ? from : null;
        if (stage != null && stage.isShowing() && stage.getOwner() == owner) {
            stage.setIconified(false);
            stage.toFront();
            return;
        }
        double width = stage == null ? 1080 : stage.getScene().getWidth();
        double height = stage == null ? 760 : stage.getScene().getHeight();
        if (stage != null) {
            stage.close();
            stage.getScene().setRoot(new Region());        // the content moves to the new window
        }
        stage = new Stage();
        if (owner != null) {
            stage.initOwner(owner);
        }
        Scene scene = new Scene(root, width, height, Color.rgb(50, 50, 50));
        scene.getStylesheets().addAll(css("MainView.css"), css("Help.css"));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        stage.setScene(scene);
        stage.setMinWidth(520);
        stage.setMinHeight(360);
        stage.getIcons().add(new Image(HelpWindow.class.getResourceAsStream("/org/photoslide/img/Installericon.png")));
        updateTitle();
        stage.show();
        searchField.requestFocus();
    }

    private static String css(String name) {
        return HelpWindow.class.getResource("/org/photoslide/css/" + name).toExternalForm();
    }

    private void build() {
        searchField.setPromptText(I18n.t("help.search"));
        searchField.textProperty().addListener(o -> typing.playFromStart());
        typing.setOnFinished(e -> find());
        searchField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && hitList.isVisible()) {
                hitList.requestFocus();
                hitList.getSelectionModel().selectFirst();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                typing.stop();
                find();
                hitList.getSelectionModel().selectFirst();
                e.consume();
            }
        });

        tree.setShowRoot(false);
        tree.setCellFactory(t -> new TreeCell<>() {
            @Override
            protected void updateItem(Object item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item instanceof HelpContent.Chapter c ? c.title()
                        : item instanceof HelpContent.Topic p ? p.title() : null);
                setGraphic(!empty && item instanceof HelpContent.Chapter c ? new FontIcon(c.icon()) : null);
            }
        });
        tree.getSelectionModel().selectedItemProperty().addListener((o, a, item) -> {
            if (!selecting && item != null && item.getValue() instanceof HelpContent.Topic t) {
                visit(new Place(t.id(), null));
            }
        });
        // a click anywhere on a chapter opens or closes it
        tree.setOnMouseClicked(e -> {
            TreeItem<Object> item = tree.getSelectionModel().getSelectedItem();
            if (item != null && !item.isLeaf() && e.getClickCount() == 1
                    && !(e.getTarget() instanceof Region r && r.getStyleClass().contains("arrow"))) {
                item.setExpanded(!item.isExpanded());
                tree.getSelectionModel().clearSelection();
            }
        });

        hitList.setCellFactory(l -> new HitCell());
        hitList.getSelectionModel().selectedItemProperty().addListener((o, a, hit) -> {
            if (!selecting && hit != null) {
                visit(new Place(hit.topic().id(), hit.anchor()));
            }
        });
        nothingFound.setWrapText(true);
        nothingFound.getStyleClass().add("help-nothing");
        StackPane.setAlignment(nothingFound, Pos.TOP_LEFT);
        showHits(false);

        StackPane lists = new StackPane(tree, hitList, nothingFound);
        VBox.setVgrow(lists, Priority.ALWAYS);
        VBox left = new VBox(searchField, lists);
        left.getStyleClass().add("help-side");
        left.setMinWidth(180);
        SplitPane.setResizableWithParent(left, false);

        page.setFitToWidth(true);
        page.getStyleClass().add("help-page");
        SplitPane split = new SplitPane(left, page);
        split.setDividerPositions(0.27);

        tool(back, "help.back", this::goBack);
        tool(forward, "help.forward", this::goForward);
        Button smaller = new Button("A");
        smaller.getStyleClass().add("help-smaller");
        tool(smaller, "help.smaller", () -> changeFontSize(-1));
        Button larger = new Button("A");
        larger.getStyleClass().add("help-larger");
        tool(larger, "help.larger", () -> changeFontSize(1));
        ComboBox<String> language = new ComboBox<>();
        language.getItems().addAll("Deutsch", "English");
        language.setTooltip(new Tooltip(I18n.t("help.language")));
        String saved = PREFS.get(LANGUAGE, I18n.locale().getLanguage());
        language.getSelectionModel().select(saved.equals("de") ? 0 : 1);
        language.valueProperty().addListener((o, a, b) -> {
            String l = b.equals("Deutsch") ? "de" : "en";
            PREFS.put(LANGUAGE, l);
            load(l);
        });
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox bar = new HBox(back, forward, space, smaller, larger, language);
        bar.getStyleClass().add("help-bar");
        root.setTop(bar);
        root.setCenter(split);
        root.getStyleClass().add("help-root");
        setFontSize(fontSize);
        updateButtons();
    }

    private static void tool(Button b, String tip, Runnable action) {
        b.setTooltip(new Tooltip(I18n.t(tip)));
        b.setFocusTraversable(false);
        b.getStyleClass().add("help-tool");
        b.setOnAction(e -> action.run());
    }

    private void key(KeyEvent e) {
        if (FIND.match(e)) {
            searchField.requestFocus();
            searchField.selectAll();
            e.consume();
        } else if (e.getCode() == KeyCode.ESCAPE) {
            if (searchField.getText().isEmpty()) {
                stage.close();
            } else {
                searchField.clear();
                searchField.requestFocus();
            }
            e.consume();
        } else if (e.getCode() == KeyCode.LEFT && e.isAltDown()) {
            goBack();
            e.consume();
        } else if (e.getCode() == KeyCode.RIGHT && e.isAltDown()) {
            goForward();
            e.consume();
        }
    }

    private void changeFontSize(int by) {
        setFontSize(fontSize + by);
        PREFS.putInt(FONT_SIZE, fontSize);
    }

    private void setFontSize(int size) {
        fontSize = Math.clamp(size, MIN_FONT, MAX_FONT);
        page.setStyle("-fx-font-size: " + fontSize + "px;");
    }

    private void updateTitle() {
        if (stage != null) {
            HelpContent.Topic t = shown == null ? null : content.topic(shown.topic());
            stage.setTitle(I18n.t("help.title") + (t == null ? "" : " – " + t.title()));
        }
    }

    // ------------------------------------------------------------------
    // content
    // ------------------------------------------------------------------
    /** Loads the texts of the language and shows the same topic in it. */
    private void load(String language) {
        try {
            content = HelpContent.load(language);
        } catch (IOException ex) {
            LOG.log(Level.SEVERE, "Cannot load the help", ex);
            page.setContent(new Label(ex.toString()));
            return;
        }
        HelpContent loaded = content;
        search = CompletableFuture.supplyAsync(() -> new HelpSearch(loaded));
        TreeItem<Object> top = new TreeItem<>();
        treeItems.clear();
        for (HelpContent.Chapter c : content.chapters()) {
            TreeItem<Object> chapter = new TreeItem<>(c);
            chapter.setExpanded(content.chapters().size() < 6);
            for (HelpContent.Topic t : c.topics()) {
                TreeItem<Object> item = new TreeItem<>(t);
                treeItems.put(t.id(), item);
                chapter.getChildren().add(item);
            }
            top.getChildren().add(chapter);
        }
        selecting = true;
        tree.setRoot(top);
        selecting = false;
        if (shown != null) {
            display(shown);
        }
        find();
    }

    private void find() {
        String query = searchField.getText();
        List<String> terms = HelpSearch.terms(query);
        if (terms.isEmpty()) {
            boolean marked = hitList.isVisible();
            showHits(false);
            if (marked && shown != null) {
                display(shown);                           // without the marked words
            }
            return;
        }
        HelpContent of = content;
        search.thenApply(s -> s.search(query)).whenComplete((hits, error) -> Platform.runLater(() -> {
            if (error != null) {
                LOG.log(Level.WARNING, "Search in the help", error);
                return;
            }
            // typed on, or another language meanwhile
            if (of != content || !query.equals(searchField.getText())) {
                return;
            }
            selecting = true;
            hitList.getItems().setAll(hits);
            hitList.getSelectionModel().clearSelection();
            selecting = false;
            nothingFound.setText(hits.isEmpty() ? I18n.t("help.nothingFound", query.strip()) : "");
            showHits(true);
        }));
    }

    private void clearSearch() {
        searchField.clear();
        typing.stop();
        showHits(false);
    }

    private void showHits(boolean hits) {
        hitList.setVisible(hits);
        nothingFound.setVisible(hits && hitList.getItems().isEmpty());
        tree.setVisible(!hits);
    }

    private void go(String target) {
        int hash = target.indexOf('#');
        String id = hash < 0 ? target : target.substring(0, hash);
        if (content == null || content.topics().isEmpty()) {
            return;
        }
        if (content.topic(id) == null) {
            LOG.log(Level.WARNING, "No help topic {0}", id);
            visit(new Place(content.topics().keySet().iterator().next(), null));
        } else {
            visit(new Place(id, hash < 0 ? null : target.substring(hash + 1)));
        }
    }

    /** Shows a place the user has chosen; the one before is reached with the back button. */
    private void visit(Place p) {
        if (shown != null && !shown.equals(p)) {
            backward.push(shown);
            ahead.clear();
        }
        display(p);
    }

    private void goBack() {
        if (!backward.isEmpty()) {
            ahead.push(shown);
            display(backward.pop());
        }
    }

    private void goForward() {
        if (!ahead.isEmpty()) {
            backward.push(shown);
            display(ahead.pop());
        }
    }

    private void updateButtons() {
        back.setDisable(backward.isEmpty());
        forward.setDisable(ahead.isEmpty());
    }

    private void display(Place p) {
        shown = p;
        HelpContent.Topic topic = content.topic(p.topic());
        HelpRenderer renderer = new HelpRenderer(content.language(),
                hitList.isVisible() ? HelpSearch.terms(searchField.getText()) : List.of(), this::link, this::enlarge);
        VBox box = renderer.render(topic);
        page.setContent(box);
        selecting = true;
        TreeItem<Object> item = treeItems.get(p.topic());
        if (item != null) {
            item.getParent().setExpanded(true);
            tree.getSelectionModel().select(item);
        }
        selecting = false;
        updateTitle();
        updateButtons();
        Node target = p.anchor() != null ? renderer.anchors().get(p.anchor()) : renderer.firstMatch();
        page.setVvalue(0);
        if (target != null) {
            Platform.runLater(() -> scrollTo(box, target, p.anchor() != null));
        }
    }

    /** @param toTop false: only if the node is not visible anyway */
    private void scrollTo(VBox box, Node target, boolean toTop) {
        if (page.getContent() != box) {
            return;
        }
        page.applyCss();
        page.layout();
        double view = page.getViewportBounds().getHeight();
        double room = box.getHeight() - view;
        Bounds b = box.sceneToLocal(target.localToScene(target.getBoundsInLocal()));
        if (room > 0 && (toTop || b.getMaxY() > view)) {
            page.setVvalue(Math.clamp((b.getMinY() - 12) / room, 0, 1));
        }
    }

    private void link(String destination) {
        if (destination.startsWith(HelpRenderer.HELP)) {
            go(destination.substring(HelpRenderer.HELP.length()));
            return;
        }
        // on its own thread: AWT must not block JavaFX
        Thread.ofPlatform().daemon().start(() -> {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI.create(destination));
                }
            } catch (IOException | RuntimeException ex) {
                LOG.log(Level.WARNING, "Cannot open " + destination, ex);
            }
        });
    }

    /** The picture in its own window; a click or Esc closes it. */
    private void enlarge(String name) {
        HelpImage picture = HelpImage.load(content.language(), name);
        if (picture == null) {
            return;
        }
        javafx.geometry.Rectangle2D screen = javafx.stage.Screen.getPrimary().getVisualBounds();
        double scale = Math.min(1, Math.min(screen.getWidth() * 0.9 / picture.pixelWidth(),
                screen.getHeight() * 0.85 / picture.pixelHeight()));
        Stage s = new Stage();
        s.initOwner(stage);
        StackPane pane = new StackPane(picture);
        Scene scene = new Scene(pane, picture.pixelWidth() * scale, picture.pixelHeight() * scale, Color.rgb(50, 50, 50));
        scene.getStylesheets().addAll(css("MainView.css"), css("Help.css"));
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                s.close();
            }
        });
        picture.setOnOpen(s::close);
        s.setTitle(stage.getTitle());
        s.setScene(scene);
        s.addEventHandler(WindowEvent.WINDOW_SHOWN, e -> pane.requestFocus());
        s.show();
    }

    /** A search result: topic, section and the words around the match. */
    private static final class HitCell extends ListCell<HelpSearch.Hit> {

        private final Label title = new Label();
        private final Label section = new Label();
        private final Label excerpt = new Label();
        private final VBox box = new VBox(title, section, excerpt);

        HitCell() {
            title.getStyleClass().add("help-hit-title");
            section.getStyleClass().add("help-hit-section");
            excerpt.getStyleClass().add("help-hit-excerpt");
            excerpt.setWrapText(true);
            box.setMinWidth(0);
            // as wide as the list, so the excerpt wraps
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(HelpSearch.Hit hit, boolean empty) {
            super.updateItem(hit, empty);
            if (empty || hit == null) {
                setGraphic(null);
                return;
            }
            title.setText(hit.topic().title());
            section.setText(hit.section());
            section.setVisible(!hit.section().isEmpty());
            section.setManaged(!hit.section().isEmpty());
            excerpt.setText(hit.excerpt());
            setGraphic(box);
        }
    }
}
