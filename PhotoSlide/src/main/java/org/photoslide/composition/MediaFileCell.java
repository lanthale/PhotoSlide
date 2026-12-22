package org.photoslide.composition;

import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.MediaFileLoader;
import org.photoslide.mediapicker.MediaFileThumbnailCell;

/**
 * A thumbnail of the photo column, with its edits. Dragged onto the collage
 * (or double clicked) it is added there.
 */
final class MediaFileCell extends MediaFileThumbnailCell {

    /** the cell (as set in the grid) */
    static final double SIZE = 130;

    /** the path of a photo dragged from the photo column */
    static final DataFormat PHOTO_PATH = dataFormat("application/x-photoslide-collage-photo");

    MediaFileCell(Supplier<MediaFileLoader> loader, Set<MediaFile> edited, Consumer<MediaFile> onOpen) {
        super(SIZE, loader, edited, null);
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
}
