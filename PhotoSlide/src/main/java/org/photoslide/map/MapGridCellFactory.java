package org.photoslide.map;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.skin.VirtualFlow;
import javafx.util.Callback;
import org.controlsfx.control.GridCell;
import org.controlsfx.control.GridView;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.MediaFileLoader;
import org.photoslide.search.MediaGridCellSR;

/**
 * Cells of the photo grid in the event popup: thumbnails are loaded for the
 * visible cells only (as in the search dialog).
 */
class MapGridCellFactory implements Callback<GridView<MediaFile>, GridCell<MediaFile>> {

    private final MediaFileLoader fileLoader = new MediaFileLoader();
    private GridView<MediaFile> grid;

    @Override
    public GridCell<MediaFile> call(GridView<MediaFile> gridView) {
        this.grid = gridView;
        MediaGridCellSR cell = new MediaGridCellSR();
        cell.setAlignment(Pos.CENTER);
        cell.setEditable(false);
        cell.setOnMouseClicked(t -> {
            MediaFile item = cell.getItem();
            if (item != null) {
                // the list has the MediaFile extractor: the cells update themselves
                gridView.getItems().forEach(m -> m.setSelected(m == item));
            }
            t.consume();
        });
        cell.itemProperty().addListener((ov, oldItem, newItem) -> {
            if (oldItem != null && oldItem != newItem && oldItem.isLoading()) {
                fileLoader.cancel(oldItem);
            }
            if (newItem != null) {
                Platform.runLater(() -> {
                    if (cell.getItem() == newItem && newItem.isLoading() && isCellVisible(cell)) {
                        if (newItem.getMediaType() == MediaFile.MediaTypes.VIDEO) {
                            fileLoader.loadVideo(newItem);
                        } else {
                            fileLoader.loadImage(newItem);
                        }
                    }
                });
            }
        });
        return cell;
    }

    private boolean isCellVisible(MediaGridCellSR cell) {
        if (grid == null || grid.getChildrenUnmodifiable().isEmpty()
                || !(grid.getChildrenUnmodifiable().get(0) instanceof VirtualFlow<?> vf)) {
            return true;
        }
        if (vf.getFirstVisibleCell() == null) {
            return false;
        }
        int start = vf.getFirstVisibleCell().getIndex();
        int end = vf.getLastVisibleCell().getIndex();
        if (start == end) {
            return true;
        }
        for (int i = start; i <= end; i++) {
            if (vf.getCell(i).getChildrenUnmodifiable().contains(cell)) {
                return true;
            }
        }
        return false;
    }

    void shutdown() {
        fileLoader.shutdown();
    }
}
