package org.photoslide.map;

import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.time.Month;
import java.time.format.TextStyle;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.geometry.Pos;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;
import org.controlsfx.control.PopOver;
import org.photoslide.I18n;
import org.photoslide.MainViewController;
import org.photoslide.ViewModule;

/**
 * The map module: all photos of the search index with a GPS position on a 2D
 * map (Gluon Maps / OpenStreetMap) or a 3D globe (WorldWind Reforged), a flag
 * per event that opens its photos, and the route of an event as image.
 */
public class MapViewController implements Initializable, ViewModule {

    private static final Logger LOG = Logger.getLogger(MapViewController.class.getName());

    private MainViewController mainController;
    @FXML
    private BorderPane rootPane;
    @FXML
    private StackPane mapFrame;
    @FXML
    private ToggleGroup viewGroup;
    @FXML
    private ToggleButton view2DButton;
    @FXML
    private ToggleButton view3DButton;
    @FXML
    private Label infoLabel;
    @FXML
    private ProgressIndicator loadingIndicator;

    private Map2DPane map2D;
    private Map3DPane map3D;
    private List<GeoEvent> events = List.of();
    private boolean loaded;
    private Task<List<GeoEvent>> loadTask;
    private PopOver popup;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        map2D = new Map2DPane((event, screenPos) -> showEvent(event, map2D, screenPos));
        map3D = new Map3DPane((event, screenPos) -> showEvent(event, map3D, screenPos));
        map2D.setOnPhotoClicked((photo, screenPos) -> showPhoto(photo, map2D, screenPos));
        map3D.setOnPhotoClicked((photo, screenPos) -> showPhoto(photo, map3D, screenPos));
        map3D.setOnFlyStart(() -> {
            if (popup != null) {
                popup.hide();
            }
        });
        // the globe's imagery credits (WorldWind's own credit display needs AWT),
        // in the margin below the globe, which is a native window above all nodes
        Label credits = new Label();
        // the month of the Blue Marble imagery (season of the photos)
        credits.textProperty().bind(Bindings.createStringBinding(() -> I18n.t("mapView.globeAttribution",
                Month.of(map3D.imageryMonthProperty().get()).getDisplayName(TextStyle.FULL, I18n.locale())),
                map3D.imageryMonthProperty()));
        credits.getStyleClass().add("map-credits");
        credits.setTranslateY(17);
        credits.visibleProperty().bind(map3D.visibleProperty());
        StackPane.setAlignment(credits, Pos.BOTTOM_RIGHT);
        mapFrame.getChildren().addAll(map2D, map3D, credits);
        // one of the two views is always selected
        viewGroup.selectedToggleProperty().addListener((o, oldToggle, newToggle) -> {
            if (newToggle == null) {
                oldToggle.setSelected(true);
            } else {
                updateView();
            }
        });
        updateView();
        rootPane.visibleProperty().addListener((o, oldV, newV) -> update3DShown());
        rootPane.sceneProperty().addListener((o, oldS, newS) -> update3DShown());
    }

    private void updateView() {
        boolean show3D = view3DButton.isSelected();
        map2D.setVisible(!show3D);
        map3D.setVisible(show3D);
        update3DShown();
    }

    /** The globe is a native window: shown only while it is selected and this module is shown. */
    private void update3DShown() {
        boolean shown = rootPane.isVisible() && rootPane.getScene() != null
                && view3DButton.isSelected();
        if (!shown && popup != null && popup.isShowing() && popup.getOwnerNode() == map3D) {
            popup.hide();
        }
        map3D.setShown(shown);
        if (shown && loaded) {
            map3D.setEvents(events);
        }
    }

    @Override
    public void injectMainController(MainViewController mainController) {
        this.mainController = mainController;
    }

    @Override
    public void activate() {
        // the index may have changed since the map was shown last
        reload(!loaded);
        update3DShown();
    }

    @FXML
    private void refreshAction(ActionEvent event) {
        reload(false);
    }

    @FXML
    private void fitAction(ActionEvent event) {
        map2D.fitAll();
        map3D.fitAll(true);
    }

    private void reload(boolean fit) {
        if (loadTask != null && loadTask.isRunning()) {
            return;
        }
        Task<List<GeoEvent>> task = new Task<>() {
            @Override
            protected List<GeoEvent> call() throws Exception {
                return MapDataLoader.load();
            }
        };
        task.setOnSucceeded(e -> {
            events = task.getValue();
            loaded = true;
            int photos = events.stream().mapToInt(ev -> ev.getPhotos().size()).sum();
            infoLabel.setText(I18n.t("mapView.info", photos, events.size()));
            map2D.setEvents(events);
            map3D.setEvents(events);
            if (fit) {
                map2D.fitAll();
                map3D.fitAll();
            }
        });
        task.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Cannot read the GPS positions of the search index", task.getException());
            infoLabel.setText(I18n.t("mapView.loadError"));
        });
        loadingIndicator.visibleProperty().bind(task.runningProperty());
        loadTask = task;
        Thread.ofVirtual().name("map-data").start(task);
    }

    private void showPhoto(GeoPhoto photo, Node owner, Point2D screenPos) {
        if (popup != null && popup.isShowing()) {
            popup.hide();
        }
        popup = PhotoPopup.show(photo, owner, screenPos, mainController);
    }

    private void showEvent(GeoEvent event, Node owner, Point2D screenPos) {
        if (popup != null && popup.isShowing()) {
            popup.hide();
        }
        map2D.showRoute(event);
        map3D.showRoute(event);
        popup = EventPhotosPopup.show(event, owner, screenPos, mainController, this::exportRoute);
    }

    private CompletableFuture<?> exportRoute(GeoEvent event) {
        Window window = rootPane.getScene() != null ? rootPane.getScene().getWindow() : null;
        setStatus(I18n.t("mapView.routeImageCreating", event.getName()));
        CompletableFuture<Path> future;
        try {
            future = RouteImageExporter.export(event, window);
        } catch (RuntimeException ex) {
            future = CompletableFuture.failedFuture(ex);
        }
        return future.whenComplete((file, error) -> Platform.runLater(() -> {
            if (error != null) {
                LOG.log(Level.SEVERE, "Cannot save the route image of " + event.getName(), error);
                setStatus("");
                Alert alert = new Alert(Alert.AlertType.ERROR, I18n.t("mapView.routeImageError", String.valueOf(error.getMessage())));
                alert.getDialogPane().getStylesheets().add(
                        getClass().getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
                if (window != null) {
                    alert.initOwner(window);
                }
                alert.show();
            } else if (file != null) {
                setStatus(I18n.t("mapView.routeImageSaved", file.toString()));
            } else {
                setStatus("");
            }
        }));
    }

    private void setStatus(String text) {
        if (mainController == null) {
            return;
        }
        Label status = mainController.getStatusLabelLeft();
        status.textProperty().unbind();
        status.setText(text);
        status.setVisible(!text.isEmpty());
    }

    @Override
    public String helpTopic() {
        return org.photoslide.help.HelpTopics.MAP;
    }

    @Override
    public void shutdown() {
        if (loadTask != null) {
            loadTask.cancel();
        }
        if (popup != null) {
            popup.hide();
        }
        map3D.shutdown();
    }
}
