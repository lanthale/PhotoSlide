package org.photoslide.map;

import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.controlsfx.control.PopOver;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.MainViewController;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.editpipeline.ImagePreview16;

/**
 * One photo, opened from its dot on the map: rendered like in the lighttable
 * (RAW, HEIF, edits) through ImagePreview16.
 */
final class PhotoPopup {

    private static final double MAX_WIDTH = 720;
    private static final double MAX_HEIGHT = 540;

    private PhotoPopup() {
    }

    /**
     * @param owner the 2D map or the globe
     * @param screenPos the clicked dot, where the popup points to
     */
    static PopOver show(GeoPhoto photo, Node owner, Point2D screenPos, MainViewController mainController) {
        PopOver popOver = new PopOver();
        popOver.setDetachable(false);
        popOver.setAnimated(true);
        popOver.setCloseButtonEnabled(true);
        popOver.setAutoHide(true);
        // a click beside the popup closes it and still reaches its target
        popOver.setConsumeAutoHidingEvents(false);
        popOver.setHeaderAlwaysVisible(true);
        Path path = Path.of(photo.path());
        popOver.setTitle(path.getFileName().toString());
        popOver.setFadeInDuration(new Duration(100));

        ImageView imageView = new ImageView();
        imageView.setPreserveRatio(true);
        imageView.setSmooth(true);
        imageView.setFitWidth(MAX_WIDTH);
        imageView.setFitHeight(MAX_HEIGHT);
        ProgressIndicator progress = new ProgressIndicator();
        progress.setMaxSize(40, 40);
        Label message = new Label();
        message.setStyle("-fx-text-fill: rgba(220,220,220,.9);");
        message.setVisible(false);
        StackPane imagePane = new StackPane(imageView, progress, message);
        imagePane.setMinSize(MAX_WIDTH, MAX_HEIGHT);
        imagePane.setPrefSize(MAX_WIDTH, MAX_HEIGHT);
        imagePane.setStyle("-fx-background-color: rgb(30, 30, 30);");

        Label info = new Label(infoText(photo));
        info.setStyle("-fx-text-fill: rgba(220,220,220,.9);");
        Label folder = new Label(path.getParent() != null ? path.getParent().toString() : "");
        folder.setStyle("-fx-text-fill: rgba(200,200,200,.6); -fx-font-size: 11px;");

        VBox content = new VBox(6, imagePane, info, folder);
        content.setAlignment(Pos.CENTER_LEFT);
        content.setPadding(new Insets(6));
        content.getStylesheets().add(PhotoPopup.class.getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        popOver.setContentNode(content);

        popOver.setArrowLocation(EventPhotosPopup.arrowFor(owner, screenPos));
        popOver.show(owner, screenPos.getX(), screenPos.getY());
        ((Parent) popOver.getSkin().getNode()).getStylesheets()
                .add(PhotoPopup.class.getResource("/org/photoslide/css/PopOver.css").toExternalForm());

        MediaFile file = EventPhotosPopup.mediaFileOf(photo, mainController);
        if (file == null || file.getMediaType() != MediaFile.MediaTypes.IMAGE) {
            // gone, or a video: no preview
            progress.setVisible(false);
            message.setGraphic(new FontIcon(file == null ? "ti-close" : "ti-video-clapper"));
            message.setText(I18n.t(file == null ? "mapView.photoMissing" : "mapView.noPreview"));
            message.setVisible(true);
            return popOver;
        }
        ImagePreview16 preview = new ImagePreview16(imageView, "mapPhotoPreview");
        preview.setOnShown(() -> progress.setVisible(false));
        preview.setOnFailed(ex -> {
            progress.setVisible(false);
            message.setText(I18n.t("mapView.noPreview"));
            message.setVisible(true);
        });
        preview.show(file);
        popOver.setOnHidden(e -> {
            preview.clear();
            preview.shutdown();
        });
        return popOver;
    }

    private static String infoText(GeoPhoto photo) {
        String time = photo.time() == null ? ""
                : DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(I18n.locale()).format(photo.time());
        return I18n.t("mapView.photoInfo", time,
                String.format(I18n.locale(), "%.5f", photo.lat()), String.format(I18n.locale(), "%.5f", photo.lon()));
    }
}
