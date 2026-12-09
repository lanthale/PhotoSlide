package org.photoslide.map;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.controlsfx.control.GridView;
import org.controlsfx.control.PopOver;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.MainViewController;
import org.photoslide.datamodel.FileTypes;
import org.photoslide.datamodel.MediaFile;

/** The photos of an event in a grid, opened from its flag on the map. */
final class EventPhotosPopup {

    private static final int CHUNK_SIZE = 50;

    private EventPhotosPopup() {
    }

    /**
     * @param owner the 2D map or the globe
     * @param screenPos the foot of the clicked flag, where the popup points to
     * @param exportRoute creates the route image; the button is disabled until it is done
     */
    static PopOver show(GeoEvent event, Node owner, Point2D screenPos, MainViewController mainController,
            Function<GeoEvent, CompletableFuture<?>> exportRoute) {
        PopOver popOver = new PopOver();
        popOver.setDetachable(false);
        popOver.setAnimated(true);
        popOver.setCloseButtonEnabled(true);
        popOver.setAutoHide(true);
        // a click beside the popup closes it and still reaches its target
        // (e.g. "Show all"), instead of only closing it
        popOver.setConsumeAutoHidingEvents(false);
        popOver.setHeaderAlwaysVisible(true);
        popOver.setTitle(event.getName());
        popOver.setFadeInDuration(new Duration(100));

        Label info = new Label(infoText(event));
        info.setStyle("-fx-text-fill: rgba(220,220,220,.9);");
        Label folder = new Label(event.getFolder().toString());
        folder.setStyle("-fx-text-fill: rgba(200,200,200,.6); -fx-font-size: 11px;");

        ObservableList<MediaFile> mediaFiles = FXCollections.observableArrayList(MediaFile.extractor());
        GridView<MediaFile> grid = new GridView<>(mediaFiles);
        MapGridCellFactory factory = new MapGridCellFactory();
        grid.setCellFactory(factory);
        grid.setCellWidth(150);
        grid.setCellHeight(150);
        grid.setHorizontalCellSpacing(4);
        grid.setVerticalCellSpacing(4);
        grid.setPrefSize(800, 480);
        VBox.setVgrow(grid, Priority.ALWAYS);

        ProgressIndicator progress = new ProgressIndicator();
        progress.setMaxSize(22, 22);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button routeButton = new Button(I18n.t("mapView.saveRouteImage"), new FontIcon("ti-map-alt"));
        routeButton.setId("toolbutton");
        routeButton.setTooltip(new Tooltip(I18n.t("mapView.saveRouteImageTooltip")));
        routeButton.setOnAction(e -> {
            routeButton.setDisable(true);
            exportRoute.apply(event).whenComplete((r, t) -> Platform.runLater(() -> routeButton.setDisable(false)));
        });
        HBox bottom = new HBox(8, progress, spacer, routeButton);
        bottom.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(6, info, folder, grid, bottom);
        content.setPadding(new Insets(6));
        content.getStylesheets().add(EventPhotosPopup.class.getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        popOver.setContentNode(content);

        Task<Void> loader = loadMediaFiles(event, mediaFiles, mainController);
        progress.visibleProperty().bind(loader.runningProperty());
        Thread.ofVirtual().name("map-event-files").start(loader);
        popOver.setOnHidden(t -> {
            loader.cancel();
            factory.shutdown();
        });

        popOver.setArrowLocation(arrowFor(owner, screenPos));
        popOver.show(owner, screenPos.getX(), screenPos.getY());
        ((Parent) popOver.getSkin().getNode()).getStylesheets()
                .add(EventPhotosPopup.class.getResource("/org/photoslide/css/PopOver.css").toExternalForm());
        return popOver;
    }

    /** The popup opens towards the larger free space beside the flag. */
    static PopOver.ArrowLocation arrowFor(Node owner, Point2D screenPos) {
        javafx.geometry.Bounds b = owner.localToScreen(owner.getLayoutBounds());
        if (b == null) {
            return PopOver.ArrowLocation.TOP_CENTER;
        }
        boolean upper = screenPos.getY() < b.getCenterY();
        double third = b.getWidth() / 3;
        if (screenPos.getX() < b.getMinX() + third) {
            return upper ? PopOver.ArrowLocation.TOP_LEFT : PopOver.ArrowLocation.BOTTOM_LEFT;
        } else if (screenPos.getX() > b.getMaxX() - third) {
            return upper ? PopOver.ArrowLocation.TOP_RIGHT : PopOver.ArrowLocation.BOTTOM_RIGHT;
        }
        return upper ? PopOver.ArrowLocation.TOP_CENTER : PopOver.ArrowLocation.BOTTOM_CENTER;
    }

    static String infoText(GeoEvent event) {
        DateTimeFormatter fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(I18n.locale());
        LocalDateTime start = event.getStart();
        LocalDateTime end = event.getEnd();
        String period;
        if (start == null) {
            period = "";
        } else if (end == null || start.toLocalDate().equals(end.toLocalDate())) {
            period = fmt.format(start);
        } else {
            period = fmt.format(start) + " – " + fmt.format(end);
        }
        return I18n.t("mapView.eventInfo", event.getPhotos().size(), period,
                String.format(I18n.locale(), "%.1f", event.getRouteLengthKm()));
    }

    /** The media file of a photo as the grids and the preview need it, null if the file is gone. */
    static MediaFile mediaFileOf(GeoPhoto photo, MainViewController mainController) {
        Path path = Path.of(photo.path());
        if (!Files.exists(path)) {
            return null;
        }
        MediaFile m = new MediaFile();
        m.setName(path.getFileName().toString());
        m.setPathStorage(path);
        m.setRecordTime(photo.time());
        if (photo.time() != null) {
            m.setCreationTime(FileTime.from(photo.time().atZone(ZoneId.systemDefault()).toInstant()));
        }
        String url = path.toString();
        if (FileTypes.isValidVideo(url)) {
            m.setMediaType(MediaFile.MediaTypes.VIDEO);
        } else if (FileTypes.isValidImage(url)) {
            m.setMediaType(MediaFile.MediaTypes.IMAGE);
        } else {
            m.setMediaType(MediaFile.MediaTypes.NONE);
        }
        m.readEdits();
        if (mainController != null && mainController.isMediaFileBookmarked(m)) {
            m.setBookmarked(true);
        }
        return m;
    }

    private static Task<Void> loadMediaFiles(GeoEvent event, ObservableList<MediaFile> target, MainViewController mainController) {
        return new Task<>() {
            @Override
            protected Void call() {
                List<MediaFile> chunk = new ArrayList<>();
                for (GeoPhoto photo : event.getPhotos()) {
                    if (isCancelled()) {
                        return null;
                    }
                    MediaFile m = mediaFileOf(photo, mainController);
                    if (m == null) {
                        continue;
                    }
                    chunk.add(m);
                    if (chunk.size() >= CHUNK_SIZE) {
                        publish(chunk);
                        chunk = new ArrayList<>();
                    }
                }
                publish(chunk);
                return null;
            }

            private void publish(List<MediaFile> chunk) {
                if (chunk.isEmpty()) {
                    return;
                }
                Platform.runLater(() -> {
                    if (!isCancelled()) {
                        target.addAll(chunk);
                    }
                });
            }
        };
    }
}
