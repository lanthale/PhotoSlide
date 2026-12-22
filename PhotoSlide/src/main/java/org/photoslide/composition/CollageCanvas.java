package org.photoslide.composition;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.composition.CollageModel.Item;
import org.photoslide.composition.CollageModel.Title;
import org.photoslide.datamodel.FileTypes;

/**
 * The editor of a collage: the paper fitted into the free space. Photos are
 * dropped onto it, moved with the mouse, resized at the corner handle of the
 * selection and removed with the delete key. Titles are moved the same way
 * and edited by a double click.
 */
final class CollageCanvas extends Pane {

    private static final double MARGIN = 24;
    private static final Color SELECTION = Color.web("#ff9f1c");

    private CollageModel model = new CollageModel();
    private final Map<String, Image> previews = new HashMap<>();
    private final Set<Object> selection = new LinkedHashSet<>();
    private final Map<Object, Node> nodes = new HashMap<>();
    private final Group paper = new Group();
    private final Group selectionLayer = new Group();
    private double pw;
    private double ph;

    /** something changed by the user (dirty) */
    private Runnable onChange = () -> {
    };
    /** photos were added (their previews are needed) */
    private Consumer<List<String>> onAdded = paths -> {
    };
    private Consumer<Title> onEditTitle = t -> {
    };
    private Runnable onSelectionChanged = () -> {
    };

    // a move or resize in progress
    private double pressX;
    private double pressY;
    private final Map<Object, double[]> startPos = new HashMap<>();
    private boolean moved;
    private static final double HANDLE = 12;
    /** stays in the scene while it is dragged: JavaFX ends a drag when its node is removed */
    private final Rectangle handle = new Rectangle(HANDLE, HANDLE);
    /** moves the shown part of a cropped photo inside its box */
    private final Group panHandle = new Group();
    private static final double PAN_RADIUS = 13;
    private final Group handles = new Group(handle, panHandle);
    private final Rotate handleTurn = new Rotate();
    private Item resizeItem;

    CollageCanvas() {
        getStyleClass().add("collage-canvas");
        setFocusTraversable(true);
        getChildren().addAll(paper, selectionLayer, handles);
        setupHandle();
        setupPanHandle();
        widthProperty().addListener((o, a, b) -> refresh());
        heightProperty().addListener((o, a, b) -> refresh());
        setOnMousePressed(e -> {
            requestFocus();
            if (e.getTarget() == this) {
                clearSelection();
            }
        });
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
                removeSelected();
                e.consume();
            }
        });
        setOnDragOver(e -> {
            if (accepts(e.getDragboard())) {
                e.acceptTransferModes(TransferMode.COPY);
            }
            e.consume();
        });
        setOnDragDropped(e -> {
            List<String> paths = droppedPaths(e.getDragboard());
            Point2D p = paper.sceneToLocal(e.getSceneX(), e.getSceneY());
            Item field = paths.isEmpty() ? null : emptyFieldAt(p.getX() / pw, p.getY() / ph);
            if (field != null) {
                fillField(field, paths.get(0));
            } else {
                addPhotos(paths, p.getX() / pw, p.getY() / ph);
            }
            e.setDropCompleted(!paths.isEmpty());
            e.consume();
        });
    }

    void setOnChange(Runnable r) {
        onChange = r;
    }

    void setOnAdded(Consumer<List<String>> c) {
        onAdded = c;
    }

    void setOnEditTitle(Consumer<Title> c) {
        onEditTitle = c;
    }

    void setOnSelectionChanged(Runnable r) {
        onSelectionChanged = r;
    }

    CollageModel getModel() {
        return model;
    }

    void setModel(CollageModel m) {
        model = m;
        selection.clear();
        refresh();
        onSelectionChanged.run();
    }

    /** The photos marked in the editor. */
    List<Item> selectedItems() {
        List<Item> result = new ArrayList<>();
        for (Object o : selection) {
            if (o instanceof Item it) {
                result.add(it);
            }
        }
        return result;
    }

    boolean hasSelection() {
        return !selection.isEmpty();
    }

    Image preview(String path) {
        return previews.get(path);
    }

    /** The photo changed and is not on the collage: its old picture is not used again. */
    void forgetPreview(String path) {
        previews.remove(path);
    }

    /** The rendered photo arrived: dropped boxes get its shape. */
    void setPreview(String path, Image img) {
        previews.put(path, img);
        if (img != null && img.getWidth() > 0) {
            double a = img.getWidth() / img.getHeight();
            for (Item it : model.items) {
                if (it.fitOnLoad && path.equals(it.path)) {
                    fit(it, a);
                }
            }
        }
        refresh();
    }

    /** A dropped box with the shape of its photo, same long side and centre. */
    private void fit(Item it, double a) {
        double w = it.w * model.widthCm();
        double h = it.h * model.heightCm();
        double cx = it.x + it.w / 2, cy = it.y + it.h / 2;
        double l = Math.max(w, h);
        if (a >= 1) {
            w = l;
            h = l / a;
        } else {
            h = l;
            w = l * a;
        }
        it.w = w / model.widthCm();
        it.h = h / model.heightCm();
        it.x = cx - it.w / 2;
        it.y = cy - it.h / 2;
        it.fitOnLoad = false;
    }

    private static boolean accepts(Dragboard db) {
        if (db.hasContent(MediaFileCell.PHOTO_PATH)) {
            return true;
        }
        return db.hasFiles() && db.getFiles().stream().anyMatch(f -> FileTypes.isValidImage(f.getName()));
    }

    private static List<String> droppedPaths(Dragboard db) {
        List<String> paths = new ArrayList<>();
        if (db.hasContent(MediaFileCell.PHOTO_PATH)) {
            paths.add((String) db.getContent(MediaFileCell.PHOTO_PATH));
        } else if (db.hasFiles()) {
            for (File f : db.getFiles()) {
                if (f.isFile() && FileTypes.isValidImage(f.getName())) {
                    paths.add(f.getAbsolutePath());
                }
            }
        }
        return paths;
    }

    /** Adds photos around the point (fractions of the paper). */
    void addPhotos(List<String> paths, double cx, double cy) {
        if (paths.isEmpty()) {
            return;
        }
        // long side about a third of the short side of the paper, shape of a 3:2 photo until loaded
        double l = Math.min(model.widthCm(), model.heightCm()) * 0.35;
        double w = l / model.widthCm();
        double h = l / 1.5 / model.heightCm();
        selection.clear();
        int i = 0;
        for (String p : paths) {
            double x = clamp(cx - w / 2 + i * 0.03, 0, 1 - w);
            double y = clamp(cy - h / 2 + i * 0.03, 0, 1 - h);
            Item it = new Item(p, x, y, w, h);
            it.fitOnLoad = true;
            Image img = previews.get(p);
            if (img != null && img.getWidth() > 0) {
                fit(it, img.getWidth() / img.getHeight());
            }
            model.items.add(it);
            selection.add(it);
            i++;
        }
        model.arranged = false;
        onAdded.accept(paths);
        refresh();
        changed();
        onSelectionChanged.run();
    }

    /** Adds a photo: into the first empty field of a template, otherwise in the middle (double click in the photo column). */
    void addPhoto(String path) {
        for (Item it : model.items) {
            if (it.path == null) {
                fillField(it, path);
                return;
            }
        }
        addPhotos(List.of(path), 0.5, 0.5);
    }

    /** The topmost empty field of a template at the point (fractions of the paper). */
    private Item emptyFieldAt(double x, double y) {
        for (int i = model.items.size() - 1; i >= 0; i--) {
            Item it = model.items.get(i);
            if (it.path == null && x >= it.x && x <= it.x + it.w && y >= it.y && y <= it.y + it.h) {
                return it;
            }
        }
        return null;
    }

    /** The photo fills the empty field (the field keeps its shape, the photo is cropped). */
    private void fillField(Item field, String path) {
        field.path = path;
        field.cropX = 0.5;
        field.cropY = 0.5;
        field.fitOnLoad = false;
        selection.clear();
        selection.add(field);
        onAdded.accept(List.of(path));
        refresh();
        changed();
        onSelectionChanged.run();
    }

    void addTitle(Title t) {
        model.titles.add(t);
        selection.clear();
        selection.add(t);
        refresh();
        changed();
        onSelectionChanged.run();
    }

    void removeSelected() {
        if (selection.isEmpty()) {
            return;
        }
        model.items.removeAll(selection);
        model.titles.removeAll(selection);
        selection.clear();
        refresh();
        changed();
        onSelectionChanged.run();
    }

    private void clearSelection() {
        if (!selection.isEmpty()) {
            selection.clear();
            drawSelection();
            onSelectionChanged.run();
        }
    }

    private void changed() {
        onChange.run();
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Builds the paper again (after any change of the model). */
    void refresh() {
        double aw = getWidth() - 2 * MARGIN;
        double ah = getHeight() - 2 * MARGIN;
        if (aw <= 10 || ah <= 10) {
            return;
        }
        double a = model.aspect();
        pw = Math.min(aw, ah * a);
        ph = pw / a;
        paper.getChildren().clear();
        nodes.clear();
        Rectangle bg = new Rectangle(0, 0, pw, ph);
        bg.setFill(CollageRenderer.PAPER);
        bg.getStyleClass().add("collage-paper");
        bg.setOnMousePressed(e -> {
            requestFocus();
            if (!e.isShiftDown()) {
                clearSelection();
            }
            e.consume();
        });
        paper.getChildren().add(bg);
        for (Item it : model.items) {
            Group n = it.path == null ? CollageRenderer.emptyField(it, pw, ph)
                    : CollageRenderer.photo(it, previews.get(it.path), pw, ph);
            n.setCursor(javafx.scene.Cursor.MOVE);
            interactive(n, it);
            n.setOnContextMenuRequested(e -> {
                if (!selection.contains(it)) {
                    selection.clear();
                    selection.add(it);
                    drawSelection();
                    onSelectionChanged.run();
                }
                itemMenu(it).show(n, e.getScreenX(), e.getScreenY());
                e.consume();
            });
            nodes.put(it, n);
            paper.getChildren().add(n);
        }
        CollageRenderer.addDecoration(paper, model, pw, ph);
        for (Title t : model.titles) {
            Text n = CollageRenderer.title(t, pw, ph);
            n.setCursor(javafx.scene.Cursor.MOVE);
            interactive(n, t);
            n.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                    onEditTitle.accept(t);
                }
            });
            nodes.put(t, n);
            paper.getChildren().add(n);
        }
        paper.setClip(new Rectangle(0, 0, pw, ph));
        double ox = Math.round((getWidth() - pw) / 2);
        double oy = Math.round((getHeight() - ph) / 2);
        paper.setLayoutX(ox);
        paper.setLayoutY(oy);
        selectionLayer.setLayoutX(ox);
        selectionLayer.setLayoutY(oy);
        drawSelection();
    }

    private ContextMenu itemMenu(Item it) {
        MenuItem front = new MenuItem(I18n.t("compositionView.toFront"), new FontIcon("ti-arrow-up"));
        front.setOnAction(e -> {
            model.items.removeAll(selectedItems());
            model.items.addAll(selectedItems());
            refresh();
            changed();
        });
        MenuItem back = new MenuItem(I18n.t("compositionView.toBack"), new FontIcon("ti-arrow-down"));
        back.setOnAction(e -> {
            List<Item> sel = selectedItems();
            model.items.removeAll(sel);
            model.items.addAll(0, sel);
            refresh();
            changed();
        });
        MenuItem rotate = new MenuItem(I18n.t("compositionView.straighten"), new FontIcon("ti-layout-width-default"));
        rotate.setOnAction(e -> {
            selectedItems().forEach(i -> i.rotation = 0);
            refresh();
            changed();
        });
        MenuItem centre = new MenuItem(I18n.t("compositionView.centreCrop"), new FontIcon("ti-target"));
        centre.setDisable(selectedItems().stream().allMatch(i -> i.cropX == 0.5 && i.cropY == 0.5));
        centre.setOnAction(e -> {
            selectedItems().forEach(i -> {
                i.cropX = 0.5;
                i.cropY = 0.5;
            });
            refresh();
            changed();
        });
        MenuItem remove = new MenuItem(I18n.t("compositionView.remove"), new FontIcon("ti-trash"));
        remove.setOnAction(e -> removeSelected());
        return new ContextMenu(front, back, rotate, centre, remove);
    }

    /** Select and move with the mouse. */
    private void interactive(Node n, Object o) {
        n.setOnMousePressed(e -> {
            requestFocus();
            if (e.getButton() != MouseButton.PRIMARY) {
                e.consume();
                return;
            }
            if (e.isShiftDown() || e.isShortcutDown()) {
                if (!selection.remove(o)) {
                    selection.add(o);
                }
            } else if (!selection.contains(o)) {
                selection.clear();
                selection.add(o);
            }
            drawSelection();
            onSelectionChanged.run();
            startMove(e);
            e.consume();
        });
        n.setOnMouseDragged(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                dragMove(e);
            }
            e.consume();
        });
        n.setOnMouseReleased(e -> {
            endMove();
            e.consume();
        });
    }

    private void startMove(MouseEvent e) {
        pressX = e.getSceneX();
        pressY = e.getSceneY();
        moved = false;
        startPos.clear();
        for (Object o : selection) {
            if (o instanceof Item it) {
                startPos.put(o, new double[]{it.x, it.y, it.w, it.h});
            } else if (o instanceof Title t) {
                startPos.put(o, new double[]{t.x, t.y});
            }
        }
    }

    private void dragMove(MouseEvent e) {
        double dx = (e.getSceneX() - pressX) / pw;
        double dy = (e.getSceneY() - pressY) / ph;
        if (!moved && Math.abs(e.getSceneX() - pressX) < 2 && Math.abs(e.getSceneY() - pressY) < 2) {
            return;
        }
        moved = true;
        for (Map.Entry<Object, double[]> en : startPos.entrySet()) {
            double[] s = en.getValue();
            if (en.getKey() instanceof Item it) {
                it.x = clamp(s[0] + dx, -it.w * 0.9, 0.9);
                it.y = clamp(s[1] + dy, -it.h * 0.9, 0.9);
            } else if (en.getKey() instanceof Title t) {
                t.x = clamp(s[0] + dx, 0, 1);
                t.y = clamp(s[1] + dy, 0, 1);
            }
            Node n = nodes.get(en.getKey());
            if (n != null) {
                n.setTranslateX(dx * pw);
                n.setTranslateY(dy * ph);
            }
        }
        selectionLayer.setTranslateX(dx * pw);
        selectionLayer.setTranslateY(dy * ph);
        handles.setTranslateX(dx * pw);
        handles.setTranslateY(dy * ph);
    }

    private void endMove() {
        selectionLayer.setTranslateX(0);
        selectionLayer.setTranslateY(0);
        handles.setTranslateX(0);
        handles.setTranslateY(0);
        if (moved) {
            if (startPos.keySet().stream().anyMatch(o -> o instanceof Item)) {
                model.arranged = false;
            }
            moved = false;
            refresh();
            changed();
        }
        startPos.clear();
    }

    /** Orange outlines of the marked elements; one marked photo gets a resize handle. */
    private void drawSelection() {
        selectionLayer.getChildren().clear();
        handles.setVisible(false);
        for (Object o : selection) {
            if (o instanceof Item it) {
                double[] b = CollageRenderer.box(it, pw, ph);
                Group g = new Group();
                Rectangle r = new Rectangle(b[0], b[1], b[2], b[3]);
                r.setFill(null);
                r.setStroke(SELECTION);
                r.setStrokeWidth(2);
                r.setMouseTransparent(true);
                g.getChildren().add(r);
                if (selection.size() == 1) {
                    showHandles(it, b);
                }
                if (it.rotation != 0) {
                    g.getTransforms().add(new Rotate(it.rotation, b[0] + b[2] / 2, b[1] + b[3] / 2));
                }
                selectionLayer.getChildren().add(g);
            } else if (o instanceof Title t) {
                Node n = nodes.get(t);
                if (n != null) {
                    var lb = n.getBoundsInParent();
                    Rectangle r = new Rectangle(lb.getMinX() - 4, lb.getMinY() - 4, lb.getWidth() + 8, lb.getHeight() + 8);
                    r.setFill(null);
                    r.setStroke(SELECTION);
                    r.getStrokeDashArray().addAll(6.0, 4.0);
                    r.setStrokeWidth(1.5);
                    r.setMouseTransparent(true);
                    selectionLayer.getChildren().add(r);
                }
            }
        }
    }

    /**
     * The handles of a single marked photo: at the corner to resize it (the
     * box keeps its shape), at the bottom to move the shown part of a photo
     * that is cropped by its box.
     */
    private void showHandles(Item it, double[] b) {
        resizeItem = it;
        handles.setLayoutX(selectionLayer.getLayoutX());
        handles.setLayoutY(selectionLayer.getLayoutY());
        handleTurn.setAngle(it.rotation);
        handleTurn.setPivotX(b[0] + b[2] / 2);
        handleTurn.setPivotY(b[1] + b[3] / 2);
        handle.setX(b[0] + b[2] - HANDLE / 2);
        handle.setY(b[1] + b[3] - HANDLE / 2);
        double[] a = CollageRenderer.photoArea(it, pw, ph);
        panHandle.setLayoutX(a[0] + a[2] / 2);
        panHandle.setLayoutY(a[1] + a[3] - PAN_RADIUS - 6);
        panHandle.setVisible(isCropped(it));
        handles.setVisible(true);
    }

    /** The box shows only a part of the photo. */
    private boolean isCropped(Item it) {
        double[] hidden = CollageRenderer.hidden(it, it.path == null ? null : previews.get(it.path), pw, ph);
        return hidden[0] > 1 || hidden[1] > 1;
    }

    private void setupPanHandle() {
        Circle c = new Circle(PAN_RADIUS, SELECTION);
        c.setStroke(Color.WHITE);
        FontIcon icon = new FontIcon("ti-move:14");
        icon.setIconColor(Color.WHITE);
        StackPane pane = new StackPane(c, icon);
        pane.setLayoutX(-PAN_RADIUS);
        pane.setLayoutY(-PAN_RADIUS);
        panHandle.getChildren().add(pane);
        panHandle.setCursor(Cursor.OPEN_HAND);
        Tooltip.install(panHandle, new Tooltip(I18n.t("compositionView.moveCropTip")));
        final double[] start = new double[4];
        panHandle.setOnMousePressed(e -> {
            start[0] = e.getSceneX();
            start[1] = e.getSceneY();
            start[2] = resizeItem.cropX;
            start[3] = resizeItem.cropY;
            panHandle.setCursor(Cursor.CLOSED_HAND);
            e.consume();
        });
        panHandle.setOnMouseDragged(e -> {
            Item it = resizeItem;
            // the photo follows the mouse, also in a turned box
            double dx = e.getSceneX() - start[0];
            double dy = e.getSceneY() - start[1];
            double rad = Math.toRadians(-it.rotation);
            double ux = dx * Math.cos(rad) - dy * Math.sin(rad);
            double uy = dx * Math.sin(rad) + dy * Math.cos(rad);
            double[] hidden = CollageRenderer.hidden(it, previews.get(it.path), pw, ph);
            if (hidden[0] > 1) {
                it.cropX = clamp(start[2] - ux / hidden[0], 0, 1);
            }
            if (hidden[1] > 1) {
                it.cropY = clamp(start[3] - uy / hidden[1], 0, 1);
            }
            refresh();
            e.consume();
        });
        panHandle.setOnMouseReleased(e -> {
            panHandle.setCursor(Cursor.OPEN_HAND);
            if (resizeItem.cropX != start[2] || resizeItem.cropY != start[3]) {
                changed();
            }
            e.consume();
        });
    }

    private void setupHandle() {
        handles.setVisible(false);
        handles.getTransforms().add(handleTurn);
        handle.setFill(SELECTION);
        handle.setStroke(Color.WHITE);
        handle.setCursor(javafx.scene.Cursor.SE_RESIZE);
        final double[] start = new double[6];
        handle.setOnMousePressed(e -> {
            Item it = resizeItem;
            start[0] = e.getSceneX();
            start[1] = e.getSceneY();
            start[2] = it.w;
            start[3] = it.h;
            start[4] = it.x;
            start[5] = it.y;
            e.consume();
        });
        handle.setOnMouseDragged(e -> {
            Item it = resizeItem;
            // the movement along the turned box
            double dx = e.getSceneX() - start[0];
            double dy = e.getSceneY() - start[1];
            double rad = Math.toRadians(-it.rotation);
            double ux = dx * Math.cos(rad) - dy * Math.sin(rad);
            double wPx = Math.max(20, start[2] * pw + ux);
            double k = wPx / (start[2] * pw);
            it.w = start[2] * k;
            it.h = start[3] * k;
            // a turned box grows around its centre, an upright one from its top left corner
            if (it.rotation != 0) {
                it.x = start[4] - (it.w - start[2]) / 2;
                it.y = start[5] - (it.h - start[3]) / 2;
            }
            model.arranged = false;
            refresh();
            e.consume();
        });
        handle.setOnMouseReleased(e -> {
            changed();
            e.consume();
        });
    }
}
