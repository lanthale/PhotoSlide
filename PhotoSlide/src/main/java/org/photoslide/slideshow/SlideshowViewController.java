package org.photoslide.slideshow;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Bounds;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.DragEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import org.controlsfx.control.GridView;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.help.HelpButton;
import org.photoslide.help.HelpTopics;
import org.photoslide.MainViewController;
import org.photoslide.ThreadFactoryBuilder;
import org.photoslide.map.EventMapImage;
import org.photoslide.ViewModule;
import org.photoslide.browsercollections.PathItem;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.MediaFileLoader;
import org.photoslide.editortools.ToolDialogs;
import org.photoslide.mediapicker.MediaFileReader;
import org.photoslide.mediapicker.ReadOnlyCollectionTree;
import org.photoslide.mediapicker.VideoInfoLoader;
import org.photoslide.slideshow.SlideshowPlayer.Slide;

/**
 * Slideshows: an event is chosen in the (read only) collection tree, its
 * photos and videos are put in order in the grid, get a title, a transition
 * and a duration, and are played in a window or on a monitor.
 *
 * The module is unloaded when it is left: nothing may keep a reference to it
 * (no listeners in static lists). What was not saved is kept as a draft.
 */
public class SlideshowViewController implements Initializable, ViewModule {

    private static final Logger LOG = Logger.getLogger(SlideshowViewController.class.getName());
    private static final double THUMBNAIL = 200;

    private MainViewController mainController;
    @FXML
    private BorderPane rootPane;
    @FXML
    private MenuButton showsButton;
    @FXML
    private Label nameLabel;
    @FXML
    private ComboBox<SlideTransition> transitionCombo;
    @FXML
    private Spinner<Integer> secondsSpinner;
    @FXML
    private ComboBox<SlideFormat> formatCombo;
    @FXML
    private Button titleButton;
    @FXML
    private Button mapButton;
    @FXML
    private Label totalLabel;
    @FXML
    private Label cacheLabel;
    @FXML
    private Button saveButton;
    @FXML
    private Button previewButton;
    @FXML
    private Button startButton;
    @FXML
    private Accordion treeAccordion;
    @FXML
    private Label folderLabel;
    @FXML
    private StackPane gridPane;

    private final SlideshowStore store = new SlideshowStore();
    private SlideshowModel model = new SlideshowModel();
    private SlideCache cache;
    private VideoInfoLoader videos;
    private ExecutorService executor;
    private MediaFileLoader loader;
    private ReadOnlyCollectionTree tree;
    private Task<Listing> listing;
    /** draws the map of the event, null: none is being drawn */
    private Task<Path> mapTask;
    private SlideshowPlayer player;
    private boolean active;
    private boolean closed;
    /** the toolbar is being set from the model: no change events */
    private boolean updatingUi;

    private final ObservableList<MediaFile> media = FXCollections.observableArrayList();
    /** the order of the event itself */
    private List<String> naturalOrder = List.of();
    private final Set<MediaFile> editedThumbnails = new HashSet<>();
    private final Set<String> finishedThumbnails = new HashSet<>();
    private final Map<String, Integer> positions = new HashMap<>();
    private final Set<SlideCell> cells = Collections.newSetFromMap(new WeakHashMap<>());
    private MediaFile selected;

    /** the files of an event; offline: it cannot be reached, only what has a local copy */
    private record Listing(List<MediaFile> files, List<String> natural, boolean offline) {
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        executor = Executors.newFixedThreadPool(2, new ThreadFactoryBuilder().setNamePrefix("slideshow").setDaemon(true).build());
        loader = new MediaFileLoader();
        videos = new VideoInfoLoader(this::updateShow);
        int screenSize = Screen.getScreens().stream().mapToInt(s
                -> (int) Math.ceil(Math.max(s.getBounds().getWidth(), s.getBounds().getHeight()) * s.getOutputScaleX())).max().orElse(0);
        cache = new SlideCache(screenSize, (ready, total) -> cacheLabel.setText(
                total == 0 || ready == total ? "" : I18n.t("slideshowView.localCopies", ready, total)));

        GridView<MediaFile> grid = new GridView<>(media);
        grid.setCellWidth(SlideCell.SIZE);
        grid.setCellHeight(SlideCell.SIZE);
        grid.setHorizontalCellSpacing(8);
        grid.setVerticalCellSpacing(8);
        grid.setCellFactory(g -> {
            SlideCell cell = new SlideCell(this, () -> loader);
            cells.add(cell);
            return cell;
        });
        gridPane.getChildren().add(grid);
        new DragScroll(grid);

        transitionCombo.setItems(FXCollections.observableArrayList(SlideTransition.values()));
        formatCombo.setItems(FXCollections.observableArrayList(SlideFormat.values()));
        secondsSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, SlideshowModel.MAX_SECONDS, SlideshowModel.DEFAULT_SECONDS));
        secondsSpinner.getEditor().setPrefColumnCount(3);
        // a number typed counts also without the enter key; anything else is undone
        secondsSpinner.getEditor().focusedProperty().addListener((o, a, focused) -> {
            if (!focused) {
                commitSeconds();
            }
        });
        transitionCombo.valueProperty().addListener((o, a, b) -> change(() -> model.transition = b));
        formatCombo.valueProperty().addListener((o, a, b) -> change(() -> {
            model.format = b;
            if (mapSlide().isPresent()) {
                drawMap(false);                           // in the new format
            }
        }));
        secondsSpinner.valueProperty().addListener((o, a, b) -> {
            if (b != null) {
                change(() -> model.seconds = b);
            }
        });
        showsButton.setOnShowing(e -> fillMenu());
    }

    private void commitSeconds() {
        try {
            int v = Integer.parseInt(secondsSpinner.getEditor().getText().strip());
            secondsSpinner.getValueFactory().setValue(Math.clamp(v, 1, SlideshowModel.MAX_SECONDS));
        } catch (NumberFormatException ex) {
            // the text of the value again
        }
        secondsSpinner.getEditor().setText(String.valueOf(secondsSpinner.getValue()));
    }

    @Override
    public void injectMainController(MainViewController mainController) {
        this.mainController = mainController;
    }

    @Override
    public boolean unloadOnLeave() {
        return true;
    }

    @Override
    public void activate() {
        if (active || closed) {
            return;
        }
        active = true;
        tree = new ReadOnlyCollectionTree(treeAccordion, mainController.getCollectionsPaneController(), this::chooseEvent);
        tree.load(mainController.getCollectionsPaneController().getCollectionRoots());
        // where the user left off
        String last = SlideshowStore.last();
        SlideshowModel m = store.load(last);
        if (m == null && last != null) {
            m = store.load(null);
        }
        open(m == null ? new SlideshowModel() : m);
    }

    @Override
    public void deactivate() {
        if (!active) {
            return;
        }
        active = false;
        commitSeconds();
        if (model.event != null) {
            try {
                store.saveDraft(model);
                SlideshowStore.rememberLast(model.name);
            } catch (IOException ex) {
                LOG.log(Level.WARNING, "Cannot keep the slideshow", ex);
            }
        }
        shutdown();
    }

    @Override
    public String helpTopic() {
        return org.photoslide.help.HelpTopics.SLIDESHOW;
    }

    @Override
    public void shutdown() {
        if (closed) {
            return;
        }
        if (active) {
            deactivate();                                 // the program ends; calls this method again
            return;
        }
        closed = true;
        if (player != null) {
            player.stop();
        }
        if (tree != null) {
            tree.stop();
        }
        if (listing != null) {
            listing.cancel(false);
        }
        stopMap();
        videos.shutdown();
        cache.shutdown();
        loader.shutdown();
        executor.shutdownNow();
        media.clear();
    }

    // ---------------------------------------------------------------- the show and its event

    /** An event was clicked in the tree: a new show. */
    private void chooseEvent(PathItem item) {
        String path = item.getFilePath().toString();
        if (path.equals(model.event) || !confirmDiscard()) {
            return;
        }
        SlideshowModel m = newModel();
        m.event = path;
        m.library = item.getLibraryNode() != null;
        m.eventTitle = item.toString();
        openNew(m);
    }

    /** A show without event that keeps the settings of the current one. */
    private SlideshowModel newModel() {
        SlideshowModel m = new SlideshowModel();
        m.transition = model.transition;
        m.seconds = model.seconds;
        m.format = model.format;
        return m;
    }

    /** Opens a show without title; the draft and the copies of the one before are deleted. */
    private void openNew(SlideshowModel m) {
        stopEvent();
        try {
            cache.changeFolder(() -> store.delete(null), store.cacheFolder(null));
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot delete the slideshow without title", ex);
        }
        open(m);
    }

    /** Ends everything that works on the files of the event shown. */
    private void stopEvent() {
        if (player != null) {
            player.stop();
        }
        if (listing != null) {
            listing.cancel(false);
        }
        stopMap();
        cache.stopFill();
        videos.clear();
        media.stream().filter(m -> m.isLoading() && !m.isVideoFile()).forEach(loader::cancel);
        media.clear();
        selected = null;
        editedThumbnails.clear();
        finishedThumbnails.clear();
        cacheLabel.setText("");
    }

    private void open(SlideshowModel m) {
        stopEvent();
        model = m;
        try {
            cache.changeFolder(() -> {
            }, store.cacheFolder(m.name));
        } catch (IOException ex) {
            throw new IllegalStateException(ex);          // nothing is done that could fail
        }
        updatingUi = true;
        transitionCombo.setValue(m.transition);
        formatCombo.setValue(m.format);
        secondsSpinner.getValueFactory().setValue(m.seconds);
        updatingUi = false;
        updateShow();
        if (m.event == null) {
            folderLabel.setText(I18n.t("slideshowView.chooseEvent"));
            return;
        }
        folderLabel.setText(m.eventTitle);
        final Path event = Path.of(m.event);
        final List<String> saved = List.copyOf(m.order);
        final Path map = store.mapFile(m.name);
        listing = new Task<>() {
            @Override
            protected Listing call() {
                try {
                    List<MediaFile> files = MediaFileReader.list(event, m.library, true, this::isCancelled, MediaFileReader::read);
                    if (saved.contains(MapSlide.ID) && Files.isRegularFile(map)) {
                        files.addFirst(new MapSlide(map, m.eventTitle));
                    }
                    List<String> natural = files.stream().map(SlideshowViewController::path).toList();
                    Map<String, MediaFile> byPath = files.stream().collect(Collectors.toMap(SlideshowViewController::path, Function.identity(), (a, b) -> a));
                    return new Listing(SlideshowModel.merge(saved, natural).stream().map(byPath::get).toList(), natural, false);
                } catch (IOException | RuntimeException ex) {
                    if (isCancelled()) {
                        return new Listing(List.of(), List.of(), true);
                    }
                    LOG.log(Level.WARNING, "Cannot read " + event, ex);
                    // e.g. the network drive is away: what has a local copy can be shown
                    List<MediaFile> local = new ArrayList<>();
                    for (String s : saved) {
                        if (s.equals(MapSlide.ID)) {
                            if (Files.isRegularFile(map)) {
                                local.add(new MapSlide(map, m.eventTitle));
                            }
                        } else if (cache.findAny(Path.of(s)) != null) {
                            local.add(MediaFileReader.read(Path.of(s), Set.of()));
                        }
                    }
                    return new Listing(local, List.of(), true);
                }
            }
        };
        Task<Listing> mine = listing;
        listing.setOnSucceeded(e -> {
            if (mine == listing && !closed) {
                showFiles(mine.getValue());
            }
        });
        listing.setOnFailed(e -> LOG.log(Level.WARNING, "Cannot read " + event, mine.getException()));
        executor.submit(listing);
    }

    private void showFiles(Listing l) {
        naturalOrder = l.natural();
        media.setAll(l.files());
        moveMap();
        long missing = model.order.stream().filter(p -> media.stream().noneMatch(m -> path(m).equals(p))).count();
        String text = I18n.t(l.offline() ? "slideshowView.offline" : "slideshowView.filesIn", model.eventTitle, media.size());
        if (missing > 0 && !l.offline()) {
            text += "  –  " + I18n.t("slideshowView.missing", missing);
        }
        folderLabel.setText(text);
        if (!l.offline()) {
            model.order = new ArrayList<>(media.stream().map(SlideshowViewController::path).toList());
            // the lengths of all videos belong to the length of the show
            media.stream().filter(MediaFile::isVideoFile).forEach(videos::request);
            fillCache();
        }
        updateShow();
    }

    private void fillCache() {
        // in the order of the show, the title photo first, what is left out not at all
        List<MediaFile> photos = new ArrayList<>(media.stream()
                .filter(m -> !m.isVideoFile() && (!isExcluded(m) || isTitlePhoto(m))).toList());
        photos.sort(Comparator.comparing(m -> !isTitlePhoto(m)));
        cache.fill(photos);
    }

    /** How the show names a slide: its file, or the map. */
    static String path(MediaFile m) {
        return m instanceof MapSlide ? MapSlide.ID : m.getPathStorage().toString();
    }

    // ---------------------------------------------------------------- changes

    private void change(Runnable change) {
        if (updatingUi) {
            return;
        }
        change.run();
        changed();
    }

    private void changed() {
        model.changed = true;
        updateShow();
    }

    /** The slides of the show as it is now, with the title slide. */
    private List<Slide> slides() {
        List<Slide> result = new ArrayList<>();
        if (model.hasTitle()) {
            media.stream().filter(this::isTitlePhoto).findFirst().ifPresent(m -> result.add(new Slide(m, true)));
        }
        media.stream().filter(m -> !isExcluded(m) && !(m.isVideoFile() && videos.isUnplayable(m)))
                .forEach(m -> result.add(new Slide(m, false)));
        return result;
    }

    /** The length of the show in seconds, negative while the length of a video is not known. */
    private double total(List<Slide> slides) {
        List<Double> seconds = new ArrayList<>();
        for (Slide s : slides) {
            if (s.media().isVideoFile()) {
                if (!videos.isKnown(s.media())) {
                    return -1;
                }
                seconds.add(videos.seconds(s.media()));
            } else {
                seconds.add((double) model.seconds);
            }
        }
        return SlideshowTiming.total(seconds, model.transition);
    }

    /** Everything that depends on the show: name, length, buttons, marks in the grid. */
    private void updateShow() {
        if (closed) {
            return;
        }
        String name = model.name == null ? I18n.t("slideshowView.unnamed") : model.name;
        nameLabel.setText(model.changed ? name + " *" : name);
        positions.clear();
        List<Slide> slides = slides();
        for (Slide s : slides) {
            if (!s.title()) {
                positions.put(path(s.media()), positions.size() + 1);
            }
        }
        double total = total(slides);
        totalLabel.setText(I18n.t("slideshowView.slidesAndTotal", slides.size(),
                total < 0 ? I18n.t("slideshowView.calculating") : SlideshowTiming.format(total)));
        previewButton.setDisable(slides.isEmpty());
        startButton.setDisable(slides.isEmpty());
        titleButton.setDisable(media.stream().allMatch(MediaFile::isVideoFile));
        mapButton.setDisable(media.isEmpty() || mapTask != null);
        saveButton.setDisable(model.event == null || (model.name != null && !model.changed));
        cells.forEach(SlideCell::show);
    }

    // ---------------------------------------------------------------- called by the cells

    Set<MediaFile> editedThumbnails() {
        return editedThumbnails;
    }

    VideoInfoLoader videos() {
        return videos;
    }

    int position(MediaFile m) {
        return positions.getOrDefault(path(m), 0);
    }

    boolean isExcluded(MediaFile m) {
        return model.excluded.contains(path(m));
    }

    boolean isTitlePhoto(MediaFile m) {
        return path(m).equals(model.titlePhoto);
    }

    boolean isSelected(MediaFile m) {
        return m == selected;
    }

    boolean isFinishedThumbnail(MediaFile m) {
        return finishedThumbnails.contains(path(m));
    }

    void select(MediaFile m) {
        selected = m;
        cells.forEach(SlideCell::show);
    }

    void toggleExcluded(MediaFile m) {
        if (m == null) {
            return;
        }
        if (!model.excluded.remove(path(m))) {
            model.excluded.add(path(m));
        }
        changed();
        fillCache();
    }

    /** Puts a slide before or after another one. */
    void move(String source, MediaFile target, boolean after) {
        MediaFile m = media.stream().filter(x -> path(x).equals(source)).findFirst().orElse(null);
        if (m == null || m == target) {
            return;
        }
        List<MediaFile> list = new ArrayList<>(media);
        list.remove(m);
        list.add(list.indexOf(target) + (after ? 1 : 0), m);
        setOrder(list);
    }

    void resetOrder() {
        List<MediaFile> list = new ArrayList<>(media);
        list.sort(Comparator.comparingInt(m -> naturalOrder.indexOf(path(m))));
        setOrder(list);
    }

    private void setOrder(List<MediaFile> list) {
        if (list.equals(media)) {
            return;
        }
        media.setAll(list);
        // files that cannot be reached now keep their place at the end
        List<String> order = new ArrayList<>(list.stream().map(SlideshowViewController::path).toList());
        model.order.stream().filter(p -> !order.contains(p)).toList().forEach(order::add);
        model.order = order;
        changed();
    }

    void setTitlePhoto(MediaFile m) {
        model.titlePhoto = m == null ? null : path(m);
        changed();
        if (m != null) {
            fillCache();
            if (!model.hasTitle()) {
                titleAction();
            }
        }
    }

    /** The thumbnail from the local copy if there is one, else the usual way. */
    void loadThumbnail(MediaFile m, Runnable otherwise) {
        if (executor.isShutdown()) {
            return;
        }
        executor.submit(() -> {
            Image img = null;
            Path copy = cache.find(m);
            if (copy != null) {
                Image i = new Image(copy.toUri().toString(), THUMBNAIL, THUMBNAIL, true, true);
                img = i.isError() ? null : i;
            }
            Image finished = img;
            Platform.runLater(() -> {
                if (closed || !m.isLoading()) {
                    return;
                }
                if (finished == null) {
                    otherwise.run();
                } else {
                    finishedThumbnails.add(path(m));
                    m.setImage(finished);
                    m.setLoading(false);
                }
            });
        });
    }

    // ---------------------------------------------------------------- toolbar

    private void fillMenu() {
        MenuItem neu = item("slideshowView.new", "ti-file", () -> {
            if (confirmDiscard()) {
                openNew(newModel());
            }
        });
        MenuItem rename = item("slideshowView.rename", "ti-pencil", this::rename);
        rename.setDisable(model.name == null);
        MenuItem delete = item("slideshowView.delete", "ti-trash", this::delete);
        delete.setDisable(model.name == null);
        MenuItem clear = item("slideshowView.clearCopies", "ti-harddrive", this::clearCopies);
        long bytes = SlideCache.bytes(store.cacheFolder(model.name));
        clear.setText(I18n.t("slideshowView.clearCopies", String.format(I18n.locale(), "%.1f", bytes / 1e6)));
        clear.setDisable(bytes == 0);
        showsButton.getItems().setAll(neu, rename, delete, clear);
        List<String> names = store.names();
        if (!names.isEmpty()) {
            showsButton.getItems().add(new SeparatorMenuItem());
        }
        for (String n : names) {
            MenuItem mi = new MenuItem(n);
            mi.setMnemonicParsing(false);
            if (n.equals(model.name)) {
                mi.setGraphic(new FontIcon("fa-check"));
            }
            mi.setOnAction(e -> openSaved(n));
            showsButton.getItems().add(mi);
        }
    }

    private static MenuItem item(String key, String icon, Runnable action) {
        MenuItem mi = new MenuItem(I18n.t(key), new FontIcon(icon));
        mi.setOnAction(e -> action.run());
        return mi;
    }

    private void openSaved(String name) {
        if (name.equals(model.name) || !confirmDiscard()) {
            return;
        }
        SlideshowModel m = store.load(name);
        if (m != null) {
            open(m);
        }
    }

    /** True if the current show may be closed; its unsaved changes are given up then. */
    private boolean confirmDiscard() {
        if (!model.changed || model.event == null) {
            return true;
        }
        if (!ToolDialogs.confirm(rootPane, I18n.t("slideshowView.discardChanges"))) {
            return false;
        }
        try {
            store.discardDraft(model);
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot delete the draft", ex);
        }
        return true;
    }

    @FXML
    private void saveAction() {
        commitSeconds();
        String name = model.name;
        if (name == null) {
            name = askName(model.hasTitle() ? model.titleText : model.eventTitle);
            if (name == null) {
                return;
            }
        }
        store(name);
    }

    private void rename() {
        String name = askName(model.name);
        if (name != null && !name.equals(model.name)) {
            store(name);
        }
    }

    /** Asks for a title until it can be used; null = cancelled. */
    private String askName(String proposal) {
        String text = proposal;
        while (true) {
            TextInputDialog d = new TextInputDialog(text);
            ToolDialogs.style(d, rootPane);
            d.setTitle(I18n.t("slideshowView.save"));
            d.setHeaderText(I18n.t("slideshowView.nameQuestion"));
            Optional<String> answer = d.showAndWait().map(String::strip).filter(s -> !s.isEmpty());
            if (answer.isEmpty()) {
                return null;
            }
            text = answer.get();
            if (SlideshowStore.isReserved(text)) {
                ToolDialogs.inform(rootPane, I18n.t("slideshowView.nameReserved", text));
            } else if (!store.exists(text) || (model.name != null && store.sameFolder(text, model.name))
                    || ToolDialogs.confirm(rootPane, I18n.t("slideshowView.replace", text))) {
                return text;
            }
        }
    }

    /** Saves the show under the title; its folder with the local copies gets the title too. */
    private void store(String name) {
        try {
            String before = model.name;
            if (!name.equals(before)) {
                cache.changeFolder(() -> store.rename(before, name), store.cacheFolder(name));
                model.name = name;
                moveMap();
            }
            store.save(model);
            status(I18n.t("slideshowView.saved", name));
        } catch (IOException ex) {
            model.changed = true;
            LOG.log(Level.WARNING, "Cannot save the slideshow", ex);
            ToolDialogs.inform(rootPane, I18n.t("slideshowView.saveFailed", String.valueOf(ex.getMessage())));
        }
        updateShow();
    }

    private void delete() {
        if (!ToolDialogs.confirm(rootPane, I18n.t("slideshowView.deleteConfirm", model.name))) {
            return;
        }
        String name = model.name;
        SlideshowModel next = newModel();
        stopEvent();
        try {
            cache.changeFolder(() -> store.delete(name), store.cacheFolder(null));
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot delete the slideshow", ex);
            ToolDialogs.inform(rootPane, I18n.t("slideshowView.deleteFailed", String.valueOf(ex.getMessage())));
        }
        SlideshowStore.rememberLast(null);
        openNew(next);
    }

    private void clearCopies() {
        cache.stopFill();
        Path dir = store.cacheFolder(model.name);
        try {
            cache.changeFolder(() -> SlideshowStore.deleteFolder(dir), dir);
            cacheLabel.setText("");
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot delete the local copies", ex);
        }
    }

    // ---------------------------------------------------------------- the map of the event

    private Optional<MediaFile> mapSlide() {
        return media.stream().filter(m -> m instanceof MapSlide).findFirst();
    }

    /** The folder of the show was renamed, with the map in it. */
    private void moveMap() {
        mapSlide().ifPresent(m -> m.setPathStorage(store.mapFile(model.name)));
    }

    private void stopMap() {
        if (mapTask != null) {
            mapTask.cancel(true);
            mapTask = null;
        }
    }

    /** Adds the map after the selected slide, or draws it again. */
    @FXML
    private void mapAction() {
        drawMap(true);
    }

    /**
     * Draws the 2D map with the places of the slides (without those left out)
     * in the format of the show.
     *
     * @param asked by the user: problems are told in a dialog
     */
    void drawMap(boolean asked) {
        stopMap();
        List<Path> photos = media.stream().filter(m -> !(m instanceof MapSlide) && !isExcluded(m)).map(MediaFile::getPathStorage).toList();
        final Path event = Path.of(model.event);
        final String title = model.eventTitle;
        final SlideFormat format = model.format;
        final var metadata = mainController.getMetadataPaneController();
        Task<Path> task = new Task<>() {
            @Override
            protected Path call() throws Exception {
                double[] s = format.ratio() >= 1 ? format.fit(1920, 1200) : format.fit(1200, 1920);
                Image img = EventMapImage.draw(this, event, title, photos, metadata, (int) Math.round(s[0]), (int) Math.round(s[1]));
                if (img == null) {
                    return null;
                }
                Path tmp = Files.createTempFile("photoslide-map", ".jpg");
                try {
                    SlideCache.write(SlideCache.rgb(img), tmp);
                    return tmp;
                } catch (IOException | RuntimeException ex) {
                    Files.deleteIfExists(tmp);
                    throw ex;
                }
            }
        };
        mapTask = task;
        updateShow();
        status(I18n.t("slideshowView.mapDrawing"));
        task.setOnSucceeded(e -> {
            Path drawn = task.getValue();
            if (task != mapTask) {
                deleteQuietly(drawn);                     // another event was opened meanwhile
                return;
            }
            mapTask = null;
            status("");
            if (drawn == null) {
                mapProblem(asked, I18n.t("slideshowView.mapNoPositions"));
            } else {
                try {
                    useMap(drawn);
                } catch (IOException ex) {
                    LOG.log(Level.WARNING, "Cannot keep the map", ex);
                    mapProblem(asked, I18n.t("slideshowView.mapFailed", String.valueOf(ex.getMessage())));
                } finally {
                    deleteQuietly(drawn);
                }
            }
            updateShow();
        });
        task.setOnFailed(e -> {
            if (task != mapTask) {
                return;
            }
            mapTask = null;
            LOG.log(Level.WARNING, "Cannot draw the map", task.getException());
            status("");
            mapProblem(asked, I18n.t("slideshowView.mapFailed", task.getException() instanceof IOException
                    ? I18n.t("slideshowView.mapOffline") : String.valueOf(task.getException().getMessage())));
            updateShow();
        });
        // not on the executor: the thumbnails go on meanwhile
        Thread.ofVirtual().name("slideshowMap").start(task);
    }

    private void mapProblem(boolean asked, String text) {
        if (asked) {
            ToolDialogs.inform(rootPane, text);
        } else {
            status(text);
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            if (file != null) {
                Files.deleteIfExists(file);
            }
        } catch (IOException ex) {
            LOG.log(Level.FINE, "Cannot delete " + file, ex);
        }
    }

    /** Takes the drawn map into the folder of the show and shows it. */
    private void useMap(Path drawn) throws IOException {
        Path file = store.mapFile(model.name);
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".part");
        Files.copy(drawn, part, StandardCopyOption.REPLACE_EXISTING);
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        finishedThumbnails.remove(MapSlide.ID);
        Optional<MediaFile> existing = mapSlide();
        if (existing.isPresent()) {
            // the same slide with a new picture
            MediaFile m = existing.get();
            editedThumbnails.remove(m);
            m.setUnModifiyAbleImage(null);
            m.setImage(null);
            m.setLoading(true);
            cells.stream().filter(c -> c.getItem() == m).forEach(SlideCell::request);
            return;
        }
        MediaFile m = new MapSlide(file, model.eventTitle);
        List<MediaFile> list = new ArrayList<>(media);
        list.add(selected == null ? 0 : list.indexOf(selected) + 1, m);
        if (!naturalOrder.isEmpty()) {
            naturalOrder = Stream.concat(Stream.of(MapSlide.ID), naturalOrder.stream().filter(p -> !p.equals(MapSlide.ID))).toList();
        }
        setOrder(list);
        select(m);
    }

    void removeMap() {
        stopMap();
        media.removeIf(m -> m instanceof MapSlide);
        model.order.remove(MapSlide.ID);
        model.excluded.remove(MapSlide.ID);
        if (MapSlide.ID.equals(model.titlePhoto)) {
            model.titlePhoto = null;
        }
        if (selected instanceof MapSlide) {
            selected = null;
        }
        changed();
    }

    @FXML
    private void titleAction() {
        Dialog<ButtonType> d = new Dialog<>();
        ToolDialogs.style(d, rootPane);
        d.setTitle(I18n.t("slideshowView.title"));
        d.setHeaderText(null);
        d.setGraphic(new FontIcon("ti-text:30"));
        TextField text = new TextField(model.titleText == null || model.titleText.isBlank()
                ? (model.name != null ? model.name : model.eventTitle) : model.titleText);
        text.setPrefColumnCount(28);
        Spinner<Integer> size = new Spinner<>(3, 30, model.titleSize);
        ColorPicker color = new ColorPicker(Color.web(model.titleColor));
        GridPane g = new GridPane(12, 10);
        g.addRow(0, new Label(I18n.t("slideshowView.titleText")), text);
        g.addRow(1, new Label(I18n.t("slideshowView.titleSize")), size);
        g.addRow(2, new Label(I18n.t("slideshowView.titleColor")), color);
        ComboBox<TitleFrame> frame = new ComboBox<>(FXCollections.observableArrayList(TitleFrame.values()));
        frame.setValue(model.titleFrame);
        g.addRow(3, new Label(I18n.t("slideshowView.titleFrame")), frame);
        Label hint = new Label(I18n.t("slideshowView.titleHint"));
        hint.setWrapText(true);
        hint.setMaxWidth(420);
        g.add(hint, 0, 4, 2, 1);
        // the slide as it will look, while the settings are changed
        SlideshowModel sample = model.copy();
        ImageView photo = new ImageView();
        SlideView slide = new SlideView(photo, 0, sample);
        double[] area = model.format.fit(420, 260);
        slide.setMinSize(area[0], area[1]);
        slide.setMaxSize(area[0], area[1]);
        Runnable update = () -> {
            sample.titleText = text.getText().strip();
            sample.titleSize = size.getValue();
            sample.titleColor = hex(color.getValue());
            sample.titleFrame = frame.getValue();
            slide.requestLayout();
        };
        update.run();
        text.textProperty().addListener(o -> update.run());
        size.valueProperty().addListener(o -> update.run());
        color.valueProperty().addListener(o -> update.run());
        frame.valueProperty().addListener(o -> update.run());
        titlePhotoOrFirst().ifPresent(m -> executor.submit(() -> {
            try {
                Image img = cache.load(m, 1000);
                Platform.runLater(() -> {
                    photo.setImage(img);
                    slide.requestLayout();
                });
            } catch (IOException ex) {
                LOG.log(Level.WARNING, "No preview of the title slide", ex);
            }
        }));
        StackPane preview = new StackPane(slide);
        g.add(preview, 0, 5, 2, 1);
        d.getDialogPane().setContent(g);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        HelpButton.addTo(d.getDialogPane(), HelpTopics.SLIDESHOW_TITLE);
        Platform.runLater(text::requestFocus);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        model.titleText = text.getText().strip();
        model.titleSize = size.getValue();
        model.titleColor = hex(color.getValue());
        model.titleFrame = frame.getValue();
        if (!model.titleText.isEmpty() && media.stream().noneMatch(this::isTitlePhoto)) {
            // no photo chosen: the first one of the show
            titlePhotoOrFirst().ifPresent(m -> model.titlePhoto = path(m));
        }
        changed();
    }

    private Optional<MediaFile> titlePhotoOrFirst() {
        return media.stream().filter(this::isTitlePhoto).findFirst()
                .or(() -> media.stream().filter(m -> !m.isVideoFile() && !(m instanceof MapSlide)).min(Comparator.comparing(this::isExcluded)));
    }

    private static String hex(Color c) {
        return String.format("#%02x%02x%02x", Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255), Math.round(c.getBlue() * 255));
    }

    @FXML
    private void previewAction() {
        play(null);
    }

    @FXML
    private void startAction() {
        commitSeconds();
        List<Slide> slides = slides();
        StartShowDialog.show(rootPane, model, slides.size(), total(slides)).ifPresent(this::play);
    }

    /** Share > Slideshow as movie of the main window (its export button is disabled here). */
    @Override
    public boolean export() {
        commitSeconds();
        List<Slide> slides = slides();
        if (slides.isEmpty()) {
            ToolDialogs.inform(rootPane, I18n.t("slideshowView.movieNoSlides"));
            return true;
        }
        double total = total(slides);
        String name = model.name != null ? model.name : model.hasTitle() ? model.titleText : model.eventTitle;
        MovieDialog.show(rootPane, model, name, slides.size(), total)
                .ifPresent(s -> startExport(new MovieExport(slides, model, s, store.cacheFolder(model.name), total), s, mainController));
        return true;
    }

    /** static: the export goes on when the module is unloaded, and must not keep it. */
    private static void startExport(MovieExport task, MovieSettings settings, MainViewController main) {
        Label st = main.getStatusLabelLeft();
        String file = settings.file().getFileName().toString();
        task.setOnSucceeded(e -> {
            st.textProperty().unbind();
            st.setVisible(true);
            st.setText(task.getValue() == 0 ? I18n.t("slideshowView.movieDone", file)
                    : I18n.t("slideshowView.movieDoneLeftOut", file, task.getValue()));
        });
        task.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Cannot export the movie", task.getException());
            ToolDialogs.inform(st, I18n.t("slideshowView.movieFailed", String.valueOf(task.getException().getMessage())));
        });
        main.getTaskProgressView().getTasks().add(task);
        st.textProperty().unbind();
        st.setVisible(true);
        st.setText(I18n.t("slideshowView.movieStarted", file));
        task.start();
    }

    /** The program ends. */
    public static void stopExports() {
        MovieExport.stopAll();
    }

    /** @param screen null = in a window */
    private void play(Screen screen) {
        commitSeconds();
        if (player != null) {
            player.stop();
        }
        List<Slide> slides = slides();
        if (slides.isEmpty()) {
            return;
        }
        String name = model.name == null ? model.eventTitle : model.name;
        player = new SlideshowPlayer(slides, model, cache, shown -> {
            player = null;
            if (shown == 0 && !closed) {
                status(I18n.t("slideshowView.nothingShown"));
            }
        });
        if (screen == null) {
            player.playInWindow(rootPane.getScene().getWindow(), name);
        } else {
            player.playOnScreen(rootPane.getScene().getWindow(), screen, name);
        }
    }

    private void status(String text) {
        Label st = mainController.getStatusLabelLeft();
        st.textProperty().unbind();
        st.setVisible(true);
        st.setText(text);
    }

    /** Scrolls the grid while a slide is dragged near its upper or lower edge. */
    private static final class DragScroll extends AnimationTimer {

        private static final double EDGE = 50;
        private final GridView<?> grid;
        private double speed;

        DragScroll(GridView<?> grid) {
            this.grid = grid;
            grid.addEventFilter(DragEvent.DRAG_OVER, e -> {
                Bounds b = grid.localToScene(grid.getLayoutBounds());
                double top = e.getSceneY() - b.getMinY();
                double bottom = b.getMaxY() - e.getSceneY();
                speed = top < EDGE ? -(EDGE - top) / 3 : bottom < EDGE ? (EDGE - bottom) / 3 : 0;
                if (speed != 0) {
                    start();
                } else {
                    stop();
                }
            });
            grid.addEventFilter(DragEvent.DRAG_EXITED_TARGET, e -> {
                if (e.getTarget() == grid) {
                    stop();
                }
            });
            grid.addEventFilter(DragEvent.DRAG_DROPPED, e -> stop());
        }

        @Override
        public void handle(long now) {
            if (grid.getScene() == null || !grid.isHover() && !grid.isVisible()) {
                stop();
                return;
            }
            if (grid.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
                flow.scrollPixels(speed);
            }
        }
    }
}
