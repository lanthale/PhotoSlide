package org.photoslide;

import org.photoslide.browsermetadata.MetadataResult;
import animatefx.animation.Bounce;
import org.photoslide.browsercollections.CollectionsController;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.browserlighttable.LighttableController;
import org.photoslide.browsermetadata.MetadataController;
import com.icafe4j.image.ImageIO;
import com.icafe4j.image.ImageParam;
import com.icafe4j.image.ImageType;
import com.icafe4j.image.options.JPGOptions;
import com.icafe4j.image.options.PNGOptions;
import com.icafe4j.image.options.TIFFOptions;
import com.icafe4j.image.png.Filter;
import com.icafe4j.image.tiff.TiffFieldEnum.Compression;
import com.icafe4j.image.tiff.TiffFieldEnum.PhotoMetric;
import com.icafe4j.image.writer.ImageWriter;
import de.jangassen.MenuToolkit;
import java.awt.Desktop;
import java.awt.geom.AffineTransform;
import java.awt.image.AffineTransformOp;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import javafx.animation.FadeTransition;
import javafx.animation.RotateTransition;
import javafx.application.Platform;
import javafx.beans.Observable;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.TextInputControl;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.css.PseudoClass;
import javafx.scene.Cursor;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TextArea;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Rotate;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import org.controlsfx.control.PopOver;
import org.controlsfx.control.TaskProgressView;
import org.h2.fulltext.FullText;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.bookmarksboard.BMBIcon;
import org.photoslide.composition.CompositionViewController;
import org.photoslide.map.MapViewController;
import org.photoslide.slideshow.SlideshowViewController;
import org.photoslide.bookmarksboard.BookmarkBoardController;
import org.photoslide.datamodel.FileTypes;
import org.photoslide.datamodel.MediaFileLoader;
import org.photoslide.editormedia.EditorMediaViewController;
import org.photoslide.editormetadata.EditorMetadataController;
import org.photoslide.editortools.EditorToolsController;
import org.photoslide.editpipeline.EditHistory;
import org.photoslide.editpipeline.EditPipeline;
import org.photoslide.help.HelpButton;
import org.photoslide.help.HelpTopics;
import org.photoslide.help.HelpWindow;
import org.photoslide.imageops.Styles;
import org.photoslide.imageops.ToolRegistry;
import org.photoslide.print.PrintDialog;
import org.photoslide.search.SearchToolsController;
import org.photoslide.search.SearchToolsDialog;

public class MainViewController implements Initializable {

    private ExecutorService executor;
    private ScheduledExecutorService executorParallelScheduled;
    private ExecutorService executorParallel;
    private SoftwareUpdater swUpdater;

    @FXML
    private StackPane leftPane;
    @FXML
    private StackPane middlePane;
    @FXML
    private StackPane rightPane;
    @FXML
    private StackPane contentPane;
    @FXML
    private SplitPane splitPane;
    @FXML
    private MenuButton moreModulesButton;
    @FXML
    private MenuItem mapMenuItem;
    @FXML
    private MenuItem compositionMenuItem;
    @FXML
    private MenuItem slideshowMenuItem;
    @FXML
    private AnchorPane collectionsPane;
    @FXML
    private AnchorPane lighttablePane;
    @FXML
    private AnchorPane metadataPane;
    // the editor is loaded on first use, see ensureEditorLoaded()
    private AnchorPane editorMetaDataPane;
    private AnchorPane editorMediaViewPane;
    private AnchorPane editorToolsPane;
    // what is loaded in the background right now, see loadInBackground()
    private final Set<String> loading = new HashSet<>();

    /**
     * A full-width module: its name, its FXML and the classes initialized in
     * the background before it is loaded the first time (its controller and
     * whatever has expensive static initialization).
     */
    private record ModuleSpec(String name, String fxml, List<Class<?>> classes) {
    }

    private static final ModuleSpec MAP_MODULE = new ModuleSpec("map", "MapView.fxml",
            // the globe (JOGL/WorldWind) is loaded when its tab is shown the first time
            List.of(MapViewController.class, org.photoslide.map.Map2DPane.class,
                    org.photoslide.map.PhotoMapLayer.class, com.gluonhq.maps.MapView.class));
    private static final ModuleSpec COMPOSITION_MODULE = new ModuleSpec("compositions", "CompositionView.fxml",
            List.of(CompositionViewController.class, org.photoslide.composition.CollageLayouts.class,
                    org.photoslide.composition.CollageRenderer.class, org.controlsfx.control.GridView.class));
    private static final ModuleSpec SLIDESHOW_MODULE = new ModuleSpec("slideshow", "SlideshowView.fxml",
            List.of(SlideshowViewController.class, org.photoslide.slideshow.SlideshowPlayer.class,
                    org.photoslide.slideshow.SlideshowStore.class, org.controlsfx.control.GridView.class,
                    javafx.scene.media.MediaPlayer.class));

    // full-width modules by FXML name, loaded on first use
    private final Map<String, Node> moduleViews = new HashMap<>();
    private final Map<String, ViewModule> moduleControllers = new HashMap<>();
    private MediaFileLoader wipeLoader;
    // the module chosen last (null = browser/editor): shown when its loading finishes
    private ModuleSpec requestedModule;
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    @FXML
    private StackPane progressPane;
    @FXML
    private ProgressBar progressbar;
    @FXML
    private Label progressbarLabel;

    @FXML
    private ToggleButton browseButton;
    @FXML
    private ToggleButton editButton;
    @FXML
    private Label statusLabelLeft;
    @FXML
    private Label statusLabelRight;
    private ToggleGroup group;
    @FXML
    private Font x3;
    @FXML
    private MenuBar menuBar;
    @FXML
    private MenuItem preferencesMenu;
    @FXML
    private MenuItem quitMenu;
    @FXML
    private MenuItem aboutMenu;
    @FXML
    private Menu editMenu;
    @FXML
    private MenuItem undoMenu;
    @FXML
    private MenuItem redoMenu;
    @FXML
    private MenuItem rotateMenuLeft;
    @FXML
    private MenuItem rotateMenuRight;
    @FXML
    private MenuItem cropMenu;
    @FXML
    private MenuItem rateMenu;
    @FXML
    private MenuItem deleteMenu;
    @FXML
    private MenuItem copyMediaMenu;
    @FXML
    private MenuItem pasteMediaMenu;
    @FXML
    private MenuItem stackMenu;
    @FXML
    private MenuItem unstackMenu;
    @FXML
    private MenuItem openMenu;
    @FXML
    private MenuItem bookmarkMenu;
    @FXML
    private Menu windowMenu;
    private Image dialogIcon;
    @FXML
    private Button searchButton;
    @FXML
    private Button bookmarksBoardButton;
    private SearchToolsDialog searchDialog;
    private PrintDialog printDialog;
    private Properties bookmarks;
    private BMBIcon bmbIcon;
    @FXML
    private Button showProcessButton;
    @FXML
    private FontIcon processListIcon;
    private TaskProgressView taskProgressView;
    private PopOver taskPopOver;
    private final Paint activityColor = Paint.valueOf("#c5c5c5");

    @FXML
    private CollectionsController collectionsPaneController;
    @FXML
    private LighttableController lighttablePaneController;
    /** Share menu: email now; online photo print services can be added as further items. */
    @FXML
    private MenuButton shareButton;

    @FXML
    private MenuItem revealMenu;

    /** Media file > Show in Finder / Explorer: the marked photos in their folder. */
    @FXML
    private void revealMenuAction(ActionEvent event) {
        lighttablePaneController.revealMarked(shareButton);
    }

    /** Share > Email: the marked photos of the lighttable (LightZone's "Send"). */
    @FXML
    private void shareMailAction(ActionEvent event) {
        lighttablePaneController.mailMarked(shareButton);
    }

    /** Only for the slideshow module, see markActiveModule. */
    @FXML
    private MenuItem shareMovieItem;
    @FXML
    private Button exportButton;

    /** Share > Movie: the slideshow as an MP4 file. */
    @FXML
    private void shareMovieAction(ActionEvent event) {
        activeModuleHandles(ViewModule::export);
    }
    @FXML
    private MetadataController metadataPaneController;
    private EditorMetadataController editorMetaDataPaneController;
    private EditorMediaViewController editorMediaViewPaneController;
    private EditorToolsController editorToolsPaneController;
    @FXML
    private BookmarkBoardController bookmarksController;
    @FXML
    private SearchToolsController searchtools;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        // the file manager by its name on this system
        String osName = System.getProperty("os.name", "").toLowerCase();
        revealMenu.setText(I18n.t(osName.contains("mac") ? "mainView.revealFinder"
                : osName.contains("win") ? "mainView.revealExplorer" : "mainView.revealFolder"));
        executor = Executors.newSingleThreadExecutor();
        executorParallelScheduled = Executors.newSingleThreadScheduledExecutor(new ThreadFactoryBuilder().setNamePrefix("mainviewControllerParallelScheduled").build());
        executorParallel = Executors.newCachedThreadPool(new ThreadFactoryBuilder().setNamePrefix("mainviewControllerParallel").build());
        taskProgressView = new TaskProgressView();
        taskPopOver = new PopOver();
        taskPopOver.setAnimated(true);
        taskPopOver.setArrowLocation(PopOver.ArrowLocation.BOTTOM_LEFT);
        taskPopOver.setDetachable(false);
        taskPopOver.setTitle(I18n.t("main.taskmanager"));
        taskPopOver.setHeaderAlwaysVisible(true);
        taskPopOver.setFadeInDuration(new Duration(100));
        taskPopOver.setContentNode(taskProgressView);
        taskProgressView.getTasks().addListener((Observable taskChange) -> {
            if (!taskProgressView.getTasks().isEmpty()) {
                processListIcon.setIconColor(Paint.valueOf("lightgreen"));
            } else {
                processListIcon.setIconColor(activityColor);
            }
        });
        processListIcon.iconColorProperty().addListener((o) -> {
            if (!taskProgressView.getTasks().isEmpty()) {
                processListIcon.setIconColor(Paint.valueOf("lightgreen"));
            } else {
                processListIcon.setIconColor(activityColor);
            }
        });
        taskProgressView.setPrefSize(300, 200);
        taskProgressView.getStylesheets().add(getClass().getResource("/org/photoslide/css/TaskProgress.css").toExternalForm());
        // after the start, so it does not slow down loading the first folder
        org.photoslide.faces.FaceService.get().setDownloadStarter(() -> Platform.runLater(this::downloadFaceModels));
        executorParallelScheduled.schedule(() -> Platform.runLater(this::downloadFaceModels), 20, TimeUnit.SECONDS);
        String OS = System.getProperty("os.name").toUpperCase();
        if (OS.contains("MAC")) {
            Platform.runLater(() -> {
                MenuToolkit tk = MenuToolkit.toolkit(Locale.getDefault());
                tk.setForceQuitOnCmdQ(true);
                Menu createDefaultApplicationMenu = tk.createDefaultApplicationMenu("PhotoSlide");
                tk.setApplicationMenu(createDefaultApplicationMenu);
                menuBar.getMenus().get(4).getItems().remove(aboutMenu);
                createDefaultApplicationMenu.getItems().set(0, aboutMenu);
                createDefaultApplicationMenu.getItems().add(1, new SeparatorMenuItem());
                menuBar.getMenus().get(1).getItems().remove(preferencesMenu);
                createDefaultApplicationMenu.getItems().add(2, preferencesMenu);
                createDefaultApplicationMenu.getItems().add(3, new SeparatorMenuItem());
                menuBar.getMenus().get(0).getItems().remove(quitMenu);
                createDefaultApplicationMenu.getItems().set(createDefaultApplicationMenu.getItems().size() - 1, quitMenu);
                windowMenu.getItems().add(new SeparatorMenuItem());
                windowMenu.getItems().add(tk.createMinimizeMenuItem());
                windowMenu.getItems().add(tk.createZoomMenuItem());
                windowMenu.getItems().add(tk.createCycleWindowsItem());
                windowMenu.getItems().add(new SeparatorMenuItem());
                windowMenu.getItems().add(tk.createBringAllToFrontItem());
                windowMenu.getItems().add(new SeparatorMenuItem());
                menuBar.useSystemMenuBarProperty().set(true);
            });
        }
        group = new ToggleGroup();
        browseButton.setToggleGroup(group);
        editButton.setToggleGroup(group);
        browseButton.setSelected(true);
        // a click on the selected Browse/Edit button keeps it selected (and does nothing)
        for (ToggleButton b : List.of(browseButton, editButton)) {
            b.addEventFilter(MouseEvent.MOUSE_PRESSED, m -> {
                if (b.isSelected()) {
                    m.consume();
                }
            });
        }
        // same for the keyboard; only a full-width module moves the selection to "..."
        group.selectedToggleProperty().addListener((o, old, now) -> {
            if (now == null && old != null && requestedModule == null) {
                old.setSelected(true);
            }
        });
        collectionsPaneController.injectMainController(this);
        lighttablePaneController.injectMainController(this);
        metadataPaneController.injectMainController(this);
        metadataPaneController.injectLightController(lighttablePaneController);
        collectionsPaneController.injectLighttableController(lighttablePaneController);
        lighttablePaneController.injectMetaDataController(metadataPaneController);
        statusLabelLeft.setVisible(false);
        statusLabelRight.setVisible(false);
        progressPane.setVisible(false);
        handleMenuDisable(true);
        dialogIcon = new Image(getClass().getResourceAsStream("/org/photoslide/img/Installericon.png"));
        swUpdater = new SoftwareUpdater(executorParallel, this);
        bmbIcon = new BMBIcon((FontIcon) bookmarksBoardButton.getGraphic());
        bookmarksBoardButton.setGraphic(bmbIcon);
        readBookmarksFile();
        browseButton.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null && browseButton != null) {
                swUpdater.checkForSoftwareUpdates();
            }
        });
    }

    /** Loads the FXML (hidden) on top of the target pane. */
    private FXMLLoader loadInto(StackPane target, String fxml) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/org/photoslide/fxml/" + fxml), I18n.bundle());
        Parent view = loader.load();
        view.setVisible(false);
        target.getChildren().add(view);
        return loader;
    }

    private boolean isEditorShowing() {
        return editorMediaViewPane != null && editorMediaViewPane.isVisible();
    }

    /** The editor panes are loaded when the editor is opened the first time. */
    private boolean ensureEditorLoaded() {
        if (editorMediaViewPane != null) {
            return true;
        }
        try {
            FXMLLoader metaLoader = loadInto(leftPane, "EditorMetaData.fxml");
            editorMetaDataPane = metaLoader.getRoot();
            FXMLLoader mediaLoader = loadInto(middlePane, "EditorMediaView.fxml");
            editorMediaViewPane = mediaLoader.getRoot();
            FXMLLoader toolsLoader = loadInto(rightPane, "EditorTools.fxml");
            editorToolsPane = toolsLoader.getRoot();
            // the sizes the fx:include in MainView.fxml used to set
            editorMetaDataPane.setMinWidth(50);
            editorMetaDataPane.setMaxWidth(Double.MAX_VALUE);
            editorMediaViewPane.setMinWidth(800);
            editorMediaViewPane.setPrefWidth(850);
            editorMediaViewPane.setMaxWidth(Double.MAX_VALUE);
            editorToolsPane.setMinWidth(50);
            editorMetaDataPaneController = metaLoader.getController();
            editorMediaViewPaneController = mediaLoader.getController();
            editorToolsPaneController = toolsLoader.getController();
            editorMetaDataPaneController.injectMetaDataController(metadataPaneController);
            editorMediaViewPaneController.injectMainController(this);
            editorMediaViewPaneController.injectLightController(lighttablePaneController);
            editorMediaViewPaneController.injectEditorMetaDataController(editorMetaDataPaneController);
            editorMediaViewPaneController.injectEditorToolsController(editorToolsPaneController);
            return true;
        } catch (IOException ex) {
            Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, "Cannot load the editor", ex);
            leftPane.getChildren().remove(editorMetaDataPane);
            middlePane.getChildren().remove(editorMediaViewPane);
            rightPane.getChildren().remove(editorToolsPane);
            editorMetaDataPane = null;
            editorMediaViewPane = null;
            editorToolsPane = null;
            return false;
        }
    }

    /**
     * First use of a module or the editor: the classes are initialized in the
     * background, so the UI does not hang (wait cursor and status text
     * meanwhile); then whenReady loads the FXMLs on the JavaFX thread.
     */
    private void loadInBackground(String name, List<Class<?>> classes, Runnable whenReady) {
        if (!loading.add(name)) {
            return;
        }
        Scene scene = browseButton.getScene();
        scene.setCursor(Cursor.WAIT);
        String loadingText = I18n.t("main.loadingModule", name);
        statusLabelLeft.textProperty().unbind();
        statusLabelLeft.setText(loadingText);
        statusLabelLeft.setVisible(true);
        Thread.ofVirtual().start(() -> {
            initializeClasses(classes);
            Platform.runLater(() -> {
                loading.remove(name);
                if (loading.isEmpty()) {
                    scene.setCursor(Cursor.DEFAULT);
                }
                if (loadingText.equals(statusLabelLeft.getText())) {
                    statusLabelLeft.setVisible(false);
                }
                whenReady.run();
            });
        });
    }

    private static void initializeClasses(List<Class<?>> classes) {
        ClassLoader cl = MainViewController.class.getClassLoader();
        for (Class<?> c : classes) {
            try {
                Class.forName(c.getName(), true, cl);
            } catch (ClassNotFoundException | LinkageError ex) {
                Logger.getLogger(MainViewController.class.getName()).log(Level.WARNING, "Cannot initialize " + c.getName(), ex);
            }
        }
    }

    /** Shows a full-width module instead of the browser/editor panes, loading it on first use. */
    private void showModule(ModuleSpec spec) {
        requestedModule = spec;
        // the "..." button stands for the module: it is the selected one now
        group.selectToggle(null);
        moreModulesButton.pseudoClassStateChanged(SELECTED, true);
        markActiveModule(spec);
        if (moduleViews.containsKey(spec.fxml())) {
            displayModule(spec);
            return;
        }
        loadInBackground(spec.name(), spec.classes(), () -> {
            if (!moduleViews.containsKey(spec.fxml()) && !loadModule(spec)) {
                if (requestedModule == spec) {
                    // stay in the browser/editor that is still shown
                    hideModules();
                    (isEditorShowing() ? editButton : browseButton).setSelected(true);
                }
                return;
            }
            // not when another view was chosen meanwhile
            if (requestedModule == spec) {
                displayModule(spec);
            }
        });
    }

    private boolean loadModule(ModuleSpec spec) {
        try {
            FXMLLoader loader = loadInto(contentPane, spec.fxml());
            ViewModule module = loader.getController();
            module.injectMainController(this);
            moduleViews.put(spec.fxml(), loader.getRoot());
            moduleControllers.put(spec.fxml(), module);
            return true;
        } catch (IOException ex) {
            Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, "Cannot load " + spec.fxml(), ex);
            return false;
        }
    }

    private void displayModule(ModuleSpec spec) {
        Node shown = moduleViews.get(spec.fxml());
        hideModuleViews(shown);
        splitPane.setVisible(false);
        shown.setOpacity(0);
        shown.setVisible(true);
        moduleControllers.get(spec.fxml()).activate();
        FadeTransition ft = new FadeTransition(Duration.millis(250), shown);
        ft.setFromValue(0.0);
        ft.setToValue(1.0);
        ft.play();
    }

    /**
     * An orange check mark at the menu item of the active module (null =
     * none), and the buttons that depend on it: a slideshow is exported as a
     * movie with the share menu, not with the export button.
     */
    private void markActiveModule(ModuleSpec active) {
        Map<ModuleSpec, MenuItem> items = Map.of(MAP_MODULE, mapMenuItem,
                COMPOSITION_MODULE, compositionMenuItem, SLIDESHOW_MODULE, slideshowMenuItem);
        items.forEach((spec, item) -> {
            if (spec == active) {
                FontIcon check = new FontIcon("fa-check");
                check.setIconColor(Paint.valueOf("orange"));
                check.setIconSize(20);
                item.setGraphic(check);
            } else {
                item.setGraphic(null);
            }
        });
        exportButton.setDisable(active == SLIDESHOW_MODULE);
        shareMovieItem.setDisable(active != SLIDESHOW_MODULE);
    }

    /** Back from a full-width module to the browser/editor panes. */
    private void hideModules() {
        requestedModule = null;
        moreModulesButton.pseudoClassStateChanged(SELECTED, false);
        markActiveModule(null);
        hideModuleViews(null);
        splitPane.setVisible(true);
    }

    /** Hides the shown module, if it is not the one to keep, and unloads it if it wants that. */
    private void hideModuleViews(Node keep) {
        for (String fxml : List.copyOf(moduleViews.keySet())) {
            Node view = moduleViews.get(fxml);
            if (view == keep || !view.isVisible()) {
                continue;
            }
            view.setVisible(false);
            ViewModule module = moduleControllers.get(fxml);
            safe("leaving " + fxml, module::deactivate);
            if (module.unloadOnLeave()) {
                safe("module " + fxml, module::shutdown);
                contentPane.getChildren().remove(view);
                moduleViews.remove(fxml);
                moduleControllers.remove(fxml);
            }
        }
    }

    /** A full-width module is shown and takes the action itself (print, export). */
    private boolean activeModuleHandles(java.util.function.Predicate<ViewModule> action) {
        if (requestedModule == null) {
            return false;
        }
        ViewModule module = moduleControllers.get(requestedModule.fxml());
        return module != null && moduleViews.get(requestedModule.fxml()).isVisible() && action.test(module);
    }

    @FXML
    private void mapMenuAction(ActionEvent event) {
        showModule(MAP_MODULE);
    }

    @FXML
    private void compositionMenuAction(ActionEvent event) {
        showModule(COMPOSITION_MODULE);
    }

    @FXML
    private void slideshowMenuAction(ActionEvent event) {
        showModule(SLIDESHOW_MODULE);
    }

    public void handleMenuDisable(boolean disabled) {
        Platform.runLater(() -> {
            rotateMenuLeft.setDisable(disabled);
            rotateMenuRight.setDisable(disabled);
            cropMenu.setDisable(disabled);
            rateMenu.setDisable(disabled);
            deleteMenu.setDisable(disabled);
            copyMediaMenu.setDisable(disabled);
            bookmarkMenu.setDisable(disabled);
            pasteMediaMenu.setDisable(!Clipboard.getSystemClipboard().hasFiles());
        });
    }

    public StackPane getProgressPane() {
        return progressPane;
    }

    public ProgressBar getProgressbar() {
        return progressbar;
    }

    public Label getProgressbarLabel() {
        return progressbarLabel;
    }

    public Label getStatusLabelLeft() {
        return statusLabelLeft;
    }

    public Label getStatusLabelRight() {
        return statusLabelRight;
    }

    public void Shutdown() {
        // each part on its own: an exception must not leave the remaining
        // thread pools running, they would keep the JVM alive
        if (searchtools != null) {
            safe("searchtools", searchtools::shutdown);
        }
        if (searchDialog != null) {
            safe("searchDialog", () -> {
                searchDialog.getController().shutdown();
                searchDialog.setResult(ButtonType.CANCEL);
            });
        }
        if (printDialog != null) {
            safe("printDialog", () -> printDialog.getController().shutdown());
        }
        if (bookmarksController != null) {
            safe("bookmarks", bookmarksController::shutdown);
        }
        if (swUpdater != null) {
            safe("swUpdater", swUpdater::Shutdown);
        }
        safe("collections", collectionsPaneController::Shutdown);
        safe("lighttable", lighttablePaneController::Shutdown);
        safe("metadata", metadataPaneController::Shutdown);
        if (editorToolsPaneController != null) {
            safe("editorMetadata", editorMetaDataPaneController::shutdown);
            safe("editorMediaView", editorMediaViewPaneController::shutdown);
            safe("editorTools", editorToolsPaneController::shutdown);
        }
        moduleControllers.forEach((name, module) -> safe("module " + name, module::shutdown));
        safe("movies", org.photoslide.slideshow.SlideshowViewController::stopExports);
        safe("faces", () -> org.photoslide.faces.FaceService.get().shutdown());
        if (wipeLoader != null) {
            safe("wipeLoader", wipeLoader::shutdown);
        }
        executor.shutdownNow();
        executorParallel.shutdownNow();
        executorParallelScheduled.shutdownNow();
    }

    private static void safe(String part, Runnable shutdown) {
        try {
            shutdown.run();
        } catch (RuntimeException ex) {
            Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, "Shutdown of " + part + " failed", ex);
        }
    }

    @FXML
    private void exportAction(ActionEvent event) {
        if (activeModuleHandles(ViewModule::export)) {
            return;
        }
        if ((lighttablePaneController.getFactory() == null) || (lighttablePaneController.getFactory().getSelectedCell() == null)) {
            Alert alert = new Alert(AlertType.ERROR, I18n.t("main.selectMediaToExport"), ButtonType.OK);
            alert.getDialogPane().getStylesheets().add(
                    getClass().getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
            alert.setResizable(false);
            alert.setGraphic(new FontIcon("ti-close:30"));
            Utility.centerChildWindowOnStage((Stage) alert.getDialogPane().getScene().getWindow(), (Stage) progressPane.getScene().getWindow());
            Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
            stage.getIcons().add(dialogIcon);
            alert.showAndWait();
            return;
        }
        exportData(lighttablePaneController.getFactory().getSelectedCell().getItem().titleProperty().getValue(), collectionsPaneController.getSelectedPath().getParent().toString(), lighttablePaneController.getSortedMediaList());
    }

    public boolean exportData(String titel, String initOutDir, SortedList<MediaFile> mediaListToExport) {
        ExportDialog diag = new ExportDialog(Alert.AlertType.CONFIRMATION);
        diag.setGraphic(new FontIcon("ti-export:30"));
        diag.setTitle(I18n.t("main.exportMediaFiles"));
        diag.setHeaderText(I18n.t("main.exportMediaFiles"));

        diag.getController().setTitel(titel);
        if (initOutDir != null) {
            diag.getController().setInitOutDir(initOutDir);
        }
        HelpButton.addTo(diag.getDialogPane(), HelpTopics.EXPORT);
        diag.setResizable(false);
        Utility.centerChildWindowOnStage((Stage) diag.getDialogPane().getScene().getWindow(), (Stage) progressPane.getScene().getWindow());
        diag.getDialogPane().getScene().setFill(Paint.valueOf("rgb(80, 80, 80)"));
        Optional<ButtonType> result = diag.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            Bounce bc = new Bounce(showProcessButton);
            bc.play();
            progressPane.setVisible(true);
            progressbar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
            progressbarLabel.setText(I18n.t("main.exportingFiles"));
            statusLabelLeft.setText(I18n.t("main.exporting"));
            statusLabelLeft.setVisible(true);
            // the temporary files of the export must not show up in the collection tree:
            // the watcher ignores the output folder (only this one) until the export ended
            final Path exportDir = Path.of(diag.getController().getOutputDir());
            // read on the JavaFX thread (also remembers the choice)
            final ExportSize exportSizeChoice = diag.getController().getExportSize();
            final int exportPpi = diag.getController().getPpi();
            collectionsPaneController.pauseWatch(exportDir);
            Task<Boolean> task = new Task<>() {
                @Override
                protected Boolean call() throws Exception {
                    updateTitle(I18n.t("main.exportingMediafiles"));
                    String outputDir = diag.getController().getOutputDir();
                    List<MediaFile> exportList = new ArrayList<>();
                    if (diag.getController().getExportSelectedBox().isSelected() == true) {
                        mediaListToExport.stream().filter(c -> c.isSelected() == true).forEach((mfile) -> {
                            exportList.add(mfile);
                        });
                    } else {
                        if (diag.getController().getExportDeletedFileBox().isSelected() == false) {
                            mediaListToExport.stream().filter(c -> c.isDeleted() == false).forEach((mfile) -> {
                                exportList.add(mfile);
                            });
                        } else {
                            exportList.addAll(mediaListToExport);
                        }
                    }
                    //sort
                    if (diag.getController().getSortComboBox().getSelectionModel().getSelectedItem().equalsIgnoreCase(I18n.t("export.sort.recordTime"))) {
                        int total = exportList.size();
                        metadataPaneController.readRecordTimes(this, exportList, (n) -> {
                            updateMessage(I18n.t("main.exportReadRecordTime", n, total));
                        });
                        if (this.isCancelled()) {
                            return false;
                        }
                        exportList.sort(Comparator.comparing(MediaFile::getRecordTime));
                    }
                    //end sort
                    final ExportSize exportSize = exportSizeChoice;
                    int i = 0;
                    for (MediaFile mediaItem : exportList) {
                        if (this.isCancelled() == false) {
                            updateProgress(i + 1, exportList.size());
                            updateMessage(I18n.t("main.exportingProgress", i + 1, exportList.size()));
                            try {
                                String fileFormat = diag.getController().getFileFormat();
                                ImageType imageType = ImageType.JPG;
                                switch (fileFormat) {
                                    case "JPG":
                                        imageType = ImageType.JPG;
                                        break;
                                    case "PNG":
                                        imageType = ImageType.PNG;
                                        break;
                                    case "TIFF":
                                        imageType = ImageType.TIFF;
                                        break;
                                }
                                String outFileStr;
                                if (diag.getController().getFilename().equalsIgnoreCase("<Original>_")) {
                                    outFileStr = outputDir + File.separator + mediaItem.getName() + (i + 1) + "." + imageType.getExtension();
                                } else {
                                    outFileStr = outputDir + File.separator + diag.getController().getFilename() + (i + 1) + "." + imageType.getExtension();
                                }
                                File outFile = new File(outFileStr);
                                if (outFile.exists() == true) {
                                    if (diag.getController().getOverwriteFilesBox().isSelected()) {
                                        outFile.delete();
                                    } else {
                                        continue;
                                    }
                                }
                                Image img = EditPipeline.renderForExport(mediaItem);
                                PixelReader reader = img.getPixelReader();
                                BufferedImage fromFXImage;
                                WritableImage newImage;
                                if (mediaItem.getCropView() != null && mediaItem.getCropView().getHeight() > 0.0) {
                                    newImage = new WritableImage(reader, (int) (mediaItem.getCropView().getMinX()), (int) (mediaItem.getCropView().getMinY()), (int) (mediaItem.getCropView().getWidth()), (int) (mediaItem.getCropView().getHeight()));
                                } else {
                                    newImage = new WritableImage(reader, (int) img.getWidth(), (int) img.getHeight());
                                }
                                fromFXImage = SwingFXUtils.fromFXImage(newImage, null);
                                // rotate image in FX or swing                            
                                if (mediaItem.getRotationAngleProperty().get() != 0) {
                                    fromFXImage = getRotatedImage(fromFXImage, mediaItem.getRotationAngleProperty().get());
                                }
                                fromFXImage = exportSize.scale(fromFXImage);

                                FileOutputStream fo = new FileOutputStream(outFileStr, false);
                                ImageWriter writer = ImageIO.getWriter(imageType);
                                ImageParam.ImageParamBuilder builder = ImageParam.getBuilder();
                                switch (imageType) {
                                    case TIFF:
                                        // Set TIFF-specific options
                                        TIFFOptions tiffOptions = new TIFFOptions();
                                        tiffOptions.setApplyPredictor(true);
                                        tiffOptions.setTiffCompression(Compression.LZW);
                                        tiffOptions.setPhotoMetric(PhotoMetric.SEPARATED);
                                        tiffOptions.setWriteICCProfile(true);
                                        builder.imageOptions(tiffOptions);
                                        break;
                                    case PNG:
                                        PNGOptions pngOptions = new PNGOptions();
                                        pngOptions.setApplyAdaptiveFilter(true);
                                        pngOptions.setCompressionLevel(diag.getController().getQualityValue());
                                        pngOptions.setFilterType(Filter.NONE);
                                        builder.imageOptions(pngOptions);
                                        break;
                                    case JPG:
                                        JPGOptions jpegOptions = new JPGOptions();
                                        jpegOptions.setQuality(diag.getController().getQualityValue());
                                        jpegOptions.setColorSpace(JPGOptions.COLOR_SPACE_RGB);
                                        jpegOptions.setWriteICCProfile(true);
                                        builder.imageOptions(jpegOptions);
                                        break;
                                    default:
                                        break;
                                }
                                writer.setImageParam(builder.build());
                                writer.write(fromFXImage, fo);
                                fo.close();
                                if (diag.getController().getExportAllMetaData().isSelected()) {
                                    MetadataResult metadata = metadataPaneController.readMetadata(this, mediaItem);
                                    if (diag.getController().getReplaceTitleBox().isSelected()) {
                                        mediaItem.setTitle(diag.getController().getTitle());
                                    }
                                    if (diag.getController().getReplaceKeywordChoiceBox().isSelected()) {
                                        mediaItem.setKeywords(diag.getController().getKeywordsAsString());
                                    }
                                    if (diag.getController().getReplaceGPSCheckBox().isSelected()) {
                                        if (!diag.getController().getHeightTextField().getText().equalsIgnoreCase("")) {
                                            mediaItem.setGpsHeight(Double.parseDouble(diag.getController().getHeightTextField().getText()));
                                        }
                                        mediaItem.setGpsPositionFromDegree(diag.getController().getSelectedGPSPos());
                                        mediaItem.placeProperty().setValue(diag.getController().getFoundPlaceName());
                                    }
                                    metadataPaneController.exportCompleteMetdata(mediaItem, metadata, outFileStr, imageType.getExtension(), diag.getController().getReplaceGPSCheckBox().isSelected());
                                }
                                if (diag.getController().getExportBasicMetadataBox().isSelected()) {
                                    MetadataResult metadata = metadataPaneController.readMetadata(this, mediaItem);
                                    if (diag.getController().getReplaceTitleBox().isSelected()) {
                                        Platform.runLater(() -> {
                                            mediaItem.setTitle(diag.getController().getTitle());
                                        });
                                    }
                                    if (diag.getController().getReplaceKeywordChoiceBox().isSelected()) {
                                        Platform.runLater(() -> {
                                            mediaItem.setKeywords(diag.getController().getKeywordsAsString());
                                        });
                                    }
                                    if (!diag.getController().getHeightTextField().getText().equalsIgnoreCase("")) {
                                        mediaItem.setGpsHeight(Double.parseDouble(diag.getController().getHeightTextField().getText()));
                                    }
                                    if (diag.getController().getReplaceGPSCheckBox().isSelected()) {
                                        mediaItem.setGpsPositionFromDegree(diag.getController().getSelectedGPSPos());
                                        Platform.runLater(() -> {
                                            mediaItem.placeProperty().setValue(diag.getController().getFoundPlaceName());
                                        });
                                    }
                                    metadataPaneController.exportBasicMetadata(mediaItem, metadata, outFileStr, diag.getController().getReplaceGPSCheckBox().isSelected());
                                }
                                // last: the metadata may bring the 72 PPI of the camera along
                                ExportResolution.write(Path.of(outFileStr), imageType.getExtension(), exportPpi);
                            } catch (FileNotFoundException ex) {
                                Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, null, ex);
                            } catch (Exception ex) {
                                Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, null, ex);
                            }
                            i++;
                        }
                    }
                    return true;
                }
            };
            progressbar.progressProperty().unbind();
            progressbar.progressProperty().bind(task.progressProperty());
            progressbarLabel.textProperty().unbind();
            progressbarLabel.textProperty().bind(task.messageProperty());
            task.setOnSucceeded((t) -> {
                collectionsPaneController.resumeWatch(exportDir);
                progressbar.progressProperty().unbind();
                progressbarLabel.textProperty().unbind();
                progressPane.setVisible(false);
                statusLabelLeft.setVisible(false);
            });
            task.setOnFailed((t) -> {
                collectionsPaneController.resumeWatch(exportDir);
                //error during rotated images occuring...                
                Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, "Error during export occured!", t.getSource().getException());
                progressbar.progressProperty().unbind();
                progressbarLabel.textProperty().unbind();
                progressPane.setVisible(false);
                statusLabelLeft.setVisible(false);
                Alert errorDiag = new Alert(AlertType.ERROR, I18n.t("main.exportError"), ButtonType.OK);
                errorDiag.setContentText(I18n.t("main.exportErrorDetail", t.getSource().getException().getMessage()));
                errorDiag.setResizable(false);
                Utility.centerChildWindowOnStage((Stage) errorDiag.getDialogPane().getScene().getWindow(), (Stage) progressPane.getScene().getWindow());
                errorDiag.getDialogPane().getScene().setFill(Paint.valueOf("rgb(80, 80, 80)"));
                errorDiag.show();
            });
            task.setOnCancelled((t) -> {
                collectionsPaneController.resumeWatch(exportDir);
                progressbar.progressProperty().unbind();
                progressbarLabel.textProperty().unbind();
                progressPane.setVisible(false);
                statusLabelLeft.setVisible(false);
            });
            executor.submit(task);
            taskProgressView.getTasks().add(task);
        } else {
            Logger.getLogger(MainViewController.class.getName()).log(Level.FINE, "Export dialog cancled!");
        }
        return false;
    }

    private BufferedImage getRotatedImage(BufferedImage image, double angle) {
        final double rads = Math.toRadians(angle);
        final double sin = Math.abs(Math.sin(rads));
        final double cos = Math.abs(Math.cos(rads));
        final int w = (int) Math.floor(image.getWidth() * cos + image.getHeight() * sin);
        final int h = (int) Math.floor(image.getHeight() * cos + image.getWidth() * sin);
        final BufferedImage rotatedImage = new BufferedImage(w, h, image.getType());
        final AffineTransform at = new AffineTransform();
        at.translate(w / 2, h / 2);
        at.rotate(rads, 0, 0);
        at.translate(-image.getWidth() / 2, -image.getHeight() / 2);
        final AffineTransformOp rotateOp = new AffineTransformOp(at, AffineTransformOp.TYPE_BILINEAR);
        rotateOp.filter(image, rotatedImage);
        return rotatedImage;
    }

    @FXML
    private void preferencesMenuAction(ActionEvent event) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/org/photoslide/fxml/RawSettingsLab.fxml"), org.photoslide.I18n.bundle());
            Parent root = loader.load();
            Scene scene = new Scene(root);
            scene.getStylesheets().add(getClass().getResource("/org/photoslide/css/MainView.css").toExternalForm());
            scene.getStylesheets().add(getClass().getResource("/org/photoslide/css/RawSettingsLab.css").toExternalForm());
            Stage stage = new Stage();
            stage.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            stage.initOwner(progressPane.getScene().getWindow());
            stage.getIcons().add(dialogIcon);
            stage.setTitle(I18n.t("main.rawDecoderSettings"));
            stage.setScene(scene);
            stage.show();
        } catch (IOException ex) {
            Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    @FXML
    public void quitMenuAction(ActionEvent event) {
        App.shutdownApp();
        Platform.exit();
    }

    /** Help button and menu: the help about what is shown now. */
    @FXML
    private void helpAction(ActionEvent event) {
        showHelp(helpTopic());
    }

    @FXML
    private void helpShortcutsAction(ActionEvent event) {
        showHelp(HelpTopics.SHORTCUTS);
    }

    private void showHelp(String topic) {
        HelpWindow.show(menuBar.getScene().getWindow(), topic);
    }

    private String helpTopic() {
        ViewModule module = requestedModule == null ? null : moduleControllers.get(requestedModule.fxml());
        if (module != null) {
            return module.helpTopic();
        }
        return isEditorShowing() ? HelpTopics.EDITOR : HelpTopics.BROWSER;
    }

    /** Help menu: email with the logs to the developer. */
    @FXML
    private void mailLogsMenuAction(ActionEvent event) {
        DiagnosticsMail.sendLogs(menuBar.getScene() == null ? null : menuBar.getScene().getWindow(), null);
    }

    @FXML
    private void aboutMenuAction(ActionEvent event) {
        Utility util = new Utility();
        String appVersion = util.getAppVersion();
        Alert alert = new Alert(AlertType.NONE, I18n.t("main.about"), ButtonType.OK);
        alert.initStyle(StageStyle.UNDECORATED);
        HBox hb = new HBox();
        hb.setAlignment(Pos.TOP_LEFT);
        hb.setSpacing(10);

        ImageView iv = new ImageView(new Image(getClass().getResourceAsStream("/org/photoslide/img/Splashscreen.png")));
        iv.setPreserveRatio(true);
        iv.setFitWidth(400);
        iv.setStyle("-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.8), 10, 0, 0, 0);");
        hb.getChildren().add(iv);
        VBox vbText = new VBox();
        Text txtHeader = new Text("PhotoSlide\n" + System.getProperty("os.arch") + "_" + appVersion + "\n");
        txtHeader.setStyle("-fx-font-family: 'Silom';-fx-fill: white;-fx-font-size:16pt;-fx-font-weight: bold;");
        txtHeader.setLineSpacing(2);
        txtHeader.setTextAlignment(TextAlignment.LEFT);
        txtHeader.setTextOrigin(VPos.CENTER);
        vbText.getChildren().add(txtHeader);
        vbText.getChildren().add(aboutLine(I18n.t("main.about.thanks")));
        // name, what it does in PhotoSlide, project page (opened in the browser)
        String[][] credits = {
            {"OpenJFX", I18n.t("main.about.openjfx"), "https://openjfx.io"},
            {"Gluon", I18n.t("main.about.gluon"), "https://gluonhq.com"},
            {"ControlsFX", I18n.t("main.about.controlsfx"), "https://controlsfx.github.io"},
            {"iCafe", I18n.t("main.about.icafe"), "https://github.com/dragon66/icafe"},
            {"Ikonli", I18n.t("main.about.ikonli"), "https://kordamp.org/ikonli/"},
            {"Gluon Maps", I18n.t("main.about.gluonmaps"), "https://github.com/gluonhq/maps"},
            {"TwelveMonkeys", I18n.t("main.about.twelvemonkeys"), "https://github.com/haraldk/TwelveMonkeys"},
            {"LibRaw", I18n.t("main.about.libraw"), "https://www.libraw.org"},
            {"libheif", I18n.t("main.about.libheif"), "https://github.com/strukturag/libheif"},
            {"LightZone", I18n.t("main.about.lightzone"), "https://github.com/ktgw0316/LightZone"},
            {"JH Labs filters", I18n.t("main.about.jhlabs"), "http://www.jhlabs.com/ip/filters/"},
            {"Geocalc", I18n.t("main.about.geocalc"), "https://github.com/grumlimited/geocalc"}};
        for (String[] c : credits) {
            Hyperlink link = new Hyperlink(c[0]);
            link.setStyle("-fx-text-fill: #9ecbff; -fx-font-size:10pt; -fx-padding: 0; -fx-border-width: 0;");
            link.setTooltip(new Tooltip(c[2]));
            link.setOnAction(e -> openInBrowser(c[2]));
            HBox row = new HBox(4, aboutLine(" - "), link, aboutLine(c[1]));
            row.setAlignment(Pos.CENTER_LEFT);
            vbText.getChildren().add(row);
        }
        vbText.getChildren().add(aboutLine(I18n.t("main.about.license")));
        Hyperlink notices = new Hyperlink(I18n.t("main.licenses"));
        notices.setStyle("-fx-text-fill: #9ecbff; -fx-font-size:10pt; -fx-padding: 4 0 0 0; -fx-border-width: 0;");
        notices.setOnAction(e -> showThirdPartyNotices(alert.getDialogPane().getScene().getWindow()));
        vbText.getChildren().add(notices);
        hb.getChildren().add(vbText);
        alert.getDialogPane().setContent(hb);
        alert.setResizable(false);
        alert.getDialogPane().getStylesheets().add(
                getClass().getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        Utility.centerChildWindowOnStage((Stage) alert.getDialogPane().getScene().getWindow(), (Stage) progressPane.getScene().getWindow());
        Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
        alert.getDialogPane().getScene().setFill(Paint.valueOf("rgb(80, 80, 80)"));
        stage.getIcons().add(dialogIcon);
        alert.showAndWait();
    }

    /** One line of white text in the About dialog. */
    private static Text aboutLine(String text) {
        Text t = new Text(text);
        t.setStyle("-fx-fill: white;-fx-font-size:10pt;");
        t.setLineSpacing(4);
        return t;
    }

    /** Opens the page in the default browser (on its own thread: AWT must not block JavaFX). */
    private static void openInBrowser(String url) {
        Thread.ofPlatform().daemon().start(() -> {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(java.net.URI.create(url));
                }
            } catch (IOException | RuntimeException ex) {
                Logger.getLogger(MainViewController.class.getName()).log(Level.WARNING, "Cannot open " + url, ex);
            }
        });
    }

    /**
     * Shows the licence notices bundled in the jar (META-INF), as the
     * licences of the included third-party code require for binaries.
     */
    private void showThirdPartyNotices(javafx.stage.Window owner) {
        StringBuilder text = new StringBuilder();
        for (String name : new String[]{"THIRD-PARTY-NOTICES.md", "LICENSE-APACHE-2.0.txt", "LICENSE"}) {
            try (java.io.InputStream in = getClass().getResourceAsStream("/META-INF/" + name)) {
                if (in != null) {
                    text.append("==== ").append(name).append(" ====\n\n")
                            .append(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).append("\n\n");
                }
            } catch (IOException ex) {
                Logger.getLogger(MainViewController.class.getName()).log(Level.WARNING, "Cannot read " + name, ex);
            }
        }
        TextArea area = new TextArea(text.length() == 0 ? I18n.t("main.licensesMissing") : text.toString());
        area.setEditable(false);
        area.setWrapText(false);
        area.setPrefSize(820, 600);
        area.setStyle("-fx-font-family: monospace;");
        Alert dialog = new Alert(AlertType.NONE, "", ButtonType.CLOSE);
        dialog.setTitle(I18n.t("main.licenses"));
        dialog.getDialogPane().setContent(area);
        dialog.setResizable(true);
        dialog.initOwner(owner);
        dialog.showAndWait();
    }

    /** The file undo and redo act on: the photo in the editor, else the last changed one in the lighttable. */
    private MediaFile historyTarget() {
        return isEditorShowing() ? editorMediaViewPaneController.historyTarget()
                : lighttablePaneController.historyTarget();
    }

    /** Text field with the focus (it undoes its own typing), null if none. */
    private TextInputControl focusedTextInput() {
        Node focus = browseButton.getScene() == null ? null : browseButton.getScene().getFocusOwner();
        return focus instanceof TextInputControl t && t.isEditable() ? t : null;
    }

    @FXML
    private void editMenuShowing(Event event) {
        TextInputControl text = focusedTextInput();
        if (text != null) {
            undoMenu.setText(I18n.t("mainView.undo"));
            redoMenu.setText(I18n.t("mainView.redo"));
            undoMenu.setDisable(!text.isUndoable());
            redoMenu.setDisable(!text.isRedoable());
            return;
        }
        MediaFile f = historyTarget();
        EditHistory history = f == null ? null : EditHistory.peek(f);
        String undoLabel = history == null ? null : history.undoLabel();
        String redoLabel = history == null ? null : history.redoLabel();
        undoMenu.setText(undoLabel == null ? I18n.t("mainView.undo") : I18n.t("main.undoWith", undoLabel));
        redoMenu.setText(redoLabel == null ? I18n.t("mainView.redo") : I18n.t("main.redoWith", redoLabel));
        undoMenu.setDisable(undoLabel == null);
        redoMenu.setDisable(redoLabel == null);
    }

    @FXML
    private void editMenuHidden(Event event) {
        // the accelerators must work while the menu is closed, the state is checked then
        undoMenu.setDisable(false);
        redoMenu.setDisable(false);
    }

    @FXML
    private void undoMenuAction(ActionEvent event) {
        TextInputControl text = focusedTextInput();
        if (text != null) {
            text.undo();
        } else if (isEditorShowing()) {
            editorMediaViewPaneController.undo();
        } else {
            lighttablePaneController.undoAction();
        }
    }

    @FXML
    private void redoMenuAction(ActionEvent event) {
        TextInputControl text = focusedTextInput();
        if (text != null) {
            text.redo();
        } else if (isEditorShowing()) {
            editorMediaViewPaneController.redo();
        } else {
            lighttablePaneController.redoAction();
        }
    }

    @FXML
    private void rotateMenuLeftAction(ActionEvent event) {
        lighttablePaneController.rotateLeftAction();
    }

    @FXML
    private void rotateMenuRightAction(ActionEvent event) {
        lighttablePaneController.rotateRightAction();
    }

    @FXML
    private void cropMenuAction(ActionEvent event) {
        lighttablePaneController.cropAction();
    }

    @FXML
    private void rateMenuAction(ActionEvent event) {
        lighttablePaneController.rateAction();
    }

    @FXML
    private void deleteMenuAction(ActionEvent event) {
        lighttablePaneController.deleteAction();
    }

    @FXML
    private void copyMediaMenuAction(ActionEvent event) {
        lighttablePaneController.copyAction();
    }

    @FXML
    private void pastMediaMenuAction(ActionEvent event) {
        lighttablePaneController.pastAction();
    }

    @FXML
    private void stackMenuAction(ActionEvent event) {
    }

    @FXML
    private void unstackMenuAction(ActionEvent event) {
    }

    @FXML
    private void openMenuAction(ActionEvent event) {
        collectionsPaneController.addExistingPath();
    }

    public void saveSettings() {
        collectionsPaneController.saveSettings();
        lighttablePaneController.saveSettings();
        metadataPaneController.saveSettings();
    }

    void restoreSettings() {
        collectionsPaneController.restoreSettings();
        lighttablePaneController.restoreSettings();
        metadataPaneController.restoreSettings();
    }

    public MetadataController getMetadataPaneController() {
        return metadataPaneController;
    }

    @FXML
    private void browseButtonAction(ActionEvent event) {
        hideModules();
        if (!isEditorShowing()) {
            // the browser panes are already shown
            return;
        }
        editorMetaDataPaneController.resetUI();
        editorMediaViewPaneController.resetUI();
        editorToolsPaneController.resetUI();
        FadeTransition ft = new FadeTransition(Duration.millis(500), editorMetaDataPane);
        ft.setAutoReverse(false);
        ft.setFromValue(1.0);
        ft.setToValue(0.0);
        ft.setOnFinished((ActionEvent event1) -> {
            collectionsPane.setOpacity(0);
            collectionsPane.setVisible(true);
            editorMetaDataPane.setVisible(false);
            FadeTransition ft1 = new FadeTransition(Duration.millis(500), collectionsPane);
            ft1.setAutoReverse(false);
            ft1.setFromValue(0.0);
            ft1.setToValue(1.0);
            ft1.play();
        });
        ft.play();
        FadeTransition ft2 = new FadeTransition(Duration.millis(500), editorMediaViewPane);
        ft2.setAutoReverse(false);
        ft2.setFromValue(1.0);
        ft2.setToValue(0.0);
        ft2.setOnFinished((ActionEvent event1) -> {
            lighttablePane.setOpacity(0);
            lighttablePane.setVisible(true);
            editorMediaViewPane.setVisible(false);
            FadeTransition ft1 = new FadeTransition(Duration.millis(500), lighttablePane);
            ft1.setAutoReverse(false);
            ft1.setFromValue(0.0);
            ft1.setToValue(1.0);
            ft1.play();
        });
        ft2.play();
        FadeTransition ft3 = new FadeTransition(Duration.millis(500), editorToolsPane);
        ft3.setAutoReverse(false);
        ft3.setFromValue(1.0);
        ft3.setToValue(0.0);
        ft3.setOnFinished((ActionEvent event1) -> {
            metadataPane.setOpacity(0);
            metadataPane.setVisible(true);
            editorToolsPane.setVisible(false);
            FadeTransition ft1 = new FadeTransition(Duration.millis(500), metadataPane);
            ft1.setAutoReverse(false);
            ft1.setFromValue(0.0);
            ft1.setToValue(1.0);
            ft1.play();
        });
        ft3.play();
    }

    @FXML
    private void editButtonAction(ActionEvent event) {
        RotateTransition rotate = new RotateTransition();
        rotate.setAxis(Rotate.Y_AXIS);
        rotate.setByAngle(90);
        rotate.setCycleCount(1);
        rotate.setDuration(Duration.millis(1000));

        hideModules();
        if (collectionsPaneController.getSelectedPath() == null) {
            browseButton.setSelected(true);
            return;
        }
        if (editorMediaViewPane == null) {
            loadInBackground("editor", editorClasses(), () -> {
                boolean loaded = ensureEditorLoaded();
                if (!editButton.isSelected()) {
                    // switched to another view meanwhile
                    return;
                }
                if (loaded) {
                    openEditor();
                } else {
                    browseButton.setSelected(true);
                }
            });
            return;
        }
        openEditor();
    }

    /** The editor's controllers and the classes with big lookup tables (filters, histogram, styles). */
    private static List<Class<?>> editorClasses() {
        List<Class<?>> classes = new ArrayList<>(List.of(EditorMediaViewController.class,
                EditorToolsController.class, EditorMetadataController.class,
                org.photoslide.editortools.Histogram.class, org.photoslide.editortools.ToolStackView.class,
                org.photoslide.editortools.StylesView.class, Styles.class));
        ToolRegistry.tools().forEach(t -> classes.add(t.type()));
        return classes;
    }

    private void openEditor() {
        MediaFile selectedMediaItem = lighttablePaneController.getFactory().getSelectedMediaItem();
        if (selectedMediaItem != null) {
            showEditor(selectedMediaItem);
            return;
        }
        // nothing selected: the first file of the folder. Listing the folder,
        // reading the sidecar and decoding a RAW take long: not on the FX thread
        final Path folder = collectionsPaneController.getSelectedPath();
        if (folder == null) {
            return;
        }
        final int size = (int) Math.max(lighttablePaneController.getImageGrid().getCellWidth(),
                lighttablePaneController.getImageGrid().getCellHeight()) + 300;
        Thread.ofVirtual().start(() -> {
            MediaFile first = null;
            try {
                first = loadFirstMediaFile(folder, size);
            } catch (IOException ex) {
                Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, null, ex);
            }
            final MediaFile m = first;
            Platform.runLater(() -> showEditor(m));
        });
    }

    /** The first media file of the folder with its preview image (background thread). */
    private static MediaFile loadFirstMediaFile(Path folder, int size) throws IOException {
        Path fileItem;
        try (Stream<Path> fileList = Files.list(folder)) {
            fileItem = fileList.filter((t) -> FileTypes.isValidType(t.getFileName().toString()))
                    .sorted().findFirst().orElse(null);
        }
        if (fileItem == null || Files.isDirectory(fileItem)) {
            return null;
        }
        MediaFile m = new MediaFile();
        m.setName(fileItem.toString());
        m.setPathStorage(fileItem);
        m.readEdits();
        m.getCreationTime();
        if (FileTypes.isValidVideo(fileItem.toString())) {
            m.setMediaType(MediaFile.MediaTypes.VIDEO);
        } else if (FileTypes.isValidImage(fileItem.toString())) {
            m.setMediaType(MediaFile.MediaTypes.IMAGE);
            // RAW: same decoder, profile and base look as the editor
            Image img = EditPipeline.loadRawThumbnail(m, size);
            if (img == null) {
                // HEIF, animations and pages
                org.photoslide.datamodel.MediaFileLoader.FrameThumbnail ft
                        = org.photoslide.datamodel.MediaFileLoader.readFrameThumbnail(m, size);
                m.setFrameInfo(ft.info());
                img = ft.image();
            }
            if (img == null && org.photoslide.datamodel.MediaFileLoader.isTiff(m)) {
                // random access: a JavaFX stream would buffer the whole TIFF file
                img = org.photoslide.datamodel.customformats.tiffsupport.TIFFImageLoader.loadScaled(m.getPathStorage(), size, size);
            }
            if (img == null) {
                img = new Image(m.getPathStorage().toUri().toURL().toString(), size, size, true, false, false);
            }
            m.setImage(img);
        } else {
            m.setMediaType(MediaFile.MediaTypes.NONE);
        }
        return m;
    }

    private void showEditor(MediaFile selMedia) {
        FadeTransition ft = new FadeTransition(Duration.millis(250), collectionsPane);
        ft.setAutoReverse(false);
        ft.setFromValue(1.0);
        ft.setToValue(0.0);
        ft.setOnFinished((ActionEvent event1) -> {
            editorMetaDataPane.setOpacity(0);
            editorMetaDataPaneController.resetUI();
            editorMetaDataPane.setVisible(true);
            collectionsPane.setVisible(false);
            FadeTransition ft1 = new FadeTransition(Duration.millis(250), editorMetaDataPane);
            ft1.setAutoReverse(false);
            ft1.setFromValue(0.0);
            ft1.setToValue(1.0);
            ft1.setOnFinished((t) -> {
                editorMetaDataPaneController.setMediaFileForEdit(selMedia);
            });
            ft1.play();
        });
        ft.play();
        FadeTransition ft2 = new FadeTransition(Duration.millis(250), lighttablePane);
        ft2.setAutoReverse(false);
        ft2.setFromValue(1.0);
        ft2.setToValue(0.0);
        ft2.setOnFinished((ActionEvent event1) -> {
            editorMediaViewPane.setOpacity(0);
            editorMediaViewPaneController.resetUI();
            editorMediaViewPane.setVisible(true);
            lighttablePane.setVisible(false);
            FadeTransition ft1 = new FadeTransition(Duration.millis(250), editorMediaViewPane);
            ft1.setAutoReverse(false);
            ft1.setFromValue(0.0);
            ft1.setToValue(1.0);
            ft1.setOnFinished((t) -> {
                editorMediaViewPaneController.setMediaFileForEdit(selMedia);
            });
            ft1.play();
        });
        ft2.play();
        FadeTransition ft3 = new FadeTransition(Duration.millis(250), metadataPane);
        ft3.setAutoReverse(false);
        ft3.setFromValue(1.0);
        ft3.setToValue(0.0);
        ft3.setOnFinished((ActionEvent event1) -> {
            editorToolsPane.setOpacity(0);
            editorToolsPaneController.resetUI();
            editorToolsPane.setVisible(true);
            metadataPane.setVisible(false);
            FadeTransition ft1 = new FadeTransition(Duration.millis(250), editorToolsPane);
            ft1.setAutoReverse(false);
            ft1.setFromValue(0.0);
            ft1.setToValue(1.0);
            ft1.setOnFinished((t) -> {
                editorToolsPaneController.setMediaFileForEdit(selMedia);
            });
            ft1.play();
        });
        ft3.play();
    }

    @FXML
    private void searchButtonAction(ActionEvent event) {
        searchAction();
    }

    private void searchAction() {
        searchDialog = new SearchToolsDialog(Alert.AlertType.NONE);
        searchDialog.initStyle(StageStyle.UNDECORATED);
        searchDialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        searchDialog.setResizable(true);
        Utility.centerTopChildWindowOnStage((Stage) searchDialog.getDialogPane().getScene().getWindow(), (Stage) progressPane.getScene().getWindow());
        Stage stage = (Stage) searchDialog.getDialogPane().getScene().getWindow();
        searchDialog.getDialogPane().getScene().setFill(Paint.valueOf("rgb(80, 80, 80)"));
        stage.getIcons().add(dialogIcon);
        searchDialog.getDialogPane().setOnKeyPressed((key) -> {
            if (key.getCode() == KeyCode.ESCAPE) {
                searchDialog.setResult(ButtonType.CANCEL);
            }
        });
        searchDialog.setOnHiding((t) -> {
            searchDialog.getController().shutdown();
        });
        searchDialog.getController().getCloseAction().setOnMouseClicked((mouse) -> {
            searchDialog.setResult(ButtonType.CANCEL);
        });
        searchDialog.getController().setDialogPane(searchDialog.getDialogPane());
        searchDialog.getController().getSearchTextField().requestFocus();
        searchDialog.getController().injectCollectionsController(collectionsPaneController);
        searchDialog.getController().injectMainController(this);
        searchDialog.getController().injectMetaDataController(metadataPaneController);
        Optional<ButtonType> result = searchDialog.showAndWait();
    }

    @FXML
    private void searchMenuAction(ActionEvent event) {
        searchAction();
    }

    @FXML
    private void resetFTSearchIndex(ActionEvent event) {
        Alert alert = new Alert(AlertType.CONFIRMATION, "", ButtonType.YES, ButtonType.NO);
        alert = Utility.setDefaultButton(alert, ButtonType.NO);
        alert.setHeaderText(I18n.t("main.resetSearchIndexQuestion"));
        alert.getDialogPane().getStylesheets().add(
                getClass().getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        alert.setResizable(false);
        Utility.centerChildWindowOnStage((Stage) alert.getDialogPane().getScene().getWindow(), (Stage) progressPane.getScene().getWindow());
        Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
        alert.getDialogPane().getScene().setFill(Paint.valueOf("rgb(80, 80, 80)"));
        stage.getIcons().add(dialogIcon);
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.YES) {
            collectionsPaneController.getSearchIndexProcess().shutdown();
            // the DROP can wait for H2 locks of an index scan still finishing: not on the FX thread
            Thread.ofVirtual().start(() -> {
                try (Statement stat = App.getSearchDBConnection().createStatement()) {
                    stat.execute("DROP TABLE MEDIAFILES");
                } catch (SQLException ef) {
                }
                try {
                    FullText.dropAll(App.getSearchDBConnection());
                    App.getSearchDBConnection().close();
                } catch (SQLException ef) {
                }
                final File downloadDirectory = new File(Utility.getAppData());
                final File[] files = downloadDirectory.listFiles((dir, name) -> name.matches("SearchMediaFilesDB.*"));
                if (files != null) {
                    Arrays.asList(files).forEach(File::delete);
                }
                Platform.runLater(() -> showInfo(I18n.t("main.resetSearchIndexDone")));
            });
        }
    }

    @FXML
    private void printMediaAction(ActionEvent event) {
        if (activeModuleHandles(ViewModule::print)) {
            return;
        }
        printDialog = new PrintDialog(Alert.AlertType.INFORMATION, "", ButtonType.OK, ButtonType.CANCEL);
        printDialog.setGraphic(new FontIcon("ti-printer:40"));
        printDialog.setTitle(I18n.t("main.printDialog"));
        printDialog.setHeaderText(I18n.t("main.printSettings"));
        printDialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        HelpButton.addTo(printDialog.getDialogPane(), HelpTopics.PRINT);
        printDialog.setResizable(true);
        Utility.centerChildWindowOnStage((Stage) printDialog.getDialogPane().getScene().getWindow(), (Stage) progressPane.getScene().getWindow());
        Stage stage = (Stage) printDialog.getDialogPane().getScene().getWindow();
        printDialog.getDialogPane().getScene().setFill(Paint.valueOf("rgb(80, 80, 80)"));
        stage.getIcons().add(dialogIcon);
        printDialog.getController().setDialogPane(printDialog.getDialogPane());
        printDialog.getController().setStage(stage);
        statusLabelLeft.setVisible(true);
        statusLabelLeft.textProperty().unbind();
        statusLabelLeft.setText("");
        printDialog.getController().setAllPrintItems(lighttablePaneController.getFactory().getSelectionModel().getSelection());

        Optional<ButtonType> result = printDialog.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            printDialog.getController().print(statusLabelLeft, lighttablePaneController.getFactory().getSelectionModel().getSelection());
            statusLabelLeft.setVisible(true);
            statusLabelLeft.textProperty().unbind();
            statusLabelLeft.setText("");
        }
    }

    public void saveBookmarksFile() {
        Thread.ofVirtual().start(() -> {
            String fileNameWithExt = Utility.getAppData() + File.separator + "bookmarks.prop";
            try (OutputStream output = new FileOutputStream(fileNameWithExt)) {
                bookmarks.store(output, null);
                output.flush();
            } catch (IOException ex) {
                Logger.getLogger(LighttableController.class.getName()).log(Level.SEVERE, null, ex);
            }
        });
    }

    private void readBookmarksFile() {
        Thread.ofVirtual().start(() -> {
            String fileNameWithExt = Utility.getAppData() + File.separator + "bookmarks.prop";
            if (new File(fileNameWithExt).exists() == false) {
                bookmarks = new Properties();
                return;
            }
            try (InputStream input = new FileInputStream(fileNameWithExt)) {
                bookmarks = new Properties();
                bookmarks.load(input);
                Platform.runLater(() -> {
                    bmbIcon.setCounter(bookmarks.size());
                });
            } catch (IOException ex) {
                Logger.getLogger(LighttableController.class.getName()).log(Level.SEVERE, null, ex);
            }
        });
    }

    public boolean isMediaFileBookmarked(MediaFile m) {
        boolean ret = false;
        Object get = bookmarks.get(m.getName());
        if (get == null) {
            ret = false;
        } else {
            ret = true;
        }
        return ret;
    }

    public void clearBookmars() {
        bookmarks.clear();
        bmbIcon.setCounter(bookmarks.size());
        saveBookmarksFile();
    }

    public void bookmarkMediaFile(MediaFile m) {
        if (m.isBookmarked()) {
            bookmarks.remove(m.getName());
            m.setBookmarked(false);
            lighttablePaneController.getBookmarkButton().setText(I18n.t("browserLighttable.bookmark"));
        } else {
            bookmarks.setProperty(m.getName(), m.getPathStorage().toString());
            m.setBookmarked(true);
            lighttablePaneController.getBookmarkButton().setText(I18n.t("lighttable.unbookmark"));
        }
        bmbIcon.setCounter(bookmarks.size());
    }

    /**
     * The files below oldRoot were moved to newRoot: the bookmarks point to
     * the new location.
     */
    public void relocateBookmarks(String oldRoot, String newRoot) {
        Path oldPath = Path.of(oldRoot);
        boolean changed = false;
        for (String name : bookmarks.stringPropertyNames()) {
            Path path = Path.of(bookmarks.getProperty(name));
            if (path.startsWith(oldPath)) {
                bookmarks.setProperty(name, Path.of(newRoot).resolve(oldPath.relativize(path)).toString());
                changed = true;
            }
        }
        if (changed) {
            saveBookmarksFile();
        }
    }

    public void removeBookmarkMediaFile(MediaFile m) {
        bookmarks.remove(m.getName());
        m.setBookmarked(false);
        if (lighttablePaneController.getFullMediaList() != null) {
            int indexOf = lighttablePaneController.getFullMediaList().indexOf(m);
            if (indexOf != -1) {
                lighttablePaneController.getFullMediaList().get(indexOf).setBookmarked(false);
            }
        }
        saveBookmarksFile();
        bmbIcon.setCounter(bookmarks.size());
    }

    private List<String> getBookmarks() {
        List<String> retList = new ArrayList<>();
        for (Enumeration<?> names = bookmarks.propertyNames(); names.hasMoreElements();) {
            String key = (String) names.nextElement();
            retList.add((String) bookmarks.get(key));
        }
        return retList;
    }

    @FXML
    private void bookmarksButtonAction(ActionEvent event) {
        PopOver popOver = new PopOver();
        popOver.setDetachable(false);
        popOver.setAnimated(true);
        popOver.setCloseButtonEnabled(true);
        popOver.setAutoHide(true);
        popOver.setTitle(I18n.t("main.bookmarksBoard"));
        popOver.setHeaderAlwaysVisible(true);

        FXMLLoader fxmlLoader = new FXMLLoader(getClass().getResource("/org/photoslide/fxml/BookmarkBoard.fxml"), org.photoslide.I18n.bundle());
        Parent root;
        try {
            root = (Parent) fxmlLoader.load();
            bookmarksController = fxmlLoader.<BookmarkBoardController>getController();
            bookmarksController.injectMainController(this);
            bookmarksController.injectPopOverControl(popOver);
            popOver.setOnHidden((t) -> {
                bookmarksController.shutdown();
            });
            bookmarksController.setMediaFileList(getBookmarks());
            bookmarksController.readBookmarks();
            popOver.setContentNode(root);
            popOver.setArrowLocation(PopOver.ArrowLocation.TOP_CENTER);
            popOver.setFadeInDuration(new Duration(100));
            popOver.show(bookmarksBoardButton);
            ((Parent) popOver.getSkin().getNode()).getStylesheets()
                    .add(getClass().getResource("/org/photoslide/css/PopOver.css").toExternalForm());
        } catch (IOException ex) {
            Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, null, ex);
        }

    }

    public Button getBookmarksBoardButton() {
        return bookmarksBoardButton;
    }

    @FXML
    private void bookmarkMenuAction(ActionEvent event) {
        Set<MediaFile> selection = lighttablePaneController.getFactory().getSelectionModel().getSelection();
        for (MediaFile m : selection) {
            bookmarkMediaFile(m);
        }
        saveBookmarksFile();
        bmbIcon.setCounter(bookmarks.size());
    }

    @FXML
    private void wipeAllMediaFileEdits(ActionEvent event) {
        MediaFile selectedMediaItem = lighttablePaneController.getFactory().getSelectedMediaItem();
        if (selectedMediaItem == null) {
            return;
        }
        // deleting the sidecars may block (network share, sidecar lock): not on the FX thread
        Thread.ofVirtual().start(() -> {
            selectedMediaItem.deleteEditFiles();
            Platform.runLater(() -> {
                boolean saveStack = selectedMediaItem.resetAllEdits();
                if (saveStack) {
                    Thread.ofVirtual().start(selectedMediaItem::saveEdits);
                }
                // all views (editor tools, sliders, previews) show the unedited file; only the stack is kept
                EditPipeline.editsReloaded(selectedMediaItem, I18n.t("history.removeAllEdits"));
                selectedMediaItem.thumbnailChanged();
                int indexOf = lighttablePaneController.getFullMediaList().indexOf(selectedMediaItem);
                if (indexOf < 0) {
                    return;
                }
                if (selectedMediaItem.getMediaType() == MediaFile.MediaTypes.IMAGE) {
                    wipeLoader().loadImage(selectedMediaItem);
                    lighttablePaneController.getFullMediaList().set(indexOf, selectedMediaItem);
                    try {
                        lighttablePaneController.getFactory().loadImage();
                    } catch (MalformedURLException ex) {
                        Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, null, ex);
                    }
                }
                if (selectedMediaItem.getMediaType() == MediaFile.MediaTypes.VIDEO) {
                    wipeLoader().loadVideo(selectedMediaItem);
                    lighttablePaneController.getFullMediaList().set(indexOf, selectedMediaItem);
                    Thread.ofVirtual().start(lighttablePaneController.getFactory().loadVideo());
                }
            });
        });
    }

    /** One loader for "remove all edits" (before: a new thread pool per use that was never shut down). */
    private MediaFileLoader wipeLoader() {
        if (wipeLoader == null) {
            wipeLoader = new MediaFileLoader();
        }
        return wipeLoader;
    }

    public CollectionsController getCollectionsPaneController() {
        return collectionsPaneController;
    }

    @FXML
    private void selectAllAction(ActionEvent event) {
        lighttablePaneController.getFullMediaList().forEach((mediafile) -> {
            lighttablePaneController.getFactory().getSelectionModel().add(mediafile);
        });
    }

    @FXML
    private void deSelectAllAction(ActionEvent event) {
        lighttablePaneController.getFactory().getSelectionModel().clear();
    }

    public TaskProgressView getTaskProgressView() {
        return taskProgressView;
    }

    /**
     * Downloads the models of the face recognition in the background if they
     * are missing, shown in the task list. Without internet it fails quietly;
     * the Faces button tries again.
     */
    private void downloadFaceModels() {
        org.photoslide.faces.FaceService service = org.photoslide.faces.FaceService.get();
        if (service.modelsAvailable() || service.isDownloading()) {
            return;
        }
        javafx.concurrent.Task<Void> task = new javafx.concurrent.Task<>() {
            @Override
            protected Void call() throws Exception {
                updateTitle(I18n.t("faces.title"));
                updateMessage(I18n.t("faces.downloading"));
                try {
                    service.downloadModels(p -> updateProgress(p, 1)).join();
                } catch (java.util.concurrent.CompletionException ex) {
                    throw ex.getCause() instanceof Exception e ? e : ex;
                }
                return null;
            }
        };
        task.setOnScheduled(e -> taskProgressView.getTasks().add(task));
        task.setOnSucceeded(e -> taskProgressView.getTasks().remove(task));
        task.setOnFailed(e -> {
            taskProgressView.getTasks().remove(task);
            Logger.getLogger(MainViewController.class.getName()).log(Level.INFO,
                    "Face recognition models not downloaded: {0}", task.getException().getMessage());
        });
        Thread.ofPlatform().name("faceModelDownloadTask").daemon().start(task);
    }

    @FXML
    private void showProcessListButtonAction(ActionEvent event) {
        taskPopOver.show(showProcessButton);
        ((Parent) taskPopOver.getSkin().getNode()).getStylesheets()
                .add(getClass().getResource("/org/photoslide/css/PopOver.css").toExternalForm());
    }

    @FXML
    private void showBackgroundProcessListMenu(ActionEvent event) {
        taskPopOver.show(showProcessButton);
        ((Parent) taskPopOver.getSkin().getNode()).getStylesheets()
                .add(getClass().getResource("/org/photoslide/css/PopOver.css").toExternalForm());
    }

    @FXML
    private void showMediaStackAction(ActionEvent event) {
        MediaFile item = lighttablePaneController.getFactory().getSelectedMediaItem();
        if (item != null) {
            if (item.isStacked()) {
                lighttablePaneController.getFactory().handleStackButtonAction(item.getStackName(), lighttablePaneController.getFactory().getSelectedCell());
            }
        }
    }

    @FXML
    private void resetMediaCache(ActionEvent event) {
        // many (big) files: not on the FX thread
        Thread.ofVirtual().start(() -> {
            try (java.nio.file.DirectoryStream<Path> dir = Files.newDirectoryStream(Path.of(Utility.getAppData() + File.separatorChar + "cache"))) {
                dir.forEach(file -> {
                    try {
                        Files.delete(file);
                    } catch (IOException e) {
                        file.toFile().deleteOnExit();
                    }
                });
            } catch (IOException ex) {
                Logger.getLogger(MainViewController.class.getName()).log(Level.SEVERE, null, ex);
            }
            Platform.runLater(() -> showInfo(I18n.t("main.resetCacheDone")));
        });
    }

    private void showInfo(String header) {
        Alert msg = new Alert(AlertType.INFORMATION, "", ButtonType.OK);
        msg.setHeaderText(header);
        msg.getDialogPane().getStylesheets().add(
                getClass().getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        msg.setResizable(false);
        Utility.centerChildWindowOnStage((Stage) msg.getDialogPane().getScene().getWindow(), (Stage) progressPane.getScene().getWindow());
        Stage stage = (Stage) msg.getDialogPane().getScene().getWindow();
        stage.getIcons().add(dialogIcon);
        msg.show();
    }

}
