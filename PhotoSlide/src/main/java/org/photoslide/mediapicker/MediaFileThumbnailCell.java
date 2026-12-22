package org.photoslide.mediapicker;

import java.util.Set;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import org.controlsfx.control.GridCell;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.MediaFileLoader;

/**
 * A grid cell with the thumbnail of a photo, with its edits, or of a video
 * (first frame and length). Loads the thumbnail when it is shown and drops
 * the request when it is scrolled past. The modules add what the cell does.
 */
public abstract class MediaFileThumbnailCell extends GridCell<MediaFile> {

    /** the space around the photo */
    private static final double PAD = 8;

    /** the loader changes when a module is left and shown again */
    private final Supplier<MediaFileLoader> loader;
    private final Set<MediaFile> edited;
    /** null: the module shows no videos */
    private final VideoInfoLoader videos;
    private final double size;
    protected final ImageView view = new ImageView();
    /** the content of the cell; subclasses may put more on top in {@link #decorate} */
    protected final StackPane pane = new StackPane();
    private final ProgressIndicator progress = new ProgressIndicator();
    private final Label videoLabel = new Label();
    private final ChangeListener<Boolean> loadingListener = (obs, o, n) -> show();
    private MediaFile shown;

    /** @param edited the photos whose thumbnail already has its edits, shared by the cells of a grid */
    protected MediaFileThumbnailCell(double size, Supplier<MediaFileLoader> loader, Set<MediaFile> edited, VideoInfoLoader videos) {
        this.size = size;
        this.loader = loader;
        this.edited = edited;
        this.videos = videos;
        view.setPreserveRatio(true);
        view.setSmooth(true);
        progress.setMaxSize(24, 24);
        videoLabel.getStyleClass().add("media-video-label");
        videoLabel.setGraphic(new FontIcon("ti-video-camera"));
        StackPane.setAlignment(videoLabel, Pos.BOTTOM_RIGHT);
        pane.getStyleClass().add("collage-photo-cell");
        pane.setMinSize(size, size);
        pane.setPrefSize(size, size);
        pane.setMaxSize(size, size);
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(size, size);
        clip.setArcWidth(10);
        clip.setArcHeight(10);
        pane.setClip(clip);
    }

    @Override
    protected void updateItem(MediaFile item, boolean empty) {
        super.updateItem(item, empty);
        MediaFile next = empty ? null : item;
        if (shown != null) {
            shown.loadingProperty().removeListener(loadingListener);
            if (shown != next && shown.isLoading() && !shown.isVideoFile()) {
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

    /** Loads the thumbnail of the shown file if it is missing. */
    public void request() {
        if (shown == null || shown.getImage() != null || !shown.isLoading()) {
            return;
        }
        if (shown.isVideoFile()) {
            if (videos != null) {
                videos.request(shown);
            }
        } else {
            load(shown);
        }
    }

    /** Loads the thumbnail of a photo. */
    protected void load(MediaFile m) {
        loader.get().loadImage(m);
    }

    /** True if the image of the photo is the finished picture: edits, crop and rotation are in it. */
    protected boolean isFinished(MediaFile m) {
        return false;
    }

    /** Called whenever the content was set: adds marks to {@link #pane}. */
    protected void decorate(MediaFile m) {
    }

    /** Shows the file again (its marks changed). */
    public final void show() {
        MediaFile m = shown;
        if (m == null) {
            return;
        }
        if (m.isLoading()) {
            pane.getChildren().setAll(progress);
        } else if (m.getLoadingError() || m.getImage() == null) {
            pane.getChildren().setAll(new FontIcon("ti-bolt:24"));
        } else {
            boolean finished = m.isVideoFile() || isFinished(m);
            if (!finished && !edited.contains(m)) {
                // the thumbnail with the edits of the photo, once
                if (m.getUnModifiyAbleImage() == null) {
                    m.setUnModifiyAbleImage(m.getClonedImage(m.getImage()));
                }
                m.setImage(m.setFilters());
                edited.add(m);
            }
            view.setImage(m.getImage());
            view.setViewport(finished ? null : viewport(m));
            view.setRotate(finished && !m.isVideoFile() ? 0 : m.getRotationAngleProperty().get());
            // a turned photo must fit too: the long side, also turned, inside the cell
            view.setFitWidth(size - 2 * PAD);
            view.setFitHeight(size - 2 * PAD);
            pane.getChildren().setAll(view);
        }
        if (m.isVideoFile()) {
            videoLabel.setText(videos == null ? "" : videos.lengthText(m));
            pane.getChildren().add(videoLabel);
        }
        decorate(m);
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
