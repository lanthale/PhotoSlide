package org.photoslide.composition;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.Group;
import javafx.scene.control.Accordion;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.controlsfx.control.GridView;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.MainViewController;
import org.photoslide.ThreadFactoryBuilder;
import org.photoslide.ViewModule;
import org.photoslide.browsercollections.FilenameComparator;
import org.photoslide.browsercollections.PathItem;
import org.photoslide.browsercollections.library.Libraries;
import org.photoslide.composition.CollageModel.Item;
import org.photoslide.composition.CollageModel.Title;
import org.photoslide.datamodel.FileTypes;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.MediaFileLoader;
import org.photoslide.editpipeline.EditPipeline;

/**
 * Collages: a folder or album is chosen in the (read only) collection tree,
 * its photos are dragged from the middle column onto the paper, arranged in
 * a pattern, given titles, a frame and an overlay, saved in the app data
 * folder, printed and exported as JPG.
 */
public class CompositionViewController implements Initializable, ViewModule {

    private static final Logger LOG = Logger.getLogger(CompositionViewController.class.getName());
    /** long side of the photos shown in the editor */
    private static final int PREVIEW_SIZE = 1400;
    /** long side limit of a photo in a print or export */
    private static final int MAX_PHOTO_SIZE = 5000;
    private static final int PRINT_PPI = 300;

    private MainViewController mainController;
    @FXML
    private BorderPane rootPane;
    @FXML
    private MenuButton collagesButton;
    @FXML
    private Label nameLabel;
    @FXML
    private ComboBox<CollageFormat> formatCombo;
    @FXML
    private CheckBox landscapeToggle;
    @FXML
    private Spinner<Integer> gapSpinner;
    @FXML
    private Button arrangeButton;
    @FXML
    private ComboBox<CollageFrame> frameCombo;
    @FXML
    private ComboBox<CollageOverlay> overlayCombo;
    @FXML
    private Button titleButton;
    @FXML
    private Button removeButton;
    @FXML
    private Button saveButton;
    @FXML
    private Button exportButton;
    @FXML
    private SplitPane splitPane;
    @FXML
    private Accordion treeAccordion;
    @FXML
    private Label folderLabel;
    @FXML
    private StackPane photosPane;
    @FXML
    private StackPane canvasPane;

    private ExecutorService executor;
    private ExecutorService renderExecutor;
    private MediaFileLoader loader;
    private ReadOnlyCollectionTree tree;
    private List<String> loadedRoots = List.of();
    private final ObservableList<MediaFile> photos = FXCollections.observableArrayList();
    private final Set<MediaFile> editedThumbnails = new HashSet<>();
    private final Map<String, MediaFile> mediaByPath = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<Image>> previews = new HashMap<>();
    private CollageCanvas canvas;
    private Task<List<MediaFile>> listing;
    private boolean dirty;
    /** the toolbar is being set from the model: no change events */
    private boolean updatingUi;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        executor = Executors.newFixedThreadPool(2, new ThreadFactoryBuilder().setNamePrefix("compositions").setDaemon(true).build());
        renderExecutor = Executors.newFixedThreadPool(Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 2, 4),
                new ThreadFactoryBuilder().setNamePrefix("compositionsRender").setDaemon(true).build());
        loader = new MediaFileLoader();

        GridView<MediaFile> grid = new GridView<>(photos);
        grid.setCellWidth(PhotoCell.SIZE);
        grid.setCellHeight(PhotoCell.SIZE);
        grid.setHorizontalCellSpacing(6);
        grid.setVerticalCellSpacing(6);
        grid.setCellFactory(g -> new PhotoCell(loader, editedThumbnails, m -> canvas.addPhoto(m.getPathStorage().toString())));
        photosPane.getChildren().add(grid);

        canvas = new CollageCanvas();
        canvas.setOnChange(this::markDirty);
        canvas.setOnAdded(paths -> paths.forEach(this::preview));
        canvas.setOnEditTitle(t -> {
            if (editTitle(t, false)) {
                canvas.refresh();
                markDirty();
            }
        });
        canvas.setOnSelectionChanged(this::updateButtons);
        canvasPane.getChildren().add(canvas);

        formatCombo.setItems(FXCollections.observableArrayList(CollageFormat.values()));
        frameCombo.setItems(FXCollections.observableArrayList(CollageFrame.values()));
        frameCombo.setCellFactory(l -> new FrameCell());
        frameCombo.setButtonCell(new FrameCell());
        frameCombo.setVisibleRowCount(12);
        overlayCombo.setItems(FXCollections.observableArrayList(CollageOverlay.values()));
        gapSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 50, 3));
        gapSpinner.getEditor().setPrefColumnCount(3);

        formatCombo.valueProperty().addListener((o, a, b) -> layoutChanged(m -> m.format = b));
        landscapeToggle.selectedProperty().addListener((o, a, b) -> layoutChanged(m -> m.landscape = b));
        gapSpinner.valueProperty().addListener((o, a, b) -> layoutChanged(m -> m.gapMm = b));
        frameCombo.valueProperty().addListener((o, a, b) -> layoutChanged(m -> m.frame = b));
        overlayCombo.valueProperty().addListener((o, a, b) -> modelChanged(m -> m.overlay = b));

        collagesButton.setOnShowing(e -> fillCollagesMenu());
        setModel(new CollageModel(), false);
    }

    @Override
    public void injectMainController(MainViewController mainController) {
        this.mainController = mainController;
    }

    @Override
    public void activate() {
        List<String> roots = mainController.getCollectionsPaneController().getCollectionRoots();
        if (!roots.equals(loadedRoots)) {
            loadedRoots = List.copyOf(roots);
            if (tree == null) {
                tree = new ReadOnlyCollectionTree(treeAccordion, mainController.getCollectionsPaneController(), this::showPhotosOf);
            }
            tree.load(roots);
        }
    }

    @Override
    public void shutdown() {
        if (listing != null) {
            listing.cancel();
        }
        loader.shutdown();
        executor.shutdownNow();
        renderExecutor.shutdownNow();
    }

    // ---------------------------------------------------------------- photos column

    /** The photos of the chosen folder or album in the middle column. */
    private void showPhotosOf(PathItem item) {
        if (listing != null) {
            listing.cancel();
        }
        loader.cancleTasks();
        photos.clear();
        editedThumbnails.clear();
        folderLabel.setText(item.toString());
        final Path path = item.getFilePath();
        final boolean libraryNode = item.getLibraryNode() != null;
        listing = new Task<>() {
            @Override
            protected List<MediaFile> call() throws Exception {
                List<MediaFile> result = new ArrayList<>();
                if (libraryNode) {
                    Libraries.NodeRef ref = Libraries.nodeOf(path);
                    if (ref == null) {
                        return result;
                    }
                    for (Path p : ref.provider().assets(ref.nodeId())) {
                        if (isCancelled()) {
                            return result;
                        }
                        if (FileTypes.isValidImage(p.getFileName().toString())) {
                            MediaFile m = media(p);
                            m.setLibraryName(ref.provider().displayName(p));
                            result.add(m);
                        }
                    }
                } else {
                    List<Path> files;
                    try (Stream<Path> s = Files.list(path)) {
                        files = new ArrayList<>(s.filter(p -> !p.getFileName().toString().startsWith("."))
                                .filter(p -> FileTypes.isValidImage(p.getFileName().toString()))
                                .filter(Files::isRegularFile).toList());
                    }
                    files.sort(new FilenameComparator());
                    for (Path p : files) {
                        if (isCancelled()) {
                            return result;
                        }
                        result.add(media(p));
                    }
                }
                return result;
            }
        };
        Task<List<MediaFile>> mine = listing;
        listing.setOnSucceeded(e -> {
            if (mine == listing) {
                photos.setAll(mine.getValue());
                folderLabel.setText(I18n.t("compositionView.photosIn", item.toString(), photos.size()));
            }
        });
        listing.setOnFailed(e -> {
            LOG.log(Level.WARNING, "Cannot list " + path, mine.getException());
            folderLabel.setText(item.toString());
        });
        executor.submit(listing);
    }

    /** The media file of a photo with its edits (one per path). */
    private MediaFile media(Path p) {
        return mediaByPath.computeIfAbsent(p.toString(), k -> {
            MediaFile m = new MediaFile();
            m.setName(p.getFileName().toString());
            m.setPathStorage(p);
            m.setMediaType(MediaFile.MediaTypes.IMAGE);
            try {
                m.readEdits();
            } catch (RuntimeException ex) {
                LOG.log(Level.FINE, "No edits for " + p, ex);
            }
            return m;
        });
    }

    /** The photo as shown in the editor (all edits), rendered in the background once. */
    private CompletableFuture<Image> preview(String path) {
        CompletableFuture<Image> f = previews.get(path);
        if (f != null) {
            return f;
        }
        f = CompletableFuture.supplyAsync(() -> {
            try {
                return EditPipeline.renderFinal(media(Path.of(path)), PREVIEW_SIZE);
            } catch (IOException | RuntimeException ex) {
                LOG.log(Level.WARNING, "Cannot render " + path, ex);
                return null;
            }
        }, renderExecutor);
        previews.put(path, f);
        f.thenAccept(img -> Platform.runLater(() -> canvas.setPreview(path, img)));
        return f;
    }

    // ---------------------------------------------------------------- model and toolbar

    private void setModel(CollageModel m, boolean saved) {
        canvas.setModel(m);
        m.items.stream().filter(it -> it.path != null).forEach(it -> preview(it.path));
        updatingUi = true;
        formatCombo.setValue(m.format);
        landscapeToggle.setSelected(m.landscape);
        gapSpinner.getValueFactory().setValue((int) Math.round(m.gapMm));
        frameCombo.setValue(m.frame);
        overlayCombo.setValue(m.overlay);
        updatingUi = false;
        dirty = false;
        updateName();
        updateButtons();
    }

    private CollageModel model() {
        return canvas.getModel();
    }

    /** A setting that changes the area of the photos: arranged collages are arranged again. */
    private void layoutChanged(java.util.function.Consumer<CollageModel> change) {
        if (updatingUi) {
            return;
        }
        CollageModel m = model();
        change.accept(m);
        if (m.arranged && (!m.items.isEmpty() || m.template != null)) {
            arrange(new ArrayList<>(m.items));
        }
        canvas.refresh();
        markDirty();
    }

    private void modelChanged(java.util.function.Consumer<CollageModel> change) {
        if (updatingUi) {
            return;
        }
        change.accept(model());
        canvas.refresh();
        markDirty();
    }

    private void markDirty() {
        dirty = true;
        updateName();
        updateButtons();
    }

    private void updateName() {
        String name = model().name == null ? I18n.t("compositionView.unnamed") : model().name;
        nameLabel.setText(dirty ? name + " *" : name);
    }

    private void updateButtons() {
        CollageModel m = model();
        boolean empty = m.items.isEmpty() && m.titles.isEmpty();
        removeButton.setDisable(!canvas.hasSelection());
        exportButton.setDisable(empty);
        saveButton.setDisable(empty && m.name == null);
    }

    /** Neu, the saved collages, delete. */
    private void fillCollagesMenu() {
        collagesButton.getItems().clear();
        MenuItem neu = new MenuItem(I18n.t("compositionView.new"), new FontIcon("ti-file"));
        neu.setOnAction(e -> {
            if (confirmDiscard()) {
                CollageModel m = new CollageModel();
                // keep the chosen size and look for the next collage
                m.format = model().format;
                m.landscape = model().landscape;
                m.pattern = model().pattern;
                m.frame = model().frame;
                setModel(m, false);
            }
        });
        MenuItem delete = new MenuItem(I18n.t("compositionView.delete"), new FontIcon("ti-trash"));
        delete.setDisable(model().name == null);
        delete.setOnAction(e -> deleteCurrent());
        collagesButton.getItems().addAll(neu, delete);
        List<CollageModel> saved = CollageStore.list();
        if (!saved.isEmpty()) {
            collagesButton.getItems().add(new SeparatorMenuItem());
        }
        for (CollageModel s : saved) {
            MenuItem mi = new MenuItem(s.name + "  (" + s.format + ", " + s.items.size() + ")");
            if (s.id.equals(model().id)) {
                mi.setGraphic(new FontIcon("fa-check"));
            }
            mi.setOnAction(e -> {
                if (!s.id.equals(model().id) && confirmDiscard()) {
                    setModel(s, true);
                }
            });
            collagesButton.getItems().add(mi);
        }
    }

    private boolean confirmDiscard() {
        CollageModel m = model();
        if (!dirty || (m.items.isEmpty() && m.titles.isEmpty())) {
            return true;
        }
        return confirm(I18n.t("compositionView.discardChanges"));
    }

    private void deleteCurrent() {
        CollageModel m = model();
        if (m.name == null || !confirm(I18n.t("compositionView.deleteConfirm", m.name))) {
            return;
        }
        try {
            CollageStore.delete(m.id);
            setModel(new CollageModel(), false);
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot delete the collage", ex);
            inform(I18n.t("compositionView.deleteFailed", ex.getMessage()));
        }
    }

    @FXML
    private void saveAction() {
        CollageModel m = model();
        if (m.name == null) {
            TextInputDialog d = new TextInputDialog(I18n.t("compositionView.defaultName"));
            style(d);
            d.setTitle(I18n.t("compositionView.save"));
            d.setHeaderText(I18n.t("compositionView.nameQuestion"));
            Optional<String> name = d.showAndWait().map(String::trim).filter(s -> !s.isEmpty());
            if (name.isEmpty()) {
                return;
            }
            m.name = name.get();
        }
        try {
            CollageStore.save(m);
            dirty = false;
            updateName();
            updateButtons();
            status(I18n.t("compositionView.saved", m.name));
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot save the collage", ex);
            inform(I18n.t("compositionView.saveFailed", ex.getMessage()));
        }
    }

    @FXML
    private void removeAction() {
        canvas.removeSelected();
    }

    // ---------------------------------------------------------------- arrange

    @FXML
    private void arrangeAction() {
        CollageModel m = model();
        List<Item> placed = m.items.stream().filter(it -> it.path != null).toList();
        List<Item> marked = canvas.selectedItems().stream().filter(it -> it.path != null).toList();
        Dialog<ButtonType> d = new Dialog<>();
        style(d);
        d.setGraphic(new FontIcon("ti-layout:30"));
        d.setResizable(true);
        d.getDialogPane().getStylesheets().add(getClass().getResource("/org/photoslide/css/MainView.css").toExternalForm());
        Optional<LayoutChooser.Choice> choice = LayoutChooser.show(d, m, placed.size(), marked.size());
        if (choice.isEmpty()) {
            return;
        }
        LayoutChooser.Choice c = choice.get();
        List<Item> use = new ArrayList<>(c.all() ? placed : marked);
        if (c.template() != null) {
            m.template = c.template().id();
        } else {
            if (use.isEmpty()) {
                inform(I18n.t("compositionView.noPhotos"));
                return;
            }
            m.template = null;
            m.pattern = c.pattern();
        }
        arrange(use);
    }

    /** Places the given photos (the others are taken off the paper) once their shapes are known. */
    private void arrange(List<Item> use) {
        CollageModel m = model();
        m.items.retainAll(use);
        List<CompletableFuture<Image>> wait = use.stream().filter(it -> it.path != null).map(it -> preview(it.path)).toList();
        Runnable place = () -> {
            List<Double> aspects = new ArrayList<>();
            for (Item it : m.items) {
                Image img = it.path == null ? null : canvas.preview(it.path);
                aspects.add(img != null && img.getWidth() > 0 ? img.getWidth() / img.getHeight() : 1.5);
            }
            CollageLayouts.arrange(m, aspects);
            canvas.refresh();
            markDirty();
        };
        if (wait.stream().allMatch(CompletableFuture::isDone)) {
            place.run();
        } else {
            status(I18n.t("compositionView.waitingForPhotos"));
            CompletableFuture.allOf(wait.toArray(CompletableFuture[]::new))
                    .whenComplete((v, ex) -> Platform.runLater(() -> {
                        status("");
                        if (m == model()) {
                            place.run();
                        }
                    }));
        }
    }

    // ---------------------------------------------------------------- titles

    @FXML
    private void addTitleAction() {
        Title t = new Title();
        t.text = model().name != null ? model().name : "";
        if (editTitle(t, true)) {
            canvas.addTitle(t);
        }
    }

    /** The dialog of a title; true if it was confirmed. */
    private boolean editTitle(Title t, boolean isNew) {
        Dialog<ButtonType> d = new Dialog<>();
        style(d);
        d.setTitle(I18n.t(isNew ? "compositionView.addTitle" : "compositionView.editTitle"));
        d.setHeaderText(null);
        d.setGraphic(new FontIcon("ti-text:30"));
        TextField text = new TextField(t.text);
        text.setPrefColumnCount(28);
        ComboBox<String> font = new ComboBox<>(FXCollections.observableArrayList(Font.getFamilies()));
        font.setValue(t.fontFamily);
        font.setEditable(false);
        double heightPt = Math.min(model().widthCm(), model().heightCm()) / 2.54 * 72;
        Spinner<Integer> size = new Spinner<>(4, 400, (int) Math.round(t.size * heightPt));
        size.setEditable(true);
        ColorPicker color = new ColorPicker(parseColor(t.color));
        CheckBox bold = new CheckBox(I18n.t("compositionView.bold"));
        bold.setSelected(t.bold);
        CheckBox shadow = new CheckBox(I18n.t("compositionView.shadow"));
        shadow.setSelected(t.shadow);
        CheckBox vertical = new CheckBox(I18n.t("compositionView.vertical"));
        vertical.setSelected(t.vertical);
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, new Label(I18n.t("compositionView.titleText")), text);
        g.addRow(1, new Label(I18n.t("compositionView.font")), font);
        g.addRow(2, new Label(I18n.t("compositionView.fontSize")), size);
        g.addRow(3, new Label(I18n.t("compositionView.color")), color);
        g.addRow(4, new Label(""), bold);
        g.addRow(5, new Label(""), shadow);
        g.addRow(6, new Label(""), vertical);
        d.getDialogPane().setContent(g);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ButtonType.OK).disableProperty().bind(text.textProperty().isEmpty());
        Platform.runLater(text::requestFocus);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return false;
        }
        t.text = text.getText();
        t.fontFamily = font.getValue();
        t.size = size.getValue() / heightPt;
        t.color = toWeb(color.getValue());
        t.bold = bold.isSelected();
        t.shadow = shadow.isSelected();
        t.vertical = vertical.isSelected();
        return true;
    }

    private static Color parseColor(String s) {
        try {
            return Color.web(s);
        } catch (IllegalArgumentException | NullPointerException ex) {
            return Color.WHITE;
        }
    }

    private static String toWeb(Color c) {
        return String.format("#%02x%02x%02x", (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255));
    }

    // ---------------------------------------------------------------- print and export

    /** The photos of the collage rendered for an output of w x h pixels (path -> image). */
    private Map<String, Image> renderPhotos(CollageModel m, double w, double h, java.util.function.DoubleConsumer progress) throws IOException {
        Map<String, Double> need = new HashMap<>();
        for (Item it : m.items) {
            if (it.path == null) {
                continue;
            }
            double px = Math.max(it.w * w, it.h * h);
            need.merge(it.path, px, Math::max);
        }
        Map<String, Image> result = new HashMap<>();
        int i = 0;
        for (Map.Entry<String, Double> e : need.entrySet()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new IOException("cancelled");
            }
            int px = (int) Math.min(MAX_PHOTO_SIZE, Math.ceil(e.getValue() * 1.05));
            try {
                result.put(e.getKey(), EditPipeline.renderFinal(media(Path.of(e.getKey())), Math.max(64, px)));
            } catch (IOException | RuntimeException ex) {
                LOG.log(Level.WARNING, "Cannot render " + e.getKey(), ex);
            }
            progress.accept((double) ++i / need.size());
        }
        return result;
    }

    @Override
    public boolean print() {
        CollageModel m = CollageStore.copy(model());
        if (m.items.isEmpty() && m.titles.isEmpty()) {
            inform(I18n.t("compositionView.nothingToPrint"));
            return true;
        }
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            inform(I18n.t("print.failed"));
            return true;
        }
        Printer printer = job.getPrinter();
        Paper paper = matchingPaper(printer, m);
        PageLayout layout = printer.createPageLayout(paper,
                m.landscape ? PageOrientation.LANDSCAPE : PageOrientation.PORTRAIT, Printer.MarginType.HARDWARE_MINIMUM);
        job.getJobSettings().setPageLayout(layout);
        job.getJobSettings().setJobName(m.name == null ? I18n.t("compositionView.unnamed") : m.name);
        if (!job.showPrintDialog(rootPane.getScene().getWindow())) {
            job.cancelJob();
            return true;
        }
        final PageLayout pl = job.getJobSettings().getPageLayout();
        // the collage as large as it fits on the printable area, in points
        double a = m.aspect();
        double w = Math.min(pl.getPrintableWidth(), pl.getPrintableHeight() * a);
        double h = w / a;
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                updateMessage(I18n.t("compositionView.preparing"));
                double px = PRINT_PPI / 72.0;
                Map<String, Image> imgs = renderPhotos(m, w * px, h * px, f -> updateProgress(f, 1));
                Group page = CollageRenderer.buildPaper(m, w, h, imgs::get);
                page.setLayoutX((pl.getPrintableWidth() - w) / 2);
                page.setLayoutY((pl.getPrintableHeight() - h) / 2);
                Group root = new Group(page);
                updateMessage(I18n.t("print.creating"));
                if (!job.printPage(pl, root)) {
                    return false;
                }
                return job.endJob();
            }
        };
        runWithStatus(task, ok -> status(ok ? I18n.t("print.finished") : I18n.t("print.failed")), () -> job.cancelJob());
        return true;
    }

    /** The paper of the printer that has the size of the collage, otherwise its default. */
    private static Paper matchingPaper(Printer printer, CollageModel m) {
        double w = m.format.widthCm(false) / 2.54 * 72;
        double h = m.format.heightCm(false) / 2.54 * 72;
        for (Paper p : printer.getPrinterAttributes().getSupportedPapers()) {
            double pw = Math.min(p.getWidth(), p.getHeight()), ph = Math.max(p.getWidth(), p.getHeight());
            if (Math.abs(pw - w) < 6 && Math.abs(ph - h) < 6) {
                return p;
            }
        }
        return printer.getPrinterAttributes().getDefaultPaper();
    }

    @Override
    public boolean export() {
        exportAction();
        return true;
    }

    @FXML
    private void exportAction() {
        CollageModel m = CollageStore.copy(model());
        if (m.items.isEmpty() && m.titles.isEmpty()) {
            inform(I18n.t("compositionView.nothingToExport"));
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle(I18n.t("compositionView.exportJpg"));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("JPEG", "*.jpg", "*.jpeg"));
        File pictures = new File(System.getProperty("user.home"), "Pictures");
        fc.setInitialDirectory(pictures.isDirectory() ? pictures : new File(System.getProperty("user.home")));
        String base = (m.name == null ? I18n.t("compositionView.defaultName") : m.name).replaceAll("[\\\\/:*?\"<>|]", "_");
        fc.setInitialFileName(base + ".jpg");
        File chosen = fc.showSaveDialog(rootPane.getScene().getWindow());
        if (chosen == null) {
            return;
        }
        final File out = chosen.getName().toLowerCase().matches(".*\\.jpe?g") ? chosen : new File(chosen.getPath() + ".jpg");
        int ppi = m.format.exportPpi();
        int w = (int) Math.round(m.widthCm() / 2.54 * ppi);
        int h = (int) Math.round(m.heightCm() / 2.54 * ppi);
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                updateMessage(I18n.t("compositionView.preparing"));
                Map<String, Image> imgs = renderPhotos(m, w, h, f -> updateProgress(f * 0.6, 1));
                BufferedImage img = JpegExport.newImage(w, h);
                int[] pixels = JpegExport.pixels(img);
                updateMessage(I18n.t("compositionView.exporting"));
                // the snapshots on the JavaFX thread
                FutureTask<Void> snap = new FutureTask<>(() -> {
                    Group paper = CollageRenderer.buildPaper(m, w, h, imgs::get);
                    CollageRenderer.snapshot(paper, w, h, pixels, null);
                    return null;
                });
                Platform.runLater(snap);
                snap.get();
                updateProgress(0.85, 1);
                JpegExport.write(img, out, ppi);
                updateProgress(1, 1);
                return true;
            }
        };
        runWithStatus(task, ok -> status(I18n.t("compositionView.exported", out.getName(), w, h)), null);
    }

    /** Runs a task in the background with its message in the status line. */
    private void runWithStatus(Task<Boolean> task, java.util.function.Consumer<Boolean> done, Runnable onFail) {
        Label st = mainController.getStatusLabelLeft();
        st.setVisible(true);
        st.textProperty().unbind();
        st.textProperty().bind(task.messageProperty());
        exportButton.disableProperty().unbind();
        task.setOnSucceeded(e -> {
            st.textProperty().unbind();
            done.accept(Boolean.TRUE.equals(task.getValue()));
            updateButtons();
        });
        task.setOnFailed(e -> {
            st.textProperty().unbind();
            LOG.log(Level.SEVERE, "Collage output failed", task.getException());
            if (onFail != null) {
                onFail.run();
            }
            status("");
            updateButtons();
            inform(I18n.t("compositionView.outputFailed", String.valueOf(task.getException().getMessage())));
        });
        exportButton.setDisable(true);
        mainController.getTaskProgressView().getTasks().add(task);
        renderExecutor.submit(task);
    }

    // ---------------------------------------------------------------- dialogs

    private void status(String text) {
        Label st = mainController.getStatusLabelLeft();
        st.textProperty().unbind();
        st.setVisible(true);
        st.setText(text);
    }

    private void style(Dialog<?> d) {
        d.getDialogPane().getStylesheets().add(
                getClass().getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        Stage stage = (Stage) d.getDialogPane().getScene().getWindow();
        stage.getIcons().add(new Image(getClass().getResourceAsStream("/org/photoslide/img/Installericon.png")));
        if (rootPane.getScene() != null) {
            Stage owner = (Stage) rootPane.getScene().getWindow();
            d.initOwner(owner);
            // centred once it is shown: only then its size is known (the content is set later)
            d.setOnShown(e -> centerOn(stage, owner));
        }
    }

    /** A frame in the list with a small picture of it. */
    private static final class FrameCell extends javafx.scene.control.ListCell<CollageFrame> {

        @Override
        protected void updateItem(CollageFrame f, boolean empty) {
            super.updateItem(f, empty);
            if (empty || f == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            setText(f.toString());
            double w = 36, h = 24;
            javafx.scene.shape.Rectangle paper = new javafx.scene.shape.Rectangle(w, h, Color.web("#b9c6d2"));
            javafx.scene.Group g = new javafx.scene.Group(paper);
            javafx.scene.Node frame = f.build(w, h);
            if (frame != null) {
                g.getChildren().add(frame);
            }
            g.setClip(new javafx.scene.shape.Rectangle(w, h));
            setGraphic(g);
        }
    }

    /** Places the dialog in the middle of the PhotoSlide window. */
    private static void centerOn(Stage dialog, Stage owner) {
        dialog.setX(owner.getX() + Math.max(0, (owner.getWidth() - dialog.getWidth()) / 2));
        dialog.setY(owner.getY() + Math.max(0, (owner.getHeight() - dialog.getHeight()) / 2));
    }

    private boolean confirm(String text) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.YES, ButtonType.NO);
        style(a);
        a.setHeaderText(null);
        return a.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    private void inform(String text) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, text, ButtonType.OK);
        style(a);
        a.setHeaderText(null);
        a.showAndWait();
    }
}
