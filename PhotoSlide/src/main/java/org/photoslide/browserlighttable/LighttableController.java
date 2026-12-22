/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package org.photoslide.browserlighttable;


import org.photoslide.BackgroundPause;
import org.photoslide.I18n;
import org.photoslide.datamodel.FaceRegion;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import org.photoslide.datamodel.MediaGridCell;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.editpipeline.EditHistory;
import org.photoslide.editpipeline.EditPipeline;
import org.photoslide.datamodel.Image16;
import org.photoslide.editormedia.CropAspect;
import org.photoslide.editormedia.CropRotateOverlay;
import org.photoslide.editpipeline.ImagePreview16;
import org.photoslide.datamodel.SidecarWatcher;
import org.photoslide.datamodel.XmpSidecar;
import org.photoslide.MainViewController;
import org.photoslide.Utility;
import org.photoslide.browsermetadata.MetadataController;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.lang.ref.WeakReference;
import java.nio.file.Path;
import org.photoslide.browsercollections.library.Libraries;
import org.photoslide.browsercollections.library.LibraryExport;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.concurrent.WorkerStateEvent;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.Media;
import javafx.scene.media.MediaView;
import javafx.util.Duration;
import org.controlsfx.control.GridView;
import org.controlsfx.control.PopOver;
import org.controlsfx.control.Rating;
import org.controlsfx.control.ToggleSwitch;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.browsercollections.DirectoryWatcher;

import java.util.prefs.Preferences;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.CacheHint;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.SplitPane;
import org.photoslide.ThreadFactoryBuilder;

/**
 *
 * @author selfemp
 */
public class LighttableController implements Initializable {

    private static final String NODE_NAME = "PhotoSlide";
    private MainViewController mainController;
    private Path selectedPath;
    private ExecutorService executor;
    private ScheduledExecutorService executorSchedule;
    private ExecutorService executorParallel;
    private MediaLoadingTask taskMLoading;
    private Task<Boolean> taskSortRead;
    private ObservableList<MediaFile> fullMediaList;
    private FilteredList<MediaFile> filteredMediaList;
    private SortedList<MediaFile> sortedMediaList;
    // one instance per folder: it caches the split filenames
    private MediaFilenameComparator filenameComparator;
    // the filter set when the folder was opened, to avoid filtering and sorting twice
    private Predicate<MediaFile> loadPredicate;
    private ObservableList<String> sortOptions;
    private GridView<MediaFile> imageGrid;
    /** Slides the photos into a new stack and out of a dissolved one. */
    private StackAnimator stackAnimator;
    private final KeyCombination keyCombinationMetaC = new KeyCodeCombination(KeyCode.C, KeyCombination.SHORTCUT_DOWN);
    private final KeyCombination keyCombinationMetaA = new KeyCodeCombination(KeyCode.A, KeyCombination.SHORTCUT_DOWN);
    private Preferences pref;

    @FXML
    private ImageView imageView;
    private ImagePreview16 preview;
    /** animations and pages: play, page and choose the frame that is edited */
    private org.photoslide.editormedia.FramePlayer framePlayer;
    private SidecarWatcher sidecarWatcher;
    @FXML
    private ProgressIndicator imageProgress;
    @FXML
    private VBox imageGridPane;
    @FXML
    private Button rotateLeftButton;
    @FXML
    private Button rotateRightButton;
    @FXML
    private Button rateButton;
    @FXML
    private Button deleteButton;
    @FXML
    private Slider zoomSlider;
    /** of the current grid */
    private ChangeListener<Number> zoomListener;
    @FXML
    private StackPane stackPane;

    private Image dummyImage;
    private Media dummyMedia;
    private Utility util;
    private MetadataController metadataController;
    @FXML
    private MediaView mediaView;
    @FXML
    private StackPane invalidStackPane;
    @FXML
    private FontIcon playIcon;
    private MediaGridCellFactory factory;
    @FXML
    private Button stackButton;
    @FXML
    private Button cropButton;
    @FXML
    private HBox imageStackPane;
    /** Crop mode on the photo (same as in the editor). */
    private CropRotateOverlay cropOverlay;
    private HBox cropBar;
    private ComboBox<String> cropAspect;
    private MediaFile croppedFile;
    /** Faces of the shown photo (Faces button). */
    private org.photoslide.editormedia.FaceOverlay faceOverlay;
    private HBox faceBar;
    private Label faceStatus;
    private ToggleButton faceAddButton;
    private ToggleButton faceOnlyUnknownButton;
    /** The photo whose faces are shown, null = face mode off. */
    private MediaFile facesFile;
    /** The faces are on (button pressed); facesFile is null while no photo is shown. */
    private boolean facesOn;
    /** Writes the sidecars after face changes, one after another. */
    private final java.util.concurrent.ExecutorService faceSaver = java.util.concurrent.Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("faceSaver").daemon().factory());
    /** File of the last history step made here; undo and redo act on it (null = the selected file). */
    private MediaFile historyFile;
    @FXML
    private Label titleLabel;
    @FXML
    private Label cameraLabel;
    @FXML
    private Label filenameLabel;
    @FXML
    private Rating ratingControl;
    @FXML
    private VBox infoPane;
    @FXML
    private VBox optionPane;
    @FXML
    private ToolBar detailToolbar;
    @FXML
    private Label mediaQTYLabel;
    @FXML
    private ComboBox<String> sortOrderComboBox;
    @FXML
    private Button copyButton;
    @FXML
    private Button pasteButton;
    @FXML
    private Button copyToolsButton;
    @FXML
    private Button pasteToolsButton;
    @FXML
    private javafx.scene.control.MenuButton applyStyleButton;
    private Image dialogIcon;
    @FXML
    private ToggleButton showDeletedButton;
    @FXML
    private ToggleButton facesButton;
    @FXML
    private Button bookmarkButton;
    private DirectoryWatcher directorywatch;
    @FXML
    private ToggleSwitch showPreviewPaneToggle;
    @FXML
    private Button reloadButton;
    @FXML
    private CheckMenuItem fiveStarMenu;
    @FXML
    private CheckMenuItem fourStarMenu;
    @FXML
    private CheckMenuItem threeStarMenu;
    @FXML
    private CheckMenuItem twoStarMenu;
    @FXML
    private CheckMenuItem oneStarMenu;
    @FXML
    private CheckMenuItem noStarMenu;
    @FXML
    private SplitPane splitPane;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        util = new Utility();
        pref = Preferences.userRoot().node(NODE_NAME);
        imageProgress.setVisible(false);
        zoomSlider.setDisable(true);
        copyToolsButton.setDisable(false);
        pasteToolsButton.disableProperty().bind(org.photoslide.editpipeline.ToolClipboard.filledProperty().not());
        // the styles are read when the menu opens (own styles may have changed)
        applyStyleButton.getItems().add(new javafx.scene.control.MenuItem("…"));
        applyStyleButton.setOnShowing(e -> buildStyleMenu());
        imageView.fitWidthProperty().bind(stackPane.widthProperty());
        imageView.fitHeightProperty().bind(stackPane.heightProperty());
        imageView.setVisible(false);
        preview = new ImagePreview16(imageView, "lighttablePreview");
        preview.setOnProgress((p) -> imageProgress.setProgress(p));
        preview.setOnShown(() -> {
            imageProgress.setVisible(false);
            // another photo is shown while the faces are on: show its faces. Not by a listener on
            // the image of the view: photos of the same size reuse the image, so it does not change
            if (facesOn && preview.getFile() != facesFile) {
                showFaces();
            }
        });
        preview.setOnFailed((ex) -> imageProgress.setVisible(false));
        cropOverlay = new CropRotateOverlay(imageView, preview);
        cropBar = createCropBar();
        faceOverlay = new org.photoslide.editormedia.FaceOverlay(imageView, preview);
        faceOverlay.setOnChange(this::facesChanged);
        faceOverlay.setOnAdd(this::faceAdded);
        faceOverlay.setOnAddingEnded(() -> faceAddButton.setSelected(false));
        faceBar = createFaceBar();
        stackPane.getChildren().addAll(cropOverlay, cropBar, faceOverlay, faceBar);
        framePlayer = new org.photoslide.editormedia.FramePlayer(stackPane, imageView, preview);
        framePlayer.setOnChosen(f -> {
            // the crop is reset if the chosen page has another size
            if (factory != null && factory.getSelectedMediaItem() == f && !isCropping()) {
                preview.setViewport(f.getCropView());
            }
        });
        // a video or no photo selected (the preview's onShown does not come then): hide the faces
        imageView.imageProperty().addListener((o, oldImage, newImage) -> {
            if (facesOn && preview.getFile() != facesFile) {
                showFaces();
            }
        });
        mediaView.fitWidthProperty().bind(stackPane.widthProperty());
        mediaView.fitHeightProperty().bind(stackPane.heightProperty());
        mediaView.setVisible(false);
        playIcon.setVisible(false);
        titleLabel.setText("");
        cameraLabel.setText("");
        filenameLabel.setText("");
        mediaQTYLabel.setText("");
        ratingControl.setRating(0);
        // the stars only show the rating (bound to the selected file): a click
        // opens the same rating popup as the Rate button. The option pane lies
        // over the whole image (swipe, zoom, drag) and gets the clicks, so the
        // click is taken from the stack pane while it passes down to it.
        stackPane.addEventFilter(MouseEvent.MOUSE_CLICKED, (t) -> {
            if (t.getButton() == MouseButton.PRIMARY && isOverRatingControl(t)
                    && factory != null && factory.getSelectedCell() != null
                    && factory.getSelectedCell().getItem() != null) {
                t.consume();
                rateAction();
            }
        });
        stackPane.addEventFilter(MouseEvent.MOUSE_MOVED, (t) -> {
            stackPane.setCursor(isOverRatingControl(t) ? javafx.scene.Cursor.HAND : null);
        });
        // loupe over the preview: its switch on the right, below the reset button
        // of the crop (the option pane keeps it, only the reset button comes and goes)
        Loupe previewLoupe = Loupe.forPreview(stackPane, () -> imageView);
        optionPane.getChildren().add(previewLoupe.createButton());
        // the toolbar buttons must not take the focus from the media grid,
        // otherwise the keyboard navigation (next/previous photo) stops after a click
        detailToolbar.getItems().forEach(n -> n.setFocusTraversable(false));
        sortOptions = FXCollections.observableArrayList(I18n.t("lighttable.sort.filename"), I18n.t("lighttable.sort.captureTime"), I18n.t("lighttable.sort.creationTime"));
        sortOrderComboBox.setItems(sortOptions);
        sortOrderComboBox.getSelectionModel().selectFirst();
        executor = Executors.newSingleThreadExecutor(new ThreadFactoryBuilder().setPriority(6).setNamePrefix("lightTableController").setDaemon(true).build());
        executorSchedule = Executors.newSingleThreadScheduledExecutor(new ThreadFactoryBuilder().setPriority(6).setNamePrefix("lightTableControllerScheduled").setDaemon(true).build());
        executorParallel = Executors.newCachedThreadPool(new ThreadFactoryBuilder().setNamePrefix("lightTableControllerSelection").setDaemon(true).build());
        //executorParallel = Executors.newVirtualThreadPerTaskExecutor();
        dialogIcon = new Image(getClass().getResourceAsStream("/org/photoslide/img/Installericon.png"));
        showPreviewPaneToggle.selectedProperty().addListener((o) -> {
            previewPaneAnimation();
        });
        reloadButton.visibleProperty().bind(showPreviewPaneToggle.selectedProperty());
    }

    public void injectMainController(MainViewController mainController) {
        this.mainController = mainController;
    }

    public void injectMetaDataController(MetadataController metaController) {
        this.metadataController = metaController;
    }

    /**
     *
     * @param sPath The root path where all collections via directories exists
     */
    public void setSelectedPath(Path sPath) {
        mainController.getStatusLabelLeft().setVisible(true);
        mainController.getStatusLabelLeft().setText(I18n.t("lighttable.scanning"));
        mainController.getStatusLabelRight().textProperty().unbind();
        mainController.getStatusLabelRight().setText("");
        mainController.getStatusLabelRight().setVisible(true);
        mainController.getProgressPane().setVisible(true);
        mainController.getProgressbar().progressProperty().unbind();
        mainController.getProgressbar().setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
        mainController.getProgressbarLabel().textProperty().unbind();
        mainController.getProgressbarLabel().setText(I18n.t("lighttable.retrieving"));

        if (directorywatch != null) {
            directorywatch.stopWatch();
        }

        imageGridPane.getChildren().clear();

        if (taskMLoading != null) {
            taskMLoading.cancel();
            if (fullMediaList != null) {
                for (MediaFile mediaFile : fullMediaList) {
                    if (mediaFile.getImage() != null) {
                        mediaFile.getImage().cancel();
                    }
                }
            }
        }
        // search index and face scan wait until the media list is there. After the
        // cancel above: that ends the pause of the folder before
        BackgroundPause.pause(this);
        if (factory != null) {
            factory.cancleTask();
            // a new factory with its own thumbnail pool is made below: without
            // shutdown the old pool's threads stay, and RAW decodes still running
            // there (native, not interruptible) compete with the new folder for memory
            factory.shutdown();
        }
        titleLabel.setVisible(false);
        filenameLabel.setVisible(false);
        cameraLabel.setVisible(false);
        ratingControl.setVisible(false);
        zoomSlider.setDisable(false);
        imageView.setImage(null);
        if (framePlayer != null) {
            framePlayer.stop();
        }
        mediaView.setMediaPlayer(null);
        // the preview dropped the image it was loading (cancleTask): neither
        // onShown nor onFailed comes, which would hide the progress
        imageProgress.progressProperty().unbind();
        imageProgress.setProgress(0);
        imageProgress.setVisible(false);
        playIcon.setVisible(false);
        metadataController.resetGUI();
        mainController.getStatusLabelRight().setVisible(true);
        selectedPath = sPath;

        sortOrderComboBox.getSelectionModel().selectFirst();
        detailToolbar.setDisable(!Clipboard.getSystemClipboard().hasFiles());
        mainController.handleMenuDisable(true);
        pasteButton.setDisable(!Clipboard.getSystemClipboard().hasFiles() || Libraries.isReadOnly(sPath));
        //sortOrderComboBox.setDisable(true);            
        mainController.getStatusLabelRight().textProperty().unbind();
        mainController.getStatusLabelRight().setText(I18n.t("lighttable.retrieveImagesFor", selectedPath.toString()));

        fullMediaList = FXCollections.synchronizedObservableList(FXCollections.observableArrayList(MediaFile.extractor()));
        startSidecarWatcher(sPath);
        filteredMediaList = new FilteredList<>(fullMediaList, null);
        loadPredicate = standardFilter().and(filterDeleted(showDeletedButton.isSelected()));
        filteredMediaList.setPredicate(loadPredicate);
        sortedMediaList = new SortedList<>(filteredMediaList);
        filenameComparator = new MediaFilenameComparator();
        sortedMediaList.setComparator(filenameComparator);
        imageGrid = new GridView<>(sortedMediaList);
        imageGrid.setCache(true);
        imageGrid.setCacheShape(true);
        imageGrid.setCacheHint(CacheHint.SPEED);
        double defaultCellWidth = imageGrid.getCellWidth();
        double defaultCellHight = imageGrid.getCellHeight();
        factory = new MediaGridCellFactory(this, imageGrid, util, metadataController);
        stackAnimator = new StackAnimator(imageGridPane, imageGrid, factory);

        if (imageGridPane.getChildren().indexOf(imageGrid) == -1) {
            imageGridPane.getChildren().add(imageGrid);
        }
        mainController.getProgressbar().progressProperty().unbind();
        mainController.getProgressbarLabel().textProperty().unbind();
        zoomSlider.setValue(0);

        taskMLoading = new MediaLoadingTask(fullMediaList, factory, sPath, mainController, mediaQTYLabel, sortOrderComboBox.getSelectionModel().getSelectedItem(), metadataController, this);
        taskMLoading.setOnRunning((t) -> {
            factory.setListFilesActive(true);
            mediaQTYLabel.setText(I18n.t("lighttable.noMediaQty"));
            mainController.getStatusLabelLeft().setVisible(true);
            mainController.getProgressPane().setVisible(true);
        });
        taskMLoading.setOnSucceeded((WorkerStateEvent t) -> {
            resumeBackground(t);
            mainController.getProgressbar().progressProperty().unbind();
            mainController.getProgressbarLabel().textProperty().unbind();
            mainController.getStatusLabelRight().textProperty().unbind();
            mainController.getStatusLabelLeft().setVisible(false);
            mainController.getProgressbarLabel().setText("");
            mainController.getProgressPane().setVisible(false);
            mainController.getStatusLabelLeft().setText("");
            //sort media List
            mainController.getStatusLabelRight().setText(I18n.t("lighttable.sorting"));
            if (repairOrphanedStacks()) {
                // stack fields are not in the list's extractor: filter again
                filteredMediaList.setPredicate(standardFilter().and(filterDeleted(showDeletedButton.isSelected())));
            }
            setDefaultSorting();
            mainController.getStatusLabelRight().setText(I18n.t("lighttable.sortingFinished"));
            factory.setListFilesActive(false);
            imageGrid.requestLayout();
            taskMLoading.saveCacheToDisk();
        });
        taskMLoading.setOnCancelled(this::resumeBackground);
        taskMLoading.setOnFailed((t2) -> {
            resumeBackground(t2);
            Logger.getLogger(LighttableController.class.getName()).log(Level.SEVERE, null, t2.getSource().getException());
            mainController.getProgressbar().progressProperty().unbind();
            mainController.getProgressbarLabel().textProperty().unbind();
            mainController.getProgressPane().setVisible(false);
            mainController.getStatusLabelLeft().setVisible(false);
            mainController.getStatusLabelRight().setVisible(false);
        });
        taskMLoading.setOnScheduled((t) -> {
            imageGrid.requestFocus();
            imageGrid.setCellFactory(factory);
            imageGrid.requestFocus();
            mainController.getStatusLabelRight().textProperty().bind(taskMLoading.messageProperty());
            mainController.getProgressbarLabel().textProperty().bind(taskMLoading.titleProperty());
            mainController.getProgressPane().setVisible(true);
            mainController.getStatusLabelLeft().setVisible(true);
        });
        executorParallel.submit(taskMLoading);
        //executorSchedule.schedule(taskMLoading, 50, TimeUnit.MILLISECONDS);
        watchSlowLoading(taskMLoading, sPath);
        this.mainController.getTaskProgressView().getTasks().add(taskMLoading);
        imageGrid.setOnKeyPressed((t) -> {
            // only the keys handled here are consumed: the others (e.g. the menu
            // accelerators for rotate left/right) must reach the scene
            if (keyCombinationMetaC.match(t)) {
                // same as the copy button: full paths, sidecars, original
                // names for files of a photo library
                copyAction();
                t.consume();
                return;
            }
            if (keyCombinationMetaA.match(t)) {
                fullMediaList.forEach((mediafile) -> {
                    factory.getSelectionModel().add(mediafile);
                });
                t.consume();
                return;
            }
            if (t.isShortcutDown() || t.isAltDown() || t.isControlDown() || t.isMetaDown()) {
                return;
            }
            switch (t.getCode()) {
                case RIGHT -> selectNextImageInGrid();
                case LEFT -> selectPreviousImageInGrid();
                case X, B -> bookmarkSelection();
                case BACK_SPACE, DELETE -> deleteAction();
                default -> {
                    return;
                }
            }
            t.consume();
        });
        imageGrid.setOnDragDetected((t) -> {
            /* drag was detected, start a drag-and-drop gesture*/
            // files of a photo library may only be copied: a move (the default
            // of Finder/Explorer on the same volume) would take them out of the library
            Dragboard db = Libraries.isReadOnly(selectedPath)
                    ? imageGrid.startDragAndDrop(TransferMode.COPY)
                    : imageGrid.startDragAndDrop(TransferMode.ANY);
            final ClipboardContent content = new ClipboardContent();
            Set<File> fileSet = new LinkedHashSet<>();
            Set<MediaFile> selection = factory.getSelectionModel().getSelection();
            // the dragboard must be filled here, on the FX thread: no file
            // system access per image (two checks each, slow for big
            // selections and on network shares), the sidecars of the folder are known
            Set<Path> listed = sidecarWatcher != null ? sidecarWatcher.listedSidecars() : null;
            Path watchedFolder = sidecarWatcher != null ? sidecarWatcher.folder().toAbsolutePath().normalize() : null;
            for (MediaFile mediaFile : selection) {
                Path parent = mediaFile.getPathStorage().toAbsolutePath().normalize().getParent();
                if (listed != null && watchedFolder.equals(parent)) {
                    fileSet.add(mediaFile.getPathStorage().toFile());
                    for (Path sidecar : XmpSidecar.knownSidecars(mediaFile.getPathStorage(), listed)) {
                        fileSet.add(sidecar.toFile());
                    }
                } else {
                    addWithSidecars(fileSet, mediaFile);
                }
            }
            content.putFiles(new ArrayList<>(fileSet));
            db.setContent(content);
            t.consume();
        });
        imageGrid.setOnDragOver((t) -> {
            t.acceptTransferModes(TransferMode.COPY);
            t.consume();
        });
        imageGrid.setOnDragDropped((t) -> {
            Dragboard db = t.getDragboard();
            boolean success = false;
            if (db.hasFiles() && !Libraries.isReadOnly(sPath)) {
                List<File> files = db.getFiles();
                MediaLoadingTaskFiles taskMLoadingFiles = new MediaLoadingTaskFiles(files, fullMediaList, factory, sPath, mainController, mediaQTYLabel, sortOrderComboBox.getSelectionModel().getSelectedItem(), metadataController);
                executorParallel.submit(taskMLoadingFiles);
                taskMLoadingFiles.setOnFailed((tf) -> {
                    Logger.getLogger(LighttableController.class.getName()).log(Level.SEVERE, null, tf.getSource().getException());
                    mainController.getProgressbar().progressProperty().unbind();
                    mainController.getProgressbarLabel().textProperty().unbind();
                    mainController.getProgressPane().setVisible(false);
                    mainController.getStatusLabelLeft().setVisible(false);
                });
                taskMLoadingFiles.setOnSucceeded((tc) -> {
                    mainController.getStatusLabelLeft().setVisible(false);
                    mainController.getProgressPane().setVisible(false);
                    filteredMediaList.setPredicate(standardFilter().and(filterDeleted(showDeletedButton.isSelected())));
                    sortedMediaList.setComparator(filenameComparator);
                    mainController.getProgressbar().progressProperty().unbind();
                    mainController.getProgressbarLabel().textProperty().unbind();
                    mainController.getStatusLabelRight().textProperty().unbind();
                    util.hideNodeAfterTime(mainController.getStatusLabelRight(), 2, true);
                    sortOrderComboBox.setDisable(false);
                    mainController.getStatusLabelRight().setText(I18n.t("lighttable.loadingFinished"));
                    util.hideNodeAfterTime(mainController.getStatusLabelRight(), 2, true);
                    mainController.getProgressPane().setVisible(false);
                    mainController.getStatusLabelLeft().setText("");
                });
                success = true;
            }
            t.setDropCompleted(success);
            t.consume();
        });
        if (zoomListener != null) {
            zoomSlider.valueProperty().removeListener(zoomListener);
        }
        zoomListener = (ObservableValue<? extends Number> ov, Number t, Number t1) -> {
            imageGrid.setCellWidth(defaultCellWidth + 3 * zoomSlider.getValue());
            imageGrid.setCellHeight(defaultCellHight + 3 * zoomSlider.getValue());
        };
        zoomSlider.valueProperty().addListener(zoomListener);
        imageGrid.setOnMouseClicked((t) -> {
            if (factory.getSelectionModel().selectionCount() > 1) {
                factory.getSelectionModel().clear();
            }
        });
        /*imageGrid.setOnScroll(new EventHandler<ScrollEvent>() {
            private SmoothishTransition transition;

            @Override
            public void handle(ScrollEvent event) {
                double deltaY = BASE_MODIFIER * event.getDeltaY();
                double width = imageGrid.getBoundsInLocal().getWidth();
                double vvalue = imageGrid.getVvalue();
                Interpolator interp = Interpolator.LINEAR;
                transition = new SmoothishTransition(transition, deltaY) {
                    @Override
                    protected void interpolate(double frac) {
                        double x = interp.interpolate(vvalue, vvalue + -deltaY * getMod() / width, frac);
                        imageGrid.setVvalue(x);
                    }
                };
                transition.play();
            }
        });*/
    }

    /**
     * Repairs stacks that cannot be shown: the lighttable shows a stack by its
     * photo at position 1, so a stack without one hides all its photos (e.g.
     * after the first photo lost its stack). The photos are numbered again
     * from 1 in their order; a stack with a single photo, or a photo without
     * stack name, is dissolved. Changed files are saved in the background.
     * JavaFX thread, after the folder was loaded.
     *
     * @return true if a file was changed
     */
    private boolean repairOrphanedStacks() {
        java.util.Map<String, List<MediaFile>> stacks = new java.util.HashMap<>();
        List<MediaFile> changed = new ArrayList<>();
        synchronized (fullMediaList) {
            for (MediaFile m : fullMediaList) {
                if (!m.isStacked()) {
                    continue;
                }
                if (m.getStackName().isBlank()) {
                    unstack(m);
                    changed.add(m);
                } else {
                    stacks.computeIfAbsent(m.getStackName(), k -> new ArrayList<>()).add(m);
                }
            }
        }
        for (List<MediaFile> stack : stacks.values()) {
            if (stack.size() == 1) {
                unstack(stack.get(0));
                changed.add(stack.get(0));
                continue;
            }
            if (stack.stream().anyMatch(m -> m.getStackPos() == 1)) {
                continue;
            }
            stack.sort(java.util.Comparator.comparingInt(MediaFile::getStackPos)
                    .thenComparing(MediaFile::getName));
            for (int i = 0; i < stack.size(); i++) {
                stack.get(i).setStackPos(i + 1);
            }
            changed.addAll(stack);
        }
        for (MediaFile m : changed) {
            Logger.getLogger(LighttableController.class.getName()).log(Level.INFO,
                    "Repaired stack of {0}: stacked={1}, pos={2}", new Object[]{m.getName(), m.isStacked(), m.getStackPos()});
            executorParallel.submit(m::saveEdits);
        }
        return !changed.isEmpty();
    }

    private static void unstack(MediaFile m) {
        m.setStacked(false);
        m.setStackName(null);
        m.setStackPos(-1);
    }

    public void setDefaultSorting() {
        sortOrderComboBox.setDisable(false);
        // the lists already have this filter and order unless it was changed
        // while loading: setting them again filters and sorts all items again
        if (filteredMediaList.getPredicate() != loadPredicate) {
            filteredMediaList.setPredicate(standardFilter().and(filterDeleted(showDeletedButton.isSelected())));
        }
        if (sortedMediaList.getComparator() != filenameComparator) {
            sortedMediaList.setComparator(filenameComparator);
        }
    }

    /**
     * selects the next image
     *
     * @param idx option parameter - if provided it it selects an the next item
     * based on the provided index-1
     */
    public void selectPreviousImageInGrid(int... idx) {
        int actIndex = -1;
        if (idx.length == 0) {
            actIndex = sortedMediaList.indexOf(factory.getSelectedMediaItem());
        } else {
            actIndex = idx[0] - 1;
        }
        actIndex = actIndex - 1;
        if (actIndex >= 0) {
            MediaGridCell nextCell = factory.getMediaCellForMediaFile(sortedMediaList.get(actIndex));
            if (nextCell != null) {
                nextCell.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0,
                        0, 0, 0, MouseButton.PRIMARY, 1, false, false, false, false,
                        false, false, false, false, false, true, null));
                factory.oneRowUp(nextCell, imageGrid.getCellHeight());
                nextCell.requestLayout();
                nextCell.requestFocus();
            }
        }
    }

    /**
     * selects the next image
     *
     * @param idx option parameter - if provided it it selects an the next item
     * based on the provided index-1
     */
    public void selectNextImageInGrid(int... idx) {
        int actIndex = -1;
        if (idx.length == 0) {
            actIndex = sortedMediaList.indexOf(factory.getSelectedMediaItem());
        } else {
            actIndex = idx[0] - 1;
        }
        actIndex = actIndex + 1;
        if (actIndex < sortedMediaList.size()) {
            MediaGridCell nextCell = factory.getMediaCellForMediaFile(sortedMediaList.get(actIndex));
            if (nextCell != null) {
                nextCell.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0,
                        0, 0, 0, MouseButton.PRIMARY, 1, false, false, false, false,
                        false, false, false, false, false, true, null));
                factory.oneRowDown(nextCell, imageGrid.getCellHeight());
                nextCell.requestLayout();
                nextCell.requestFocus();
            }
        }
    }

    /**
     * Diagnostics: if the folder takes long, writes what all threads do to
     * slow-load.log (see ThreadDump), a few times while it lasts.
     */
    private void watchSlowLoading(MediaLoadingTask task, Path path) {
        // weak: the timers would keep the photos of every folder opened in the last two minutes in memory
        final WeakReference<MediaLoadingTask> watched = new WeakReference<>(task);
        for (long seconds : new long[]{15, 45, 120}) {
            executorSchedule.schedule(() -> {
                MediaLoadingTask loading = watched.get();
                if (loading != null && loading == taskMLoading && loading.isRunning()) {
                    org.photoslide.ThreadDump.write("Folder " + path + " loading for " + seconds + " s, phase: " + loading.getTitle());
                }
            }, seconds, java.util.concurrent.TimeUnit.SECONDS);
        }
    }

    /** The media list of the current folder is there (or not coming): background work goes on. */
    private void resumeBackground(WorkerStateEvent event) {
        // a cancelled task of the folder before must not resume during the new one
        if (event.getSource() == taskMLoading) {
            BackgroundPause.resume(this);
        }
    }

    public void Shutdown() {
        BackgroundPause.resume(this);
        if (sidecarWatcher != null) {
            sidecarWatcher.stop();
        }
        if (!imageGridPane.getChildren().isEmpty()) {
            imageGridPane.getChildren().remove(0);
        }
        if (taskMLoading != null) {
            taskMLoading.cancel();
        }
        if (factory != null) {
            factory.shutdown();
        }
        if (executorParallel != null) {
            executorParallel.shutdownNow();
        }
        if (executorSchedule != null) {
            executorSchedule.shutdownNow();
        }
        if (executor != null) {
            executor.shutdownNow();
        }
        if (preview != null) {
            preview.shutdown();
        }
        if (framePlayer != null) {
            framePlayer.shutdown();
        }
        faceSaver.shutdown();
    }

    @FXML
    private void rotateLeftButtonAction(ActionEvent event) {
        rotateLeftAction();
    }

    public void rotateLeftAction() {
        turn(-90);
    }

    @FXML
    private void rotateRightButtonAction(ActionEvent event) {
        rotateRightAction();
    }

    public void rotateRightAction() {
        turn(90);
    }

    /** Quarter turn of the selected photo, the same as in the editor (saves, thumbnails, history). */
    private void turn(double degrees) {
        MediaFile item = factory == null ? null : factory.getSelectedMediaItem();
        if (item == null) {
            return;
        }
        EditHistory.of(item);
        EditPipeline.turn(item, degrees);
        historyFile = item;
        bindFitToRotation(item.getRotationAngleProperty().get());
        imageGrid.requestFocus();
    }

    /** Fits the image view into the pane, swapped for a quarter turn. */
    public void bindFitToRotation(double angle) {
        imageView.fitWidthProperty().unbind();
        imageView.fitHeightProperty().unbind();
        boolean quarter = EditPipeline.normalizedAngle(angle) % 180 != 0;
        imageView.fitWidthProperty().bind(quarter ? stackPane.heightProperty() : stackPane.widthProperty());
        imageView.fitHeightProperty().bind(quarter ? stackPane.widthProperty() : stackPane.heightProperty());
    }

    @FXML
    private void rateButtonAction(ActionEvent event) {
        rateAction();
    }

    public void rateAction() {
        final MediaFile item = factory.getSelectedCell().getItem();
        EditHistory.of(item);
        PopOver popOver = new PopOver();
        popOver.setDetachable(false);
        popOver.setAnimated(true);
        Rating rate = new Rating();
        rate.setMax(5);
        rate.setRating(0);
        VBox box = new VBox(rate);
        box.setAlignment(Pos.CENTER);
        popOver.setContentNode(box);
        popOver.setArrowLocation(PopOver.ArrowLocation.BOTTOM_CENTER);
        popOver.setFadeInDuration(new Duration(100));
        rate.ratingProperty().addListener((o) -> {
            rate.ratingProperty().unbindBidirectional(factory.getSelectedCell().getItem().getRatingProperty());
            popOver.hide();
        });
        popOver.setOnHidden((t) -> {
            recordStep(item, null);
            savingMediaFileEdits(item);
        });
        rate.ratingProperty().bindBidirectional(factory.getSelectedCell().getItem().getRatingProperty());
        popOver.show(rateButton);
    }

    /** True if the mouse is over the shown, enabled rating stars (scale and translation included). */
    private boolean isOverRatingControl(MouseEvent t) {
        if (!ratingControl.isVisible() || !infoPane.isVisible() || ratingControl.isDisabled()) {
            return false;
        }
        Point2D local = ratingControl.sceneToLocal(t.getSceneX(), t.getSceneY());
        return local != null && ratingControl.getLayoutBounds().contains(local);
    }

    @FXML
    private void deleteButtonAction(ActionEvent event) {
        deleteAction();
    }

    public void deleteAction() {
        final int idx = fullMediaList.indexOf(factory.getSelectedCell().getItem());
        final MediaFile item = fullMediaList.get(idx);
        EditHistory.of(item);
        item.setDeleted(true);
        recordStep(item, I18n.t("history.delete"));
        hideDetail();
        savingMediaFileEdits(item);
    }

    private void hideDetail() {
        imageView.setImage(null);
        if (framePlayer != null) {
            framePlayer.stop();
        }
        getTitleLabel().setVisible(false);
        getCameraLabel().setVisible(false);
        getFilenameLabel().setVisible(false);
        getRatingControl().setVisible(false);
    }

    // ------------------------------------------------------------------
    // history: undo / redo of the steps made here
    // ------------------------------------------------------------------
    /**
     * Called when a media file is selected in the grid, before it can be
     * changed: starts its history, so that the following changes are steps.
     */
    public void mediaFileSelected(MediaFile f) {
        historyFile = null;
        if (f != null) {
            EditHistory.of(f);
        }
        // faces are on: show the faces of the newly selected photo. Later in the event queue, when
        // the grid has handed the file to the preview (it does so after this call)
        if (facesOn && f != facesFile) {
            Platform.runLater(() -> {
                if (facesOn && preview.getFile() != facesFile) {
                    showFaces();
                }
            });
        }
    }

    /** Records the change of the file as a history step; undo and redo follow it. */
    public void recordStep(MediaFile item, String label) {
        EditPipeline.metadataChanged(item, label);
        historyFile = item;
    }

    /** The file undo and redo act on: the one changed last here, else the selected one. */
    public MediaFile historyTarget() {
        if (historyFile != null) {
            return historyFile;
        }
        return factory == null ? null : factory.getSelectedMediaItem();
    }

    public void undoAction() {
        stepHistory(true);
    }

    public void redoAction() {
        stepHistory(false);
    }

    private void stepHistory(boolean back) {
        MediaFile f = historyTarget();
        EditHistory history = f == null ? null : EditHistory.peek(f);
        if (history == null || !(back ? history.canUndo() : history.canRedo())) {
            return;
        }
        cancelCrop();
        if (back) {
            history.undo(f);
        } else {
            history.redo(f);
        }
        filteredMediaList.setPredicate(getStarFilter());       // delete mark or rating may have changed
        boolean selected = factory.getSelectedMediaItem() == f;
        if (f.isDeleted()) {
            if (selected) {
                hideDetail();
            }
        } else if (selected && imageView.getImage() != null) {
            bindFitToRotation(f.getRotationAngleProperty().get());
            preview.setViewport(f.getCropView());
        } else {
            MediaGridCell cell = factory.getMediaCellForMediaFile(f);
            if (cell != null) {
                cell.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0,
                        0, 0, 0, MouseButton.PRIMARY, 1, false, false, false, false,
                        false, false, false, false, false, true, null));
            }
        }
        historyFile = f;
    }

    /**
     * Show progressbar during saving
     *
     * @param item media items to be saved
     */
    private void savingMediaFileEdits(final MediaFile item) {
        final int sIdx = sortedMediaList.indexOf(factory.getSelectedCell().getItem());
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                item.saveEdits();
                return true;
            }
        };
        task.setOnScheduled((t) -> {
            mainController.getProgressPane().setVisible(true);
            mainController.getProgressbar().setVisible(true);
            mainController.getProgressbarLabel().setText(I18n.t("lighttable.savingEdits"));
            mainController.getProgressbar().setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
        });
        task.setOnSucceeded((t) -> {
            mainController.getProgressPane().setVisible(false);
            MediaFile changed = historyFile;
            selectNextImageInGrid(sIdx);
            historyFile = changed;          // undo still goes to the changed file
        });
        Thread.ofVirtual().start(task);
    }

    @FXML
    private void stackButtonAction(ActionEvent event) {
        if (stackAnimator != null && stackAnimator.isRunning()) {
            return;
        }
        if (stackButton.getText().equalsIgnoreCase(I18n.t("browserLighttable.stack"))) {
            List<MediaFile> members = new ArrayList<>(factory.getSelectionModel().getSelection());
            if (members.isEmpty()) {
                return;
            }
            String fileName = members.get(0).getPathStorage().toFile().getName();
            String stackName = fileName.substring(0, fileName.lastIndexOf("."));
            // the photos slide into the first one, then the stack is made
            stackAnimator.collapse(members.get(0), members, () -> {
                AtomicInteger i = new AtomicInteger(0);
                for (MediaFile mediaF : members) {
                    mediaF.setStacked(true);
                    mediaF.setStackName(stackName);
                    mediaF.setStackPos(i.addAndGet(1));
                    savingMediaFileEdits(mediaF);
                }
                filteredMediaList.setPredicate(standardFilter());
            });
        } else {
            MediaFile top = factory.getSelectedMediaItem();
            String stackname = top.getStackName();
            List<MediaFile> stackList = new ArrayList<>(fullMediaList.filtered(mFile -> mFile.getStackName().equalsIgnoreCase(stackname)));
            // the stack is dissolved, then the photos slide out to their places
            stackAnimator.expand(top, stackList, () -> {
                stackList.forEach((mediaFile) -> {
                    mediaFile.setStackPos(-1);
                    mediaFile.setStackName(null);
                    mediaFile.setStacked(false);
                    savingMediaFileEdits(mediaFile);
                });
                filteredMediaList.setPredicate(standardFilter());
                stackButton.setText(I18n.t("browserLighttable.stack"));
            });
        }
    }

    @FXML
    public void cropButtonAction(ActionEvent event) {
        cropAction();

    }

    /** Starts the crop mode on the shown photo, or applies the frame if it is active. */
    public void cropAction() {
        if (cropOverlay.mode() == CropRotateOverlay.Mode.CROP) {
            cropOverlay.commit();
            return;
        }
        MediaFile item = factory == null || factory.getSelectedCell() == null ? null : factory.getSelectedCell().getItem();
        Image16 source = preview.getSource();
        if (item == null || item.getMediaType() != MediaFile.MediaTypes.IMAGE || preview.getFile() != item || source == null) {
            return;
        }
        EditHistory.of(item);
        if (facesOn) {
            facesButton.setSelected(false);
            stopFaces();
        }
        croppedFile = item;
        infoPane.setDisable(true);
        optionPane.setDisable(true);
        preview.setViewport(null);                  // the frame needs the whole photo
        cropOverlay.startCrop(item.getCropView(), this::finishCrop, this::cancelCrop);
        cropAspect.getSelectionModel().select(CropAspect.initial(item.getCropView(), source.width(), source.height(),
                CropAspect.isQuarter(item.getRotationAngleProperty().get())));
        cropOverlay.setAspect(cropRatio());
        cropBar.setVisible(true);
    }

    /** Frame ratio of the chosen aspect for the photo being cropped (0 = free). */
    private double cropRatio() {
        Image16 source = preview.getSource();
        if (croppedFile == null || source == null) {
            return 0;
        }
        return CropAspect.frameRatio(cropAspect.getSelectionModel().getSelectedIndex(), source.width(), source.height(),
                CropAspect.isQuarter(croppedFile.getRotationAngleProperty().get()));
    }

    private void finishCrop(Rectangle2D crop) {
        MediaFile item = croppedFile;
        endCrop();
        if (item == null) {
            return;
        }
        if (!java.util.Objects.equals(crop, item.getCropView())) {
            item.setCropView(crop);
            EditPipeline.filtersChanged(item, crop == null ? I18n.t("history.resetCrop") : I18n.t("history.crop"));
            historyFile = item;
        }
        if (preview.getFile() == item) {
            preview.setViewport(crop);
        }
    }

    /** Leaves the crop mode without changing the crop (Esc, or another photo is selected). */
    public void cancelCrop() {
        MediaFile item = croppedFile;
        if (cropOverlay.mode() == CropRotateOverlay.Mode.NONE) {
            return;
        }
        endCrop();
        if (item != null && preview.getFile() == item) {
            preview.setViewport(item.getCropView());
        }
    }

    private void endCrop() {
        cropOverlay.stop();
        cropBar.setVisible(false);
        infoPane.setDisable(false);
        optionPane.setDisable(false);
        croppedFile = null;
        imageGrid.requestFocus();
    }

    public boolean isCropping() {
        return cropOverlay.mode() != CropRotateOverlay.Mode.NONE;
    }

    /** Aspect ratio, reset and apply over the photo while cropping. */
    private HBox createCropBar() {
        cropAspect = CropAspect.comboBox();
        cropAspect.setOnAction(e -> cropOverlay.setAspect(cropRatio()));
        Label label = new Label(I18n.t("crop.aspectRatio"));
        Button reset = new Button("Whole photo", new FontIcon("fa-expand"));
        reset.setOnAction(e -> cropOverlay.resetCrop());
        Button cancel = new Button(I18n.t("common.cancel"));
        cancel.setOnAction(e -> cancelCrop());
        Button apply = new Button("Apply", new FontIcon("fa-check"));
        apply.setOnAction(e -> cropOverlay.commit());
        HBox bar = new HBox(8, label, cropAspect, reset, cancel, apply);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6, 10, 6, 10));
        bar.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        bar.setStyle("-fx-background-color: rgba(40,40,40,0.85); -fx-background-radius: 6;");
        StackPane.setAlignment(bar, Pos.TOP_CENTER);
        StackPane.setMargin(bar, new Insets(8));
        bar.setVisible(false);
        return bar;
    }

    public HBox getImageStackPane() {
        return imageStackPane;
    }

    public ImageView getImageView() {
        return imageView;
    }

    /**
     * Decodes the shown image again from disk, e.g. after the RAW settings
     * were changed.
     */
    @FXML
    private void reloadImageAction(ActionEvent event) {
        if (preview.getFile() == null) {
            return;
        }
        imageProgress.progressProperty().unbind();
        imageProgress.setProgress(0);
        imageProgress.setVisible(true);
        preview.reload();
    }

    /**
     * Reloads the edits of the shown media files when their XMP sidecars are
     * changed or deleted by another program while the folder is open.
     */
    private void startSidecarWatcher(Path folder) {
        if (sidecarWatcher != null) {
            sidecarWatcher.stop();
            sidecarWatcher = null;
        }
        if (Libraries.isVirtual(folder)) {
            // the sidecars of a photo library are only written by PhotoSlide
            return;
        }
        final ObservableList<MediaFile> list = fullMediaList;
        sidecarWatcher = new SidecarWatcher(folder, sidecar -> {
            Path key = sidecar.toAbsolutePath().normalize();
            List<MediaFile> matches = new ArrayList<>();
            synchronized (list) {
                for (MediaFile m : list) {
                    if (m.getEditFilePath().toAbsolutePath().normalize().equals(key)) {
                        matches.add(m);
                    }
                }
            }
            return matches;
        }, (m, sidecar) -> {
            // reading the sidecar may take a while (network share): not on the FX thread
            m.reloadEditsAsync(() -> {
                EditPipeline.editsReloaded(m);
                if (factory != null && factory.getSelectedMediaItem() == m && !isCropping()) {
                    // the crop is in pixels of the original; the preview scales it to the shown image
                    preview.setViewport(m.getCropView());
                }
            });
        });
        sidecarWatcher.start();
    }

    /**
     * @return the 16 bit pipeline that fills the image view
     */
    public ImagePreview16 getPreview() {
        return preview;
    }

    /** @return the frame bar of the preview (animations, pages) */
    public org.photoslide.editormedia.FramePlayer getFramePlayer() {
        return framePlayer;
    }

    public MediaView getMediaView() {
        return mediaView;
    }

    public FontIcon getPlayIcon() {
        return playIcon;
    }

    public ProgressIndicator getImageProgress() {
        return imageProgress;
    }

    public StackPane getInvalidStackPane() {
        return invalidStackPane;
    }

    public Label getTitleLabel() {
        return titleLabel;
    }

    public Label getCameraLabel() {
        return cameraLabel;
    }

    public Label getFilenameLabel() {
        return filenameLabel;
    }

    public Rating getRatingControl() {
        return ratingControl;
    }

    public ToolBar getDetailToolbar() {
        return detailToolbar;
    }

    public VBox getOptionPane() {
        return optionPane;
    }

    public MediaGridCellFactory getFactory() {
        return factory;
    }

    public ObservableList<MediaFile> getFullMediaList() {
        return fullMediaList;
    }

    public MediaFilenameComparator getFilenameComparator() {
        return filenameComparator;
    }

    public FilteredList<MediaFile> getFilteredMediaList() {
        return filteredMediaList;
    }

    public SortedList<MediaFile> getSortedMediaList() {
        return sortedMediaList;
    }

    public VBox getInfoPane() {
        return infoPane;
    }

    public ComboBox<String> getSortOrderComboBox() {
        return sortOrderComboBox;
    }

    @FXML
    private void selectSortOrderAction(ActionEvent event) {
        // a capture time read still running would keep the progressbar bound
        if (taskSortRead != null && taskSortRead.isRunning()) {
            taskSortRead.cancel();
        }
        mainController.getProgressbar().progressProperty().unbind();
        mainController.getProgressbarLabel().textProperty().unbind();
        if (sortOrderComboBox.getSelectionModel().getSelectedItem().equalsIgnoreCase(I18n.t("lighttable.sort.captureTime"))) {
            if (taskMLoading.isRunning() == true) {
                taskMLoading.cancel();
                setSelectedPath(selectedPath);
            } else {
                mainController.getStatusLabelLeft().setVisible(true);
                mainController.getStatusLabelLeft().setText(I18n.t("lighttable.sortingShort"));
                mainController.getProgressPane().setVisible(true);
                mainController.getProgressbar().setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);

                Task<Boolean> taskMeta = new Task<>() {
                    @Override
                    protected Boolean call() throws IOException {
                        int total = fullMediaList.size();
                        metadataController.readRecordTimes(this, fullMediaList, (n) -> {
                            updateProgress(n, total);
                            updateMessage(I18n.t("lighttable.readRecordTime", n, total));
                        });
                        return true;
                    }
                };
                taskMeta.setOnSucceeded((t) -> {
                    try {
                        sortedMediaList.setComparator(Comparator.comparing(MediaFile::getRecordTime));
                    } catch (NullPointerException e) {
                        sortOrderComboBox.getSelectionModel().clearSelection(0);
                    }
                    mainController.getProgressPane().setVisible(false);
                    mainController.getStatusLabelLeft().setText("");
                    mainController.getProgressbar().progressProperty().unbind();
                    mainController.getProgressbarLabel().textProperty().unbind();
                    // the capture times are kept in the cache: the next sort reads no file
                    if (taskMLoading != null) {
                        taskMLoading.saveCacheToDisk();
                    }
                });
                taskMeta.setOnFailed((t) -> {
                    mainController.getProgressPane().setVisible(false);
                    mainController.getStatusLabelLeft().setText("");
                    mainController.getProgressbar().progressProperty().unbind();
                    mainController.getProgressbarLabel().textProperty().unbind();
                });
                mainController.getProgressbar().progressProperty().unbind();
                mainController.getProgressbar().progressProperty().bind(taskMeta.progressProperty());
                mainController.getProgressbarLabel().textProperty().unbind();
                mainController.getProgressbarLabel().textProperty().bind(taskMeta.messageProperty());
                taskMeta.setOnCancelled((t) -> {
                    mainController.getProgressPane().setVisible(false);
                    mainController.getStatusLabelLeft().setText("");
                });
                taskSortRead = taskMeta;
                executor.submit(taskMeta);
                mainController.getTaskProgressView().getTasks().add(taskMeta);
            }
        }
        if (sortOrderComboBox.getSelectionModel().getSelectedItem().equalsIgnoreCase(I18n.t("lighttable.sort.filename"))) {
            if (taskMLoading.isRunning() == true) {
                taskMLoading.cancel();
                setSelectedPath(selectedPath);
            } else {
                sortedMediaList.setComparator(filenameComparator);
            }
        }
        if (sortOrderComboBox.getSelectionModel().getSelectedItem().equalsIgnoreCase(I18n.t("lighttable.sort.creationTime"))) {
            if (taskMLoading.isRunning() == true) {
                taskMLoading.cancel();
                setSelectedPath(selectedPath);
            } else {
                // times not read yet need one file access each: read them first in
                // the background, the comparator then reads no file on the FX thread
                final List<MediaFile> files = new ArrayList<>(fullMediaList);
                Task<Boolean> taskTimes = new Task<>() {
                    @Override
                    protected Boolean call() {
                        int n = 0;
                        for (MediaFile m : files) {
                            if (isCancelled()) {
                                return false;
                            }
                            try {
                                m.getCreationTime();
                            } catch (IOException ex) {
                                Logger.getLogger(LighttableController.class.getName()).log(Level.FINE, null, ex);
                            }
                            updateProgress(++n, files.size());
                        }
                        return true;
                    }
                };
                taskTimes.setOnSucceeded((t) -> {
                    Comparator<MediaFile> comparing = Comparator.comparing((MediaFile m) -> {
                        try {
                            return m.getCreationTime();
                        } catch (IOException ex) {
                            return null;
                        }
                    }, Comparator.nullsLast(Comparator.naturalOrder()));
                    sortedMediaList.setComparator(comparing);
                });
                taskSortRead = taskTimes;
                executor.submit(taskTimes);
            }
        }
    }

    public StackPane getStackPane() {
        return stackPane;
    }

    @FXML
    private void copyButtonAction(ActionEvent event) {
        copyAction();
    }

    @FXML
    private void pasteButtonAction(ActionEvent event) {
        pastAction();
    }

    /** LightZone's "Copy Tools": the tools of the selected photo. */
    @FXML
    private void copyToolsButtonAction(ActionEvent event) {
        MediaFile item = factory == null ? null : factory.getSelectedMediaItem();
        if (item == null || item.getMediaType() != MediaFile.MediaTypes.IMAGE) {
            return;
        }
        java.util.List<org.photoslide.imageops.AbstractImageFilter> tools
                = org.photoslide.editortools.ToolDialogs.toolsOf(item);
        if (tools.isEmpty()) {
            org.photoslide.editortools.ToolDialogs.inform(copyToolsButton, I18n.t("tools.noToolsToCopy"));
            return;
        }
        java.util.List<org.photoslide.imageops.AbstractImageFilter> chosen
                = org.photoslide.editortools.ToolDialogs.chooseTools(copyToolsButton, I18n.t("tools.copy"), tools);
        if (!chosen.isEmpty()) {
            org.photoslide.editpipeline.ToolClipboard.copy(item, chosen);
        }
    }

    /** Menu of the styles by category (LightZone's "Apply Style" in the browser). */
    private void buildStyleMenu() {
        applyStyleButton.getItems().clear();
        for (java.util.Map.Entry<String, java.util.List<org.photoslide.imageops.Styles.Style>> e
                : org.photoslide.imageops.Styles.byCategory().entrySet()) {
            javafx.scene.control.Menu category = new javafx.scene.control.Menu(e.getKey());
            for (org.photoslide.imageops.Styles.Style style : e.getValue()) {
                javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(style.name());
                item.setOnAction(a -> applyStyleToSelection(style));
                category.getItems().add(item);
            }
            applyStyleButton.getItems().add(category);
        }
    }

    /** Adds the tools of the style to the marked photos (or the selected one). */
    private void applyStyleToSelection(org.photoslide.imageops.Styles.Style style) {
        if (factory == null) {
            return;
        }
        java.util.List<MediaFile> targets = new java.util.ArrayList<>(factory.getSelectionModel().getSelection());
        if (targets.isEmpty() && factory.getSelectedMediaItem() != null) {
            targets.add(factory.getSelectedMediaItem());
        }
        targets.removeIf(m -> m.getMediaType() != MediaFile.MediaTypes.IMAGE || m.getLoadingError());
        if (targets.isEmpty()) {
            org.photoslide.editortools.ToolDialogs.inform(applyStyleButton, I18n.t("browserLighttable.applyStyleNone"));
            return;
        }
        if (targets.size() > 1 && !org.photoslide.editortools.ToolDialogs.confirm(applyStyleButton,
                I18n.t("browserLighttable.applyStyleConfirm", style.name(), targets.size()))) {
            return;
        }
        for (MediaFile m : targets) {
            org.photoslide.imageops.Styles.apply(m, style);
        }
    }


    /** The marked photos, or the selected one if none is marked. */
    private java.util.List<MediaFile> markedOrSelected() {
        java.util.List<MediaFile> l = new java.util.ArrayList<>();
        if (factory == null) {
            return l;
        }
        l.addAll(factory.getSelectionModel().getSelection());
        if (l.isEmpty() && factory.getSelectedMediaItem() != null) {
            l.add(factory.getSelectedMediaItem());
        }
        return l;
    }

    /** LightZone's "Show in folder" (menu Media file): the marked photos in the Finder / Explorer. */
    public void revealMarked(javafx.scene.Node owner) {
        java.util.List<MediaFile> l = markedOrSelected();
        if (l.isEmpty()) {
            org.photoslide.editortools.ToolDialogs.inform(owner, I18n.t("browserLighttable.applyStyleNone"));
            return;
        }
        SharePhotos.reveal(l);
    }

    /**
     * LightZone's "Send" (Share button of the main window): the marked photos
     * (edited, 2048 px) as attachments of a new email.
     */
    public void mailMarked(javafx.scene.control.Control button) {
        java.util.List<MediaFile> l = markedOrSelected();
        l.removeIf(m -> m.getMediaType() != MediaFile.MediaTypes.IMAGE || m.getLoadingError());
        if (l.isEmpty()) {
            org.photoslide.editortools.ToolDialogs.inform(button, I18n.t("browserLighttable.applyStyleNone"));
            return;
        }
        if (l.size() > 20 && !org.photoslide.editortools.ToolDialogs.confirm(button,
                I18n.t("browserLighttable.mailMany", l.size()))) {
            return;
        }
        button.setDisable(true);
        button.getScene().setCursor(javafx.scene.Cursor.WAIT);
        SharePhotos.mail(l, button, () -> {
            button.setDisable(false);
            if (button.getScene() != null) {
                button.getScene().setCursor(javafx.scene.Cursor.DEFAULT);
            }
        });
    }

    /** LightZone's "Paste Tools": on top of the tools of all selected photos. */
    @FXML
    private void pasteToolsButtonAction(ActionEvent event) {
        if (factory == null) {
            return;
        }
        java.util.List<MediaFile> targets = new java.util.ArrayList<>(factory.getSelectionModel().getSelection());
        if (targets.isEmpty() && factory.getSelectedMediaItem() != null) {
            targets.add(factory.getSelectedMediaItem());
        }
        targets.removeIf(m -> m.getMediaType() != MediaFile.MediaTypes.IMAGE || m.getLoadingError());
        if (targets.isEmpty()) {
            return;
        }
        if (targets.size() > 1 && !org.photoslide.editortools.ToolDialogs.confirm(pasteToolsButton,
                I18n.t("tools.pasteConfirm", targets.size()))) {
            return;
        }
        org.photoslide.editpipeline.ToolClipboard.pasteInto(targets);
    }

    public void copyAction() {
        mainController.getStatusLabelLeft().setVisible(true);
        mainController.getStatusLabelLeft().setText(I18n.t("lighttable.copyClipboard"));
        // Snapshot the selection on the FX thread (cheap), then resolve the
        // sidecars off the FX thread: that is one or two file system lookups
        // per image, which blocks the UI for large selections.
        final List<MediaFile> selected = filteredMediaList.stream().filter(MediaFile::isSelected).toList();
        Thread.ofVirtual().start(() -> {
            Set<File> files = new LinkedHashSet<>();
            // files of a photo library are put on the clipboard as copies with
            // their original names (the library stores them under an id)
            Path staging = null;
            Set<String> usedNames = new HashSet<>();
            for (MediaFile mfile : selected) {
                Path file = mfile.getPathStorage();
                if (Libraries.isReadOnly(file)) {
                    try {
                        if (staging == null) {
                            staging = LibraryExport.newStagingFolder();
                        }
                        for (Path copied : LibraryExport.copyWithOriginalName(file, mfile.getDisplayName(),
                                staging, usedNames, LibraryExport.defaultOptions())) {
                            files.add(copied.toFile());
                        }
                        continue;
                    } catch (IOException ex) {
                        Logger.getLogger(LighttableController.class.getName()).log(Level.WARNING,
                                "Cannot copy " + file + " with its original name", ex);
                    }
                }
                addWithSidecars(files, mfile);
            }
            final List<File> filesForClipboard = new ArrayList<>(files);
            Platform.runLater(() -> {
                final ClipboardContent content = new ClipboardContent();
                content.putFiles(filesForClipboard);
                Clipboard.getSystemClipboard().setContent(content);
                pasteButton.setDisable(Libraries.isReadOnly(selectedPath));
                mainController.getStatusLabelLeft().setText(I18n.t("lighttable.copyClipboardDone"));
                util.hideNodeAfterTime(mainController.getStatusLabelLeft(), 3, true);
            });
        });
    }

    /**
     * Adds the media file and its sidecars (XMP, former .edit file) to the
     * set, so that copying or moving them (clipboard, drag and drop) keeps
     * the edits and metadata. A sidecar shared by RAW and JPG is added once.
     */
    private static void addWithSidecars(Set<File> files, MediaFile mediaFile) {
        files.add(mediaFile.getPathStorage().toFile());
        for (Path sidecar : XmpSidecar.existingSidecars(mediaFile.getPathStorage())) {
            files.add(sidecar.toFile());
        }
    }

    public void pastAction() {
        if (Libraries.isReadOnly(selectedPath)) {
            // nothing is copied into a photo library
            return;
        }
        mainController.getProgressPane().setVisible(true);
        mainController.getStatusLabelLeft().setVisible(true);
        mainController.getStatusLabelLeft().setText(I18n.t("lighttable.pasting"));
        final Clipboard clipboard = Clipboard.getSystemClipboard();
        List<File> clipboardFileList = new ArrayList<>();
        if (clipboard.hasFiles()) {
            clipboardFileList = clipboard.getFiles();
        }
        final List<File> files = clipboardFileList;
        Task<String> pasteTask = new Task<>() {
            @Override
            protected String call() throws Exception {
                int done = 0;
                for (File fileItem : files) {
                    if (this.isCancelled()) {
                        break;
                    }
                    done++;
                    updateProgress(done, files.size());
                    updateMessage("" + done + "/" + files.size());
                    try {
                        Files.copy(fileItem.toPath(), selectedPath.resolve(fileItem.getName()), StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException ex) {
                        Logger.getLogger(LighttableController.class.getName()).log(Level.SEVERE, null, ex);
                    }
                }
                // the clipboard is cleared in onSucceeded: only on the FX thread
                return "Successfully!";
            }

        };
        mainController.getProgressbar().progressProperty().unbind();
        mainController.getProgressbar().progressProperty().bind(pasteTask.progressProperty());
        mainController.getProgressbarLabel().textProperty().unbind();
        mainController.getProgressbarLabel().textProperty().bind(pasteTask.messageProperty());
        pasteTask.setOnFailed((t) -> {
            Logger.getLogger(LighttableController.class.getName()).log(Level.SEVERE, t.getSource().getMessage(), t.getSource().getException());
            mainController.getProgressbarLabel().textProperty().unbind();
            mainController.getProgressbar().progressProperty().unbind();
            mainController.getProgressPane().setVisible(false);
            mainController.getStatusLabelLeft().setVisible(false);
        });
        pasteTask.setOnSucceeded((t) -> {
            clipboard.clear();
            pasteButton.setDisable(true);
            mainController.getProgressbarLabel().textProperty().unbind();
            mainController.getProgressbar().progressProperty().unbind();
            mainController.getProgressPane().setVisible(false);
            mainController.getStatusLabelLeft().setVisible(false);
            mainController.getStatusLabelLeft().setText(I18n.t("lighttable.pastingDone"));
            util.hideNodeAfterTime(mainController.getStatusLabelLeft(), 3, true);
            setSelectedPath(selectedPath);
        });
        if (clipboard.hasFiles()) {
            Thread.ofVirtual().start(pasteTask);
            mainController.getTaskProgressView().getTasks().add(pasteTask);
        } else {
            mainController.getProgressbarLabel().textProperty().unbind();
            mainController.getProgressbar().progressProperty().unbind();
            mainController.getProgressPane().setVisible(false);
            mainController.getStatusLabelLeft().setVisible(false);
        }
    }

    public MainViewController getMainController() {
        return mainController;
    }

    public void resetLightTableView() {
        if (fullMediaList != null) {
            fullMediaList.clear();
        }
    }

    private Predicate<MediaFile> baseFilter() {
        return mFile -> mFile.isStacked() == false;// || mFile.getStackPos() == 1;
    }

    public Predicate<MediaFile> standardFilter() {
        Predicate<MediaFile> filterDeleted = filterDeleted(showDeletedButton.isSelected());
        return baseFilter().and(filterDeleted).or(mFile -> mFile.getStackPos() == 1);
    }

    public Button getRotateLeftButton() {
        return rotateLeftButton;
    }

    public Button getRotateRightButton() {
        return rotateRightButton;
    }

    public Button getRateButton() {
        return rateButton;
    }

    public Button getDeleteButton() {
        return deleteButton;
    }

    public Button getStackButton() {
        return stackButton;
    }

    public Button getCropButton() {
        return cropButton;
    }

    public Button getCopyButton() {
        return copyButton;
    }

    public Button getPasteButton() {
        return pasteButton;
    }

    public void updateSortFiltering() {
        filteredMediaList.setPredicate(standardFilter());
    }

    public void saveSettings() {
        pref.putBoolean("showDeletedButton", showDeletedButton.isSelected());
    }

    public void restoreSettings() {
        boolean aBoolean = pref.getBoolean("showDeletedButton", false);
        showDeletedButton.setSelected(aBoolean);
    }

    private Predicate<MediaFile> filterDeleted(boolean showDeleted) {
        if (showDeleted == false) {
            return mFile -> mFile.isDeleted() == false;
        } else {
            return mFile -> true;
        }
    }

    private Predicate<MediaFile> filterStar(int starRating) {
        switch (starRating) {
            case 5 -> {
                return mFile -> mFile.getRatingProperty().get() == 5;
            }
            case 4 -> {
                return mFile -> mFile.getRatingProperty().get() == 4;
            }
            case 3 -> {
                return mFile -> mFile.getRatingProperty().get() == 3;
            }
            case 2 -> {
                return mFile -> mFile.getRatingProperty().get() == 2;
            }
            case 1 -> {
                return mFile -> mFile.getRatingProperty().get() == 1;
            }
            case 0 -> {
                return mFile -> true;
            }
        }
        return mFile -> true;
    }

    private Predicate<MediaFile> getStarFilter() {
        Predicate<MediaFile> baseFilter = standardFilter().and(filterDeleted(showDeletedButton.isSelected()));
        if (oneStarMenu.isSelected()) {
            baseFilter = baseFilter.and(filterStar(1));
        }
        if (twoStarMenu.isSelected()) {
            baseFilter = baseFilter.and(filterStar(2));
        }
        if (threeStarMenu.isSelected()) {
            baseFilter = baseFilter.and(filterStar(3));
        }
        if (fourStarMenu.isSelected()) {
            baseFilter = baseFilter.and(filterStar(4));
        }
        if (fiveStarMenu.isSelected()) {
            baseFilter = baseFilter.and(filterStar(5));
        }
        return baseFilter;
    }

    @FXML
    private void showDeletedButtonAction(ActionEvent event) {
        filteredMediaList.setPredicate(standardFilter().and(filterDeleted(showDeletedButton.isSelected())));
    }

    @FXML
    private void fiveStarMenuAction(ActionEvent event) {
        filteredMediaList.setPredicate(getStarFilter());
    }

    @FXML
    private void fourStarMenuAction(ActionEvent event) {
        filteredMediaList.setPredicate(getStarFilter());
    }

    @FXML
    private void threeStarMenuAction(ActionEvent event) {
        filteredMediaList.setPredicate(getStarFilter());
    }

    @FXML
    private void twoStarMenuAction(ActionEvent event) {
        filteredMediaList.setPredicate(getStarFilter());
    }

    @FXML
    private void oneStarMenuAction(ActionEvent event) {
        filteredMediaList.setPredicate(getStarFilter());
    }

    @FXML
    private void noStarMenuAction(ActionEvent event) {
        oneStarMenu.setSelected(false);
        twoStarMenu.setSelected(false);
        threeStarMenu.setSelected(false);
        fourStarMenu.setSelected(false);
        fiveStarMenu.setSelected(false);
        noStarMenu.setSelected(false);
        filteredMediaList.setPredicate(standardFilter().and(filterDeleted(showDeletedButton.isSelected())));
    }

    public GridView<MediaFile> getImageGrid() {
        return imageGrid;
    }

    public Button getBookmarkButton() {
        return bookmarkButton;
    }

    @FXML
    private void bookmarkButtonAction(ActionEvent event) {
        bookmarkSelection();
    }

    private void bookmarkSelection() {
        Set<MediaFile> selection = factory.getSelectionModel().getSelection();
        for (MediaFile m : selection) {
            mainController.bookmarkMediaFile(m);
        }
        mainController.saveBookmarksFile();
    }

    public ToggleSwitch getShowPreviewPaneToggle() {
        return showPreviewPaneToggle;
    }

    private void previewPaneAnimation() {
        if (showPreviewPaneToggle.isSelected()) {
            final Timeline timeline = new Timeline();
            timeline.setCycleCount(1);
            timeline.setAutoReverse(false);
            final KeyValue kv = new KeyValue(splitPane.getDividers().get(0).positionProperty(), 0.65);
            final KeyFrame kf = new KeyFrame(Duration.millis(500), kv);
            timeline.getKeyFrames().add(kf);
            final KeyValue kv2 = new KeyValue(zoomSlider.valueProperty(), 0);
            final KeyFrame kf2 = new KeyFrame(Duration.millis(500), kv2);
            timeline.getKeyFrames().add(kf2);
            timeline.play();
            zoomSlider.setValue(0);
        } else {
            final Timeline timeline = new Timeline();
            timeline.setCycleCount(1);
            timeline.setAutoReverse(false);
            final KeyValue kv = new KeyValue(splitPane.getDividers().get(0).positionProperty(), 0.1);
            final KeyFrame kf = new KeyFrame(Duration.millis(500), kv);
            timeline.getKeyFrames().add(kf);
            if (zoomSlider.getValue() < 12) {
                final KeyValue kv2 = new KeyValue(zoomSlider.valueProperty(), 12);
                final KeyFrame kf2 = new KeyFrame(Duration.millis(500), kv2);
                timeline.getKeyFrames().add(kf2);
            }
            timeline.play();
        }
    }

    @FXML
    private void faceRecognitionAction(ActionEvent event) {
        if (facesButton.isSelected()) {
            startFaces();
        } else {
            stopFaces();
        }
    }

    /** Face mode: frames and names over the shown photo; waits for or starts the model download. */
    private void startFaces() {
        if (isCropping()) {
            cancelCrop();
        }
        MediaFile item = preview.getFile();
        if (item == null || item.getMediaType() != MediaFile.MediaTypes.IMAGE) {
            facesButton.setSelected(false);
            return;
        }
        facesOn = true;
        org.photoslide.faces.FaceService service = org.photoslide.faces.FaceService.get();
        if (service.modelsAvailable()) {
            showFaces();
            return;
        }
        // normally downloaded in the background after the start; else (offline then) now,
        // or wait for the running download
        facesButton.setDisable(true);
        imageProgress.progressProperty().unbind();
        imageProgress.setProgress(0);
        imageProgress.setVisible(true);
        service.downloadModels(p -> Platform.runLater(() -> imageProgress.setProgress(p)))
                .whenComplete((v, ex) -> Platform.runLater(() -> {
            imageProgress.setVisible(false);
            facesButton.setDisable(false);
            if (ex != null) {
                facesButton.setSelected(false);
                facesOn = false;
                Alert error = new Alert(Alert.AlertType.ERROR, I18n.t("faces.downloadFailed", rootMessage(ex)), ButtonType.OK);
                error.initOwner(stackPane.getScene().getWindow());
                error.show();
            } else if (facesButton.isSelected()) {
                showFaces();
            }
        }));
    }

    /**
     * Shows the faces of the photo in the preview and searches the ones not
     * known yet. With no photo in the preview (e.g. for a moment while the
     * selection changes, or a video) nothing is shown, but the faces stay on.
     */
    private void showFaces() {
        if (!org.photoslide.faces.FaceService.get().modelsAvailable()) {
            return;                                  // still downloading: shown when the download is done
        }
        faceOverlay.commitEditing();                 // a name being typed belongs to the previous photo
        MediaFile item = preview.getFile();
        if (item == null || item.getMediaType() != MediaFile.MediaTypes.IMAGE) {
            facesFile = null;
            faceOverlay.clear();
            faceBar.setVisible(false);
            return;
        }
        facesFile = item;
        faceAddButton.setSelected(false);
        faceOverlay.setVisible(true);
        faceOverlay.setFaces(item.getFaceRegions());
        faceBar.setVisible(true);
        faceStatus.setText(I18n.t("faces.searching"));
        org.photoslide.faces.FaceService service = org.photoslide.faces.FaceService.get();
        service.names().thenAccept(names -> Platform.runLater(() -> faceOverlay.setNames(names)));
        service.analyze(item).whenComplete((faces, ex) -> Platform.runLater(() -> {
            if (facesFile != item) {
                return;
            }
            if (ex != null) {
                Logger.getLogger(LighttableController.class.getName()).log(Level.WARNING, "Face recognition failed", ex);
                faceStatus.setText(I18n.t("faces.failed", rootMessage(ex)));
                return;
            }
            // names typed meanwhile win over the result
            List<FaceRegion> shown = faceOverlay.getFaces();
            List<FaceRegion> merged = new ArrayList<>();
            for (FaceRegion f : faces) {
                FaceRegion typed = shown.stream().filter(s -> s.x() == f.x() && s.y() == f.y()
                        && s.w() == f.w() && s.h() == f.h()).findFirst().orElse(null);
                merged.add(typed != null && typed.confirmed() ? typed : f);
            }
            faceOverlay.setFaces(merged);
            // only in memory: the sidecar is written when the user names, removes or adds a face
            // (facesChanged); finding the faces again later costs a few milliseconds
            item.setFaceRegions(merged);
            item.setFacesScanned(true);
            updateFaceStatus();
        }));
    }

    private void stopFaces() {
        faceOverlay.commitEditing();
        facesOn = false;
        facesFile = null;
        faceOverlay.clear();
        faceOverlay.setVisible(false);
        faceBar.setVisible(false);
        imageGrid.requestFocus();
    }

    /** The user named, confirmed or removed a face. */
    private void facesChanged(List<FaceRegion> faces) {
        MediaFile item = facesFile;
        if (item == null) {
            return;
        }
        item.setFaceRegions(faces);
        item.setFacesScanned(true);
        saveFaces(item);
        java.util.TreeSet<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        org.photoslide.faces.FaceService.get().names().thenAccept(known -> {
            names.addAll(known);
            faces.stream().filter(f -> f.confirmed() && !f.isUnknown()).forEach(f -> names.add(f.name()));
            Platform.runLater(() -> faceOverlay.setNames(names));
        });
        updateFaceStatus();
    }

    /** The user drew a frame: ask the recognition who it is. */
    private void faceAdded(FaceRegion face) {
        MediaFile item = facesFile;
        if (item == null) {
            return;
        }
        org.photoslide.faces.FaceService.get().suggest(item, face).whenComplete((name, ex) -> Platform.runLater(() -> {
            if (facesFile != item || name == null) {
                return;
            }
            List<FaceRegion> faces = new ArrayList<>(faceOverlay.getFaces());
            int i = faces.indexOf(face);
            if (i >= 0) {
                faces.set(i, face.withName(name, false));
                faceOverlay.setFaces(faces);
                item.setFaceRegions(faces);
                updateFaceStatus();
            }
        }));
    }

    private void saveFaces(MediaFile item) {
        faceSaver.submit(item::saveEdits);
    }

    private void updateFaceStatus() {
        List<FaceRegion> faces = faceOverlay.getFaces();
        long unknown = faces.stream().filter(f -> !f.confirmed()).count();
        faceStatus.setText(I18n.t("faces.status", faces.size(), unknown));
    }

    private static String rootMessage(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }

    /** Status, add and filter over the photo while the faces are shown. */
    private HBox createFaceBar() {
        faceStatus = new Label();
        faceStatus.setStyle("-fx-text-fill: white;");
        faceAddButton = new ToggleButton(I18n.t("faces.add"), new FontIcon("fa-plus"));
        faceAddButton.setTooltip(new javafx.scene.control.Tooltip(I18n.t("faces.addTip")));
        faceAddButton.setOnAction(e -> faceOverlay.setAdding(faceAddButton.isSelected()));
        faceOnlyUnknownButton = new ToggleButton(I18n.t("faces.onlyUnknown"), new FontIcon("fa-question"));
        faceOnlyUnknownButton.setOnAction(e -> faceOverlay.setOnlyUnknown(faceOnlyUnknownButton.isSelected()));
        Button done = new Button(I18n.t("common.done"), new FontIcon("fa-check"));
        done.setOnAction(e -> {
            facesButton.setSelected(false);
            stopFaces();
        });
        HBox bar = new HBox(8, faceStatus, faceAddButton, faceOnlyUnknownButton, done);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6, 10, 6, 10));
        bar.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        bar.setStyle("-fx-background-color: rgba(40,40,40,0.85); -fx-background-radius: 6;");
        StackPane.setAlignment(bar, Pos.TOP_CENTER);
        StackPane.setMargin(bar, new Insets(8));
        bar.setVisible(false);
        return bar;
    }

}
