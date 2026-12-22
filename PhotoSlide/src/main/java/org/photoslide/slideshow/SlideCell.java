package org.photoslide.slideshow;

import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.MediaFileLoader;
import org.photoslide.mediapicker.MediaFileThumbnailCell;

/**
 * A photo or video of the show: its position, whether it is shown, whether
 * it is the title photo. Dragged onto another one it changes its place.
 */
final class SlideCell extends MediaFileThumbnailCell {

    static final double SIZE = 180;
    private static final double MARK = 4;
    private static final DataFormat SLIDE = dataFormat("application/x-photoslide-slide");

    private final SlideshowViewController show;
    private final Label number = new Label();
    private final Button eye = new Button();
    private final FontIcon titleSign = new FontIcon("ti-text");
    private final FontIcon mapSign = new FontIcon("ti-map-alt");
    /** where a dragged slide would be put */
    private final Region mark = new Region();
    private boolean marked;
    private final Region frame = new Region();

    SlideCell(SlideshowViewController show, Supplier<MediaFileLoader> loader) {
        super(SIZE, loader, show.editedThumbnails(), show.videos());
        this.show = show;
        number.getStyleClass().add("slide-number");
        StackPane.setAlignment(number, Pos.TOP_LEFT);
        eye.getStyleClass().setAll("slide-eye");
        eye.setFocusTraversable(false);
        eye.setOnAction(e -> show.toggleExcluded(getItem()));
        StackPane.setAlignment(eye, Pos.TOP_RIGHT);
        titleSign.getStyleClass().add("slide-title-sign");
        StackPane.setAlignment(titleSign, Pos.BOTTOM_LEFT);
        StackPane.setMargin(titleSign, new javafx.geometry.Insets(0, 0, 8, 8));
        mapSign.getStyleClass().add("slide-title-sign");
        StackPane.setAlignment(mapSign, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(mapSign, new javafx.geometry.Insets(0, 8, 8, 0));
        frame.getStyleClass().add("slide-selected");
        frame.setMouseTransparent(true);
        mark.getStyleClass().add("slide-drop-mark");
        mark.setMouseTransparent(true);
        mark.setManaged(false);                           // no new layout of the grid while dragging

        setOnMousePressed(e -> {
            if (getItem() != null && e.getButton() == MouseButton.PRIMARY) {
                show.select(getItem());
            }
        });
        setOnContextMenuRequested(e -> {
            if (getItem() != null) {
                show.select(getItem());
                menu(getItem()).show(this, e.getScreenX(), e.getScreenY());
                e.consume();
            }
        });
        setOnDragDetected(e -> {
            if (getItem() == null) {
                return;
            }
            Dragboard db = startDragAndDrop(TransferMode.MOVE);
            ClipboardContent cc = new ClipboardContent();
            cc.put(SLIDE, SlideshowViewController.path(getItem()));
            db.setContent(cc);
            if (!getItem().isLoading() && getItem().getImage() != null) {
                db.setDragView(view.snapshot(null, null));
            }
            e.consume();
        });
        setOnDragOver(e -> {
            if (getItem() == null || !e.getDragboard().hasContent(SLIDE)) {
                return;
            }
            e.acceptTransferModes(TransferMode.MOVE);
            mark.resizeRelocate(isAfter(e.getX()) ? SIZE - MARK : 0, 0, MARK, SIZE);
            if (!marked) {
                marked = true;
                pane.getChildren().add(mark);
            }
        });
        setOnDragExited(e -> {
            marked = false;
            pane.getChildren().remove(mark);
        });
        setOnDragDropped(e -> {
            marked = false;
            boolean ok = getItem() != null && e.getDragboard().hasContent(SLIDE);
            if (ok) {
                show.move((String) e.getDragboard().getContent(SLIDE), getItem(), isAfter(e.getX()));
            }
            pane.getChildren().remove(mark);
            e.setDropCompleted(ok);
            e.consume();
        });
    }

    private boolean isAfter(double x) {
        return x > getWidth() / 2;
    }

    private static DataFormat dataFormat(String mime) {
        DataFormat f = DataFormat.lookupMimeType(mime);
        return f != null ? f : new DataFormat(mime);
    }

    private ContextMenu menu(MediaFile m) {
        ContextMenu menu = new ContextMenu();
        boolean excluded = show.isExcluded(m);
        MenuItem toggle = new MenuItem(I18n.t(excluded ? "slideshowView.include" : "slideshowView.exclude"));
        toggle.setOnAction(e -> show.toggleExcluded(m));
        menu.getItems().add(toggle);
        if (!m.isVideoFile()) {
            boolean title = show.isTitlePhoto(m);
            MenuItem t = new MenuItem(I18n.t(title ? "slideshowView.removeTitlePhoto" : "slideshowView.useAsTitlePhoto"));
            t.setOnAction(e -> show.setTitlePhoto(title ? null : m));
            menu.getItems().add(t);
        }
        if (m instanceof MapSlide) {
            MenuItem draw = new MenuItem(I18n.t("slideshowView.mapRedraw"));
            draw.setOnAction(e -> show.drawMap(true));
            MenuItem remove = new MenuItem(I18n.t("slideshowView.mapRemove"));
            remove.setOnAction(e -> show.removeMap());
            menu.getItems().addAll(draw, remove);
        }
        MenuItem reset = new MenuItem(I18n.t("slideshowView.resetOrder"));
        reset.setOnAction(e -> show.resetOrder());
        menu.getItems().add(reset);
        return menu;
    }

    @Override
    protected void load(MediaFile m) {
        show.loadThumbnail(m, () -> super.load(m));
    }

    @Override
    protected boolean isFinished(MediaFile m) {
        return show.isFinishedThumbnail(m);
    }

    @Override
    protected void decorate(MediaFile m) {
        boolean excluded = show.isExcluded(m);
        boolean unplayable = m.isVideoFile() && show.videos().isUnplayable(m);
        pane.getChildren().getFirst().setOpacity(excluded || unplayable ? 0.25 : 1);
        int pos = show.position(m);
        number.setText(pos > 0 ? Integer.toString(pos) : "–");
        eye.setGraphic(new FontIcon(excluded ? "fa-eye-slash" : "fa-eye"));
        pane.getChildren().addAll(number, eye);
        if (show.isTitlePhoto(m)) {
            pane.getChildren().add(titleSign);
        }
        if (m instanceof MapSlide) {
            pane.getChildren().add(mapSign);
        }
        if (unplayable) {
            Label l = new Label(I18n.t("slideshowView.unplayable"));
            l.getStyleClass().add("slide-unplayable");
            l.setWrapText(true);
            pane.getChildren().add(l);
        }
        if (show.isSelected(m)) {
            pane.getChildren().add(frame);
        }
        if (marked) {
            pane.getChildren().add(mark);                 // the cell was shown again during a drag
        }
    }
}
