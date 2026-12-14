package org.photoslide.browserlighttable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Translate;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.MediaGridCellStackedDetailView;
import org.photoslide.editpipeline.EditPipeline;

/**
 * Magnifying glass: while active, a round lens follows the mouse over the
 * photo(s) and shows the part below it enlarged. A click closes it.
 * <ul>
 * <li>{@link #forStack}: the thumbnails of the stack view. The photos are
 * rendered in a larger size in the background when the loupe is switched on;
 * until then the lens shows the enlarged thumbnail.</li>
 * <li>{@link #forPreview}: the large preview of the lighttable, which already
 * shows the photo in full resolution: the lens takes its pixels directly.</li>
 * </ul>
 */
final class Loupe {

    private static final Logger LOG = Logger.getLogger(Loupe.class.getName());
    private static final double LENS_RADIUS = 130;
    /** Enlargement of the stack thumbnails. */
    private static final double STACK_ZOOM = 4;
    /** Preview: enlargement relative to the shown size, at most MAX_PIXEL_ZOOM screen pixels per photo pixel. */
    private static final double PREVIEW_ZOOM = 4;
    private static final double MAX_PIXEL_ZOOM = 2;
    private static final int RENDER_SIZE = 2000;

    private final StackPane container;
    private final Pane overlay = new Pane();
    private final Pane lens = new Pane();
    private final ImageView lensImage = new ImageView();
    private final Pane lensHolder;
    private Runnable onCloseRequest;
    private boolean active;

    /** stack mode: the photos of the stack, else null */
    private final List<MediaFile> photos;
    /** preview mode: the view of the preview, else null */
    private final Supplier<ImageView> previewView;

    private final Map<MediaFile, Image> rendered = new ConcurrentHashMap<>();
    private final Map<MediaFile, Image> thumbSnapshots = new ConcurrentHashMap<>();
    private final java.util.Set<MediaFile> queued = ConcurrentHashMap.newKeySet();
    private ExecutorService renderer;
    private volatile boolean disposed;

    /**
     * @param container holds the grid of the stack view; the lens is drawn on
     * top of it and may reach out of it
     * @param photos the photos of the stack
     */
    static Loupe forStack(StackPane container, List<MediaFile> photos) {
        return new Loupe(container, photos, null);
    }

    /**
     * @param container holds the preview; the lens is drawn on top of it and
     * stays inside it
     * @param view the view showing the photo
     */
    static Loupe forPreview(StackPane container, Supplier<ImageView> view) {
        return new Loupe(container, null, view);
    }

    private Loupe(StackPane container, List<MediaFile> photos, Supplier<ImageView> previewView) {
        this.container = container;
        this.photos = photos;
        this.previewView = previewView;
        overlay.setMouseTransparent(true);
        overlay.setPickOnBounds(false);
        lens.setManaged(false);
        lens.setPrefSize(LENS_RADIUS * 2, LENS_RADIUS * 2);
        lens.resize(LENS_RADIUS * 2, LENS_RADIUS * 2);
        lens.setStyle("-fx-background-color: rgb(40,40,40);");
        lens.setClip(new Circle(LENS_RADIUS, LENS_RADIUS, LENS_RADIUS));
        lensImage.setManaged(false);
        lensImage.setSmooth(true);
        lens.getChildren().add(lensImage);
        Circle rim = new Circle(LENS_RADIUS, LENS_RADIUS, LENS_RADIUS - 1.5);
        rim.setFill(Color.TRANSPARENT);
        rim.setStroke(Color.rgb(230, 230, 230, 0.9));
        rim.setStrokeWidth(3);
        rim.setManaged(false);
        lens.getChildren().add(rim);
        lensHolder = new Pane(lens);
        lensHolder.setManaged(false);
        lensHolder.setEffect(new DropShadow(18, Color.rgb(0, 0, 0, 0.7)));
        overlay.getChildren().add(lensHolder);
        hideLens();
        container.getChildren().add(overlay);
        if (previewView != null) {
            // the preview fills its area: the lens stays inside it
            Rectangle clip = new Rectangle();
            clip.widthProperty().bind(overlay.widthProperty());
            clip.heightProperty().bind(overlay.heightProperty());
            overlay.setClip(clip);
        } else {
            // the lens may reach out of the grid (over the buttons above it): the
            // bounds of the container then grow with it, and picking on these
            // bounds would take the clicks meant for the buttons
            container.setPickOnBounds(false);
        }

        container.addEventFilter(MouseEvent.MOUSE_MOVED, this::follow);
        container.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::follow);
        container.addEventFilter(MouseEvent.MOUSE_EXITED, e -> hideLens());
        // while active a click only closes the loupe: no selection, no drag
        container.addEventFilter(MouseEvent.MOUSE_PRESSED, this::swallow);
        container.addEventFilter(MouseEvent.MOUSE_RELEASED, this::swallow);
        container.addEventFilter(MouseEvent.DRAG_DETECTED, this::swallow);
        container.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> {
            if (active && !onButton(e)) {
                e.consume();
                if (onCloseRequest != null) {
                    onCloseRequest.run();
                }
            }
        });
    }

    /**
     * The switch for the loupe: on/off, and off again by a click into the
     * photo while it is on.
     */
    javafx.scene.control.ToggleButton createButton() {
        javafx.scene.control.ToggleButton b = new javafx.scene.control.ToggleButton();
        b.setId("tooltoggle-button");
        b.getStyleClass().add("loupe-toggle");
        b.setTooltip(new javafx.scene.control.Tooltip(org.photoslide.I18n.t("lighttable.loupe")));
        b.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("ti-zoom-in:20"));
        b.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        b.setFocusTraversable(false);
        b.selectedProperty().addListener((obs, was, on) -> setActive(on));
        setOnCloseRequest(() -> b.setSelected(false));
        return b;
    }

    /** Called when the user clicks while the loupe is active. */
    void setOnCloseRequest(Runnable r) {
        onCloseRequest = r;
    }

    boolean isActive() {
        return active;
    }

    private void swallow(Event e) {
        if (active && !onButton(e)) {
            e.consume();
        }
    }

    /**
     * True for a button in the container (e.g. the switch of the loupe in the
     * preview): it works as usual. Its own click would otherwise close the
     * loupe right after it was switched on.
     */
    private static boolean onButton(Event e) {
        Object t = e.getTarget();
        Node n = t instanceof Node node ? node : null;
        while (n != null) {
            if (n instanceof javafx.scene.control.ButtonBase) {
                return true;
            }
            n = n.getParent();
        }
        return false;
    }

    void setActive(boolean on) {
        active = on;
        container.setCursor(on ? Cursor.CROSSHAIR : null);
        hideLens();
        if (on && photos != null) {
            startRendering();
        }
    }

    /** Stops the background work; call when the view is closed. */
    void dispose() {
        setActive(false);
        disposed = true;
        if (renderer != null) {
            // no interrupt: a decode broken off could leave the shared source cache
            // of EditPipeline in a bad state; the queued photos are skipped instead
            renderer.shutdown();
            renderer = null;
        }
        rendered.clear();
        thumbSnapshots.clear();
    }

    /** Stack: renders the photos not rendered or queued yet, one after the other. */
    private void startRendering() {
        if (renderer == null) {
            renderer = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "Loupe-render");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                return t;
            });
        }
        for (MediaFile m : List.copyOf(photos)) {
            if (m.getMediaType() != MediaFile.MediaTypes.IMAGE || !queued.add(m)) {
                continue;
            }
            renderer.submit(() -> {
                if (disposed) {
                    return;
                }
                try {
                    Image img = EditPipeline.renderFinal(m, RENDER_SIZE);
                    if (img != null && !img.isError()) {
                        rendered.put(m, img);
                    }
                } catch (Exception | OutOfMemoryError ex) {
                    LOG.log(Level.FINE, "Loupe: cannot render " + m.getPathStorage(), ex);
                }
            });
        }
    }

    private void follow(MouseEvent e) {
        if (!active) {
            return;
        }
        // other filters (e.g. the rating stars of the lighttable) reset the cursor
        container.setCursor(Cursor.CROSSHAIR);
        boolean shown = previewView != null ? followPreview(e) : followStack(e);
        if (!shown) {
            hideLens();
            return;
        }
        Point2D p = overlay.sceneToLocal(e.getSceneX(), e.getSceneY());
        lensHolder.relocate(p.getX() - LENS_RADIUS, p.getY() - LENS_RADIUS);
        lensHolder.setVisible(true);
    }

    /** Stack: the thumbnail below the mouse, or its larger rendering. */
    private boolean followStack(MouseEvent e) {
        MediaGridCellStackedDetailView cell = cellAt(e.getPickResult().getIntersectedNode());
        MediaFile item = cell == null ? null : cell.getItem();
        ImageView view = cell == null ? null : cell.getImageView();
        if (item == null || item.getMediaType() != MediaFile.MediaTypes.IMAGE
                || view.getImage() == null || view.getScene() == null) {
            return false;
        }
        // the photo as it appears on screen (crop and quarter turn applied),
        // which is also how renderFinal delivers it
        Bounds b = view.localToScene(view.getBoundsInLocal());
        double fx = (e.getSceneX() - b.getMinX()) / b.getWidth();
        double fy = (e.getSceneY() - b.getMinY()) / b.getHeight();
        if (fx < 0 || fx > 1 || fy < 0 || fy > 1) {
            return false;
        }
        Image img = rendered.get(item);
        if (img == null) {
            img = thumbSnapshots.computeIfAbsent(item, k -> snapshot(view));
        }
        double w = b.getWidth() * STACK_ZOOM;
        double h = b.getHeight() * STACK_ZOOM;
        lensImage.getTransforms().clear();
        lensImage.setViewport(null);
        lensImage.setImage(img);
        lensImage.setFitWidth(w);
        lensImage.setFitHeight(h);
        lensImage.relocate(LENS_RADIUS - fx * w, LENS_RADIUS - fy * h);
        return true;
    }

    /**
     * Preview: the same image as the view (full resolution), with its
     * viewport (crop, zoom) and its rotation.
     */
    private boolean followPreview(MouseEvent e) {
        ImageView view = previewView.get();
        if (view == null || view.getImage() == null || view.getScene() == null || !view.isVisible()) {
            return false;
        }
        Bounds lb = view.getLayoutBounds();
        if (lb.getWidth() <= 0 || lb.getHeight() <= 0) {
            return false;
        }
        // local coordinates take the rotation of the view into account
        Point2D local = view.sceneToLocal(e.getSceneX(), e.getSceneY());
        double fx = (local.getX() - lb.getMinX()) / lb.getWidth();
        double fy = (local.getY() - lb.getMinY()) / lb.getHeight();
        if (fx < 0 || fx > 1 || fy < 0 || fy > 1) {
            return false;
        }
        Image img = view.getImage();
        Rectangle2D vp = view.getViewport();
        if (vp == null) {
            vp = new Rectangle2D(0, 0, img.getWidth(), img.getHeight());
        }
        double shownScale = lb.getWidth() / vp.getWidth();         // screen px per image px
        double scale = Math.max(shownScale, Math.min(shownScale * PREVIEW_ZOOM, MAX_PIXEL_ZOOM));
        if (scale < shownScale * 1.5) {
            scale = shownScale * 1.5;                           // always enlarge visibly
        }
        double w = vp.getWidth() * scale;
        double h = vp.getHeight() * scale;
        lensImage.setImage(img);
        lensImage.setViewport(vp);
        lensImage.setFitWidth(w);
        lensImage.setFitHeight(h);
        lensImage.relocate(0, 0);
        // the point below the mouse to the centre of the lens, turned like the view
        lensImage.getTransforms().setAll(
                new Translate(LENS_RADIUS, LENS_RADIUS),
                new Rotate(view.getRotate()),
                new Translate(-fx * w, -fy * h));
        return true;
    }

    private void hideLens() {
        lensHolder.setVisible(false);
        lensHolder.relocate(0, 0);
    }

    private static Image snapshot(ImageView shown) {
        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.TRANSPARENT);
        return shown.snapshot(sp, null);
    }

    private static MediaGridCellStackedDetailView cellAt(Node n) {
        while (n != null) {
            if (n instanceof MediaGridCellStackedDetailView c) {
                return c;
            }
            n = n.getParent();
        }
        return null;
    }
}
