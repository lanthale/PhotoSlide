package org.photoslide.composition;

import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.StackPane;
import org.controlsfx.control.GridCell;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.MediaFileLoader;

/**
 * A thumbnail of the photo column, with its edits. Dragged onto the collage
 * (or double clicked) it is added there.
 */
final class PhotoCell extends GridCell<MediaFile> {

    /** the path of a photo dragged from the photo column */
    /** the cell (as set in the grid) and the space around the photo */
    static final double SIZE = 130;
    private static final double PAD = 8;

    static final DataFormat PHOTO_PATH = dataFormat("application/x-photoslide-collage-photo");

    /** the loader changes when the module is left and shown again */
    private final Supplier<MediaFileLoader> loader;
    private final Set<MediaFile> edited;
    private final ImageView view = new ImageView();
    private final StackPane pane = new StackPane();
    private final ProgressIndicator progress = new ProgressIndicator();
    private final ChangeListener<Boolean> loadingListener = (obs, o, n) -> show();
    private MediaFile shown;

    PhotoCell(Supplier<MediaFileLoader> loader, Set<MediaFile> edited, Consumer<MediaFile> onOpen) {
        this.loader = loader;
        this.edited = edited;
        view.setPreserveRatio(true);
        view.setSmooth(true);
        progress.setMaxSize(24, 24);
        pane.getStyleClass().add("collage-photo-cell");
        pane.setMinSize(SIZE, SIZE);
        pane.setPrefSize(SIZE, SIZE);
        pane.setMaxSize(SIZE, SIZE);
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(SIZE, SIZE);
        clip.setArcWidth(10);
        clip.setArcHeight(10);
        pane.setClip(clip);
        setOnDragDetected(e -> {
            MediaFile m = getItem();
            if (m == null || m.isLoading() || m.getPathStorage() == null) {
                return;
            }
            Dragboard db = startDragAndDrop(TransferMode.COPY);
            ClipboardContent cc = new ClipboardContent();
            cc.put(PHOTO_PATH, m.getPathStorage().toString());
            db.setContent(cc);
            if (m.getImage() != null) {
                db.setDragView(view.snapshot(null, null));
            }
            e.consume();
        });
        setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && getItem() != null) {
                onOpen.accept(getItem());
            }
        });
    }

    private static DataFormat dataFormat(String mime) {
        DataFormat f = DataFormat.lookupMimeType(mime);
        return f != null ? f : new DataFormat(mime);
    }

    @Override
    protected void updateItem(MediaFile item, boolean empty) {
        super.updateItem(item, empty);
        MediaFile next = empty ? null : item;
        if (shown != null) {
            shown.loadingProperty().removeListener(loadingListener);
            if (shown != next && shown.isLoading()) {
                // scrolled past: drop the request if it has not started yet
                loader.get().cancel(shown);
            }
        }
        shown = next;
        if (shown == null) {
            setGraphic(null);
            setTooltip(null);
            return;
        }
        shown.loadingProperty().addListener(loadingListener);
        setTooltip(new Tooltip(shown.getDisplayName()));
        // later: the cell that showed this photo before may drop its request first
        Platform.runLater(() -> {
            if (shown == next) {
                request();
            }
        });
        show();
    }

    /** Loads the thumbnail of the shown photo if it is missing. */
    void request() {
        if (shown != null && shown.getImage() == null && shown.isLoading()) {
            loader.get().loadImage(shown);
        }
    }

    private void show() {
        MediaFile m = shown;
        if (m == null) {
            return;
        }
        if (m.isLoading()) {
            pane.getChildren().setAll(progress);
        } else if (m.getLoadingError() || m.getImage() == null) {
            pane.getChildren().setAll(new FontIcon("ti-bolt:24"));
        } else {
            if (!edited.contains(m)) {
                // the thumbnail with the edits of the photo, once
                if (m.getUnModifiyAbleImage() == null) {
                    m.setUnModifiyAbleImage(m.getClonedImage(m.getImage()));
                }
                m.setImage(m.setFilters());
                edited.add(m);
            }
            view.setImage(m.getImage());
            view.setViewport(viewport(m));
            view.setRotate(m.getRotationAngleProperty().get());
            // a turned photo must fit too: the long side, also turned, inside the cell
            view.setFitWidth(SIZE - 2 * PAD);
            view.setFitHeight(SIZE - 2 * PAD);
            pane.getChildren().setAll(view);
        }
        setGraphic(pane);
    }

    /** The crop of the photo in the coordinates of the small thumbnail. */
    private static Rectangle2D viewport(MediaFile m) {
        Rectangle2D crop = m.getCropView();
        if (crop == null || m.getOrignalImageSize() == null || m.getImage() == null) {
            return null;
        }
        double rx = m.getOrignalImageSize().getX() / m.getImage().getWidth();
        double ry = m.getOrignalImageSize().getY() / m.getImage().getHeight();
        return new Rectangle2D(crop.getMinX() / rx, crop.getMinY() / ry, crop.getWidth() / rx, crop.getHeight() / ry);
    }
}
