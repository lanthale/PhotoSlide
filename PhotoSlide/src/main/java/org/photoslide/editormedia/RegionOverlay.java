package org.photoslide.editormedia;


import org.photoslide.I18n;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.scene.Cursor;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.Line;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.QuadCurveTo;
import javafx.scene.text.Text;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.editpipeline.ImagePreview16;
import org.photoslide.imageops.mask.Contour;
import org.photoslide.imageops.mask.Region;

/**
 * Layer over the editor image: shows the region (outlines, clone sources)
 * of one tool and lets the user click points or draw outlines on the image.
 * All coordinates given out are pixels of the original image. While nothing
 * is requested the layer lets all mouse events through.
 */
public final class RegionOverlay extends Pane {

    private static final Color OUTLINE = Color.web("#ffd24d");
    private static final Color SOURCE = Color.web("#4dd2ff");
    private static final Color TOOL_AREA = Color.web("#ff9f43");

    private final ImageView view;
    private final ImagePreview16 preview;
    private AbstractImageFilter shown;
    private Region selection = Region.EMPTY;
    private Consumer<Contour.Point> pointRequest;
    private Consumer<List<Contour.Point>> outlineRequest;
    private Consumer<double[]> boxRequest;
    private boolean boxEllipse;
    private BiConsumer<Contour.Point, Double> circleRequest;
    private double circleDefault;
    /** clicked points (outline) or dragged points (freehand) */
    private final List<Contour.Point> drawing = new ArrayList<>();
    private Contour.Point dragStart;
    private Contour.Point dragNow;
    private Contour.Point hover;
    private boolean freehand;
    private double lastDragX;
    private double lastDragY;

    /**
     * Editing with the mouse: which layer (false = the yellow selection,
     * true = the area of the shown tool, as LightZone's regions), which
     * outline, which handle.
     */
    private record Hit(boolean tool, int contour, int handle) {

        static final int MOVE = 4;
        /** handle = POINT_BASE + index of the point */
        static final int POINT_BASE = 100;
        /** Bézier handle "in" / "out" of a point: base + index */
        static final int IN_BASE = 1000;
        static final int OUT_BASE = 2000;

        boolean point() {
            return handle >= POINT_BASE && handle < IN_BASE;
        }

        boolean bezierHandle() {
            return handle >= IN_BASE;
        }

        /** index of the point of a point or Bézier handle */
        int index() {
            return handle >= OUT_BASE ? handle - OUT_BASE : handle >= IN_BASE ? handle - IN_BASE : handle - POINT_BASE;
        }
    }
    /** outlines with more points (freehand) are only moved and resized as a whole */
    private static final int MAX_POINT_HANDLES = 60;
    /** the point chosen for the arrow keys (LightZone's curve nudger), -1 = none */
    private int selContour = -1;
    private int selPoint = -1;
    /** layer of the chosen outline/point */
    private boolean selTool;
    private Consumer<Region> selectionEdited;
    /** false: outlines and handles hidden to look at the result (LightZone's show/hide regions) */
    private final javafx.beans.property.BooleanProperty areasVisible = new javafx.beans.property.SimpleBooleanProperty(true);
    private BiConsumer<AbstractImageFilter, Region> toolRegionEdited;
    private Hit edit;
    private Contour editOriginal;
    private Contour.Point editStart;
    /** Alt held when a Bézier handle was pressed: only this handle moves (corner) */
    private boolean editAlt;
    /** drawing a Bézier curve: points and handles (in, out per point) */
    private BiConsumer<List<Contour.Point>, List<Contour.Point>> bezierRequest;
    private final List<Contour.Point> drawingHandles = new ArrayList<>();
    private boolean bezierDrag;
    private javafx.scene.Node editPreview;

    public RegionOverlay(ImageView view, ImagePreview16 preview) {
        this.view = view;
        this.preview = preview;
        areasVisible.addListener(o -> {
            if (!areasVisible.get()) {
                selContour = -1;            // hidden: no chosen point for the keys
                selPoint = -1;
            }
            redraw();
        });
        // idle: only the selection outlines and their handles take the mouse,
        // all other clicks go to the image
        setPickOnBounds(false);
        setFocusTraversable(true);
        addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressed);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, this::dragged);
        addEventHandler(MouseEvent.MOUSE_RELEASED, this::released);
        addEventHandler(MouseEvent.MOUSE_CLICKED, this::clicked);
        addEventHandler(MouseEvent.MOUSE_MOVED, e -> {
            if ((outlineRequest != null || bezierRequest != null) && !drawing.isEmpty()) {
                hover = toOriginal(e.getX(), e.getY(), true);
                redraw();
            }
        });
        setOnKeyPressed(e -> {
            if (!isBusy()) {
                if (editKey(e)) {
                    e.consume();
                }
                return;
            }
            if (e.getCode() == KeyCode.ESCAPE) {
                cancel();
            } else if (e.getCode() == KeyCode.ENTER) {
                finishOutline();
            } else if (e.getCode() == KeyCode.BACK_SPACE && !drawing.isEmpty()) {
                drawing.remove(drawing.size() - 1);
                if (bezierRequest != null && drawingHandles.size() >= 2) {
                    drawingHandles.remove(drawingHandles.size() - 1);
                    drawingHandles.remove(drawingHandles.size() - 1);
                }
                redraw();
            }
            e.consume();
        });
        // Backspace (the delete key of a Mac), Delete and the arrow keys act on the
        // clicked outline/point wherever the keyboard focus is (photo strip,
        // tool panel); text fields keep their keys
        javafx.event.EventHandler<javafx.scene.input.KeyEvent> keys = e -> {
            if (!isBusy() && selContour >= 0 && inShownEditor()
                    && !(e.getTarget() instanceof javafx.scene.control.TextInputControl) && editKey(e)) {
                e.consume();
            }
        };
        // a click elsewhere ends the choice of outline/point
        javafx.event.EventHandler<MouseEvent> clickAway = e -> {
            if (selContour >= 0 && !(e.getTarget() instanceof javafx.scene.Node n && n.getParent() == this
                    && n.getUserData() instanceof Hit)) {
                selContour = -1;
                selPoint = -1;
                redraw();
            }
        };
        sceneProperty().addListener((o, old, scene) -> {
            if (old != null) {
                old.removeEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, keys);
                old.removeEventFilter(MouseEvent.MOUSE_PRESSED, clickAway);
            }
            if (scene != null) {
                scene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, keys);
                scene.addEventFilter(MouseEvent.MOUSE_PRESSED, clickAway);
            }
        });
        view.boundsInParentProperty().addListener(o -> redraw());
        view.viewportProperty().addListener(o -> redraw());
        view.imageProperty().addListener(o -> redraw());
        widthProperty().addListener(o -> redraw());
        heightProperty().addListener(o -> redraw());
    }

    /** The current selection of the editor (drawn in yellow). */
    public void setSelection(Region selection) {
        Region next = selection == null ? Region.EMPTY : selection;
        if (!selTool && next.contours().size() != this.selection.contours().size()) {
            selContour = -1;                    // another selection: no chosen point
            selPoint = -1;
        }
        this.selection = next;
        redraw();
    }

    /**
     * Called when the user moved or resized an outline of the selection
     * (with the new selection).
     */
    public void setOnSelectionEdited(Consumer<Region> listener) {
        this.selectionEdited = listener;
    }

    /**
     * Called when the user edited the area of the shown tool on the image
     * (with the tool and its new area).
     */
    public void setOnToolRegionEdited(BiConsumer<AbstractImageFilter, Region> listener) {
        this.toolRegionEdited = listener;
    }

    /** Shows the area of this tool in addition to the selection (null = nothing). */
    public void show(AbstractImageFilter tool) {
        if (tool != shown && selTool) {
            selContour = -1;                    // another tool: no chosen point
            selPoint = -1;
        }
        shown = tool;
        redraw();
    }

    /** The next click on the image is passed on (pixels of the original). */
    public void requestPoint(Consumer<Contour.Point> onPoint) {
        cancel();
        pointRequest = onPoint;
        arm();
    }

    /**
     * Draw an outline: drag with the mouse button held (freehand, closes on
     * release), or click points and close with a double click or Enter.
     * Backspace removes the last point, Escape cancels.
     */
    public void requestOutline(Consumer<List<Contour.Point>> onOutline) {
        cancel();
        outlineRequest = onOutline;
        arm();
    }

    /**
     * Draw a Bézier curve (pen): a click sets a corner point, press and drag
     * sets a round point and pulls out its handles. Close with a click on the
     * first point, a double click or Enter; Backspace removes the last point,
     * Escape cancels.
     *
     * @param onCurve receives the points and the handles (in, out per point)
     */
    public void requestBezier(BiConsumer<List<Contour.Point>, List<Contour.Point>> onCurve) {
        cancel();
        bezierRequest = onCurve;
        arm();
    }

    /**
     * Drag a rectangle or ellipse (press, drag, release).
     *
     * @param onBox receives {x0, y0, x1, y1} with x0 < x1, y0 < y1
     */
    public void requestBox(boolean ellipse, Consumer<double[]> onBox) {
        cancel();
        boxRequest = onBox;
        boxEllipse = ellipse;
        arm();
    }

    /**
     * Click for a circle of the default radius, or press on the centre and
     * drag to set the radius.
     */
    public void requestCircle(double defaultRadius, BiConsumer<Contour.Point, Double> onCircle) {
        cancel();
        circleRequest = onCircle;
        circleDefault = defaultRadius;
        arm();
    }

    public boolean isBusy() {
        return pointRequest != null || outlineRequest != null || boxRequest != null || circleRequest != null
                || bezierRequest != null;
    }

    /** Ends any request without result. */
    public void cancel() {
        pointRequest = null;
        outlineRequest = null;
        boxRequest = null;
        circleRequest = null;
        bezierRequest = null;
        drawingHandles.clear();
        bezierDrag = false;
        drawing.clear();
        dragStart = null;
        dragNow = null;
        hover = null;
        freehand = false;
        setPickOnBounds(false);
        setCursor(Cursor.DEFAULT);
        redraw();
    }

    /** Show or hide the outlines (drawing something shows them again). */
    public javafx.beans.property.BooleanProperty areasVisibleProperty() {
        return areasVisible;
    }

    private void arm() {
        areasVisible.set(true);             // drawing: the areas are shown again
        setPickOnBounds(true);
        setCursor(Cursor.CROSSHAIR);
        requestFocus();
        redraw();
    }

    private void pressed(MouseEvent e) {
        if (!isBusy() && e.getTarget() instanceof javafx.scene.Node pn && pn.getUserData() instanceof Hit ph
                && ph.contour() < regionOf(ph.tool()).contours().size() && ph.point()
                && (e.getButton() == MouseButton.SECONDARY || e.isAltDown())) {
            e.consume();
            selTool = ph.tool();
            selContour = ph.contour();
            deletePoint(ph.tool(), ph.contour(), ph.index());
            return;
        }
        if (!isBusy() && e.getButton() == MouseButton.PRIMARY && e.getTarget() instanceof javafx.scene.Node n
                && n.getUserData() instanceof Hit hit && hit.contour() < regionOf(hit.tool()).contours().size()) {
            e.consume();
            requestFocus();                     // arrow keys move the chosen point
            selTool = hit.tool();
            if (hit.point() || hit.bezierHandle()) {
                selContour = hit.contour();
                selPoint = hit.index();
                if (hit.point() && e.getClickCount() == 2) {
                    toggleRound(hit.tool(), hit.contour(), hit.index());   // corner <-> round
                    return;
                }
            } else if (hit.handle() == Hit.MOVE) {
                selContour = hit.contour();
                selPoint = -1;
                if (e.getClickCount() == 2) {
                    insertPoint(hit.tool(), hit.contour(), toOriginal(e.getX(), e.getY(), true));
                    return;
                }
            }
            edit = hit;
            editAlt = e.isAltDown();
            editOriginal = regionOf(hit.tool()).contours().get(hit.contour());
            editStart = toOriginal(e.getX(), e.getY(), true);
            return;
        }
        if (!isBusy() || e.getButton() != MouseButton.PRIMARY) {
            return;
        }
        e.consume();
        Contour.Point p = toOriginal(e.getX(), e.getY(), false);
        if (p == null) {
            return;
        }
        if (bezierRequest != null) {
            bezierPressed(e, p);
            return;
        }
        dragStart = p;
        dragNow = p;
        lastDragX = e.getX();
        lastDragY = e.getY();
        freehand = false;
    }

    private void dragged(MouseEvent e) {
        if (edit != null) {
            e.consume();
            Contour c = edited(toOriginal(e.getX(), e.getY(), true));
            ViewMapping m = mapping();
            if (c != null && m != null) {
                // only the preview node changes: the pressed node must stay in the scene
                getChildren().remove(editPreview);
                editPreview = path(c, m, edit.tool() ? TOOL_AREA : Color.WHITE, true);
                getChildren().add(editPreview);
            }
            return;
        }
        if (bezierDrag) {
            e.consume();
            Contour.Point q = toOriginal(e.getX(), e.getY(), true);
            if (q != null && !drawing.isEmpty()) {
                // symmetric handles: out follows the mouse, in is mirrored
                Contour.Point a = drawing.get(drawing.size() - 1);
                int k = drawingHandles.size() - 2;
                drawingHandles.set(k, new Contour.Point(2 * a.x() - q.x(), 2 * a.y() - q.y()));
                drawingHandles.set(k + 1, q);
                redraw();
            }
            return;
        }
        if (!isBusy() || dragStart == null) {
            return;
        }
        e.consume();
        dragNow = toOriginal(e.getX(), e.getY(), true);
        if (outlineRequest != null) {
            if (!freehand && drawing.isEmpty()) {
                freehand = true;                // dragging starts a freehand outline
                drawing.add(dragStart);
            }
            if (freehand && Math.hypot(e.getX() - lastDragX, e.getY() - lastDragY) >= 3) {
                drawing.add(dragNow);
                lastDragX = e.getX();
                lastDragY = e.getY();
            }
        }
        redraw();
    }

    private void released(MouseEvent e) {
        if (bezierDrag) {
            e.consume();
            bezierDrag = false;
            redraw();
            return;
        }
        if (edit != null) {
            e.consume();
            Contour.Point now = toOriginal(e.getX(), e.getY(), true);
            // a click without moving changes nothing (no conversion to Bézier either)
            Contour c = now != null && now.equals(editStart) ? null : edited(now);
            int index = edit.contour();
            boolean tool = edit.tool();
            edit = null;
            editPreview = null;
            if (c != null && !c.equals(editOriginal) && index < regionOf(tool).contours().size()) {
                List<Contour> l = new ArrayList<>(regionOf(tool).contours());
                l.set(index, c);
                commit(tool, l);
                return;
            }
            redraw();
            return;
        }
        if (!isBusy() || dragStart == null) {
            return;
        }
        e.consume();
        Contour.Point a = dragStart;
        Contour.Point b = toOriginal(e.getX(), e.getY(), true);
        dragStart = null;
        dragNow = null;
        if (b == null) {
            redraw();
            return;
        }
        if (boxRequest != null) {
            double[] box = {Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.max(a.x(), b.x()), Math.max(a.y(), b.y())};
            if (box[2] - box[0] < 2 || box[3] - box[1] < 2) {
                redraw();                       // a click, not a box: keep waiting
                return;
            }
            Consumer<double[]> r = boxRequest;
            cancel();
            r.accept(box);
        } else if (circleRequest != null) {
            double radius = Math.hypot(b.x() - a.x(), b.y() - a.y());
            BiConsumer<Contour.Point, Double> r = circleRequest;
            cancel();
            r.accept(a, radius < 2 ? circleDefault : radius);
        } else if (outlineRequest != null && freehand) {
            drawing.add(b);
            finishOutline();
        } else {
            redraw();
        }
    }

    private void clicked(MouseEvent e) {
        if (!isBusy()) {
            return;
        }
        e.consume();
        if (bezierRequest != null) {
            return;                             // handled on press
        }
        if (!e.isStillSincePress() || boxRequest != null || circleRequest != null || freehand) {
            return;                             // handled by the drag
        }
        Contour.Point p = toOriginal(e.getX(), e.getY(), false);
        if (p == null) {
            return;
        }
        if (pointRequest != null) {
            Consumer<Contour.Point> r = pointRequest;
            cancel();
            r.accept(p);
            return;
        }
        if (e.getButton() == MouseButton.SECONDARY) {
            if (!drawing.isEmpty()) {
                drawing.remove(drawing.size() - 1);
            }
        } else if (e.getClickCount() >= 2) {
            finishOutline();
            return;
        } else {
            drawing.add(p);
        }
        redraw();
    }

    /** The outline being edited, moved or resized to the mouse position p. */
    private Contour edited(Contour.Point p) {
        if (edit == null || p == null || editStart == null) {
            return null;
        }
        double dx = p.x() - editStart.x(), dy = p.y() - editStart.y();
        if (edit.bezierHandle()) {
            return movedHandle(editOriginal.toBezier(), edit.index(), edit.handle() >= Hit.OUT_BASE, dx, dy, editAlt);
        }
        if (edit.point()) {
            return movedPoint(editOriginal, edit.index(), dx, dy);
        }
        if (edit.handle() == Hit.MOVE) {
            return editOriginal.transformed(q -> new Contour.Point(q.x() + dx, q.y() + dy));
        }
        double[] b = bounds(editOriginal);
        double[][] corners = {{b[0], b[1]}, {b[2], b[1]}, {b[2], b[3]}, {b[0], b[3]}};
        double[] corner = corners[edit.handle()];
        double[] anchor = corners[(edit.handle() + 2) % 4];
        double sx = scale(p.x() - anchor[0], corner[0] - anchor[0]);
        double sy = scale(p.y() - anchor[1], corner[1] - anchor[1]);
        return editOriginal.transformed(q -> new Contour.Point(anchor[0] + (q.x() - anchor[0]) * sx,
                anchor[1] + (q.y() - anchor[1]) * sy));
    }

    /** Point k moved by dx/dy; its Bézier handles go along. */
    private static Contour movedPoint(Contour c, int k, double dx, double dy) {
        List<Contour.Point> pts = new ArrayList<>(c.points());
        Contour.Point q = pts.get(k);
        pts.set(k, new Contour.Point(q.x() + dx, q.y() + dy));
        List<Contour.Point> h = null;
        if (c.isBezier()) {
            h = new ArrayList<>(c.handles());
            for (int j = 2 * k; j <= 2 * k + 1; j++) {
                h.set(j, new Contour.Point(h.get(j).x() + dx, h.get(j).y() + dy));
            }
        }
        return c.withPoints(pts, h);
    }

    /**
     * Bézier handle of point k moved by dx/dy. The other handle of the point
     * turns to the opposite side keeping its length (round point); with
     * alone (Alt) it stays where it is (corner).
     */
    private static Contour movedHandle(Contour c, int k, boolean out, double dx, double dy, boolean alone) {
        List<Contour.Point> h = new ArrayList<>(c.handles());
        Contour.Point a = c.points().get(k);
        int mine = 2 * k + (out ? 1 : 0), other = 2 * k + (out ? 0 : 1);
        Contour.Point m = new Contour.Point(h.get(mine).x() + dx, h.get(mine).y() + dy);
        h.set(mine, m);
        if (!alone) {
            double mx = m.x() - a.x(), my = m.y() - a.y();
            double ml = Math.hypot(mx, my);
            double ol = Math.hypot(h.get(other).x() - a.x(), h.get(other).y() - a.y());
            if (ol < 1e-6) {
                ol = ml;                        // corner point: mirror the handle
            }
            if (ml > 1e-6) {
                h.set(other, new Contour.Point(a.x() - mx / ml * ol, a.y() - my / ml * ol));
            }
        }
        return c.withHandles(h);
    }

    /** Double click on a point: a corner gets round handles, a round point becomes a corner. */
    private void toggleRound(boolean tool, int contour, int k) {
        Contour c = regionOf(tool).contours().get(contour).toBezier();
        List<Contour.Point> pts = c.points();
        List<Contour.Point> h = new ArrayList<>(c.handles());
        Contour.Point a = pts.get(k);
        boolean corner = h.get(2 * k).equals(a) && h.get(2 * k + 1).equals(a);
        if (corner) {
            int n = pts.size();
            Contour.Point prev = pts.get((k - 1 + n) % n), next = pts.get((k + 1) % n);
            double tx = (next.x() - prev.x()) / 6, ty = (next.y() - prev.y()) / 6;
            h.set(2 * k, new Contour.Point(a.x() - tx, a.y() - ty));
            h.set(2 * k + 1, new Contour.Point(a.x() + tx, a.y() + ty));
        } else {
            h.set(2 * k, a);
            h.set(2 * k + 1, a);
        }
        List<Contour> l = new ArrayList<>(regionOf(tool).contours());
        l.set(contour, c.withHandles(h));
        commit(tool, l);
    }

    // ------------------------------------------------------------------
    // drawing a Bézier curve (pen)
    // ------------------------------------------------------------------
    private void bezierPressed(MouseEvent e, Contour.Point p) {
        ViewMapping m = mapping();
        if (drawing.size() >= 3 && m != null) {
            javafx.geometry.Point2D first = m.toLayer(drawing.get(0).x(), drawing.get(0).y());
            if (e.getClickCount() >= 2 || Math.hypot(first.getX() - e.getX(), first.getY() - e.getY()) <= 8) {
                if (e.getClickCount() >= 2 && drawing.size() > 3) {
                    // the first click of the double click set a point: drop it
                    drawing.remove(drawing.size() - 1);
                    drawingHandles.remove(drawingHandles.size() - 1);
                    drawingHandles.remove(drawingHandles.size() - 1);
                }
                finishOutline();
                return;
            }
        }
        drawing.add(p);
        drawingHandles.add(p);
        drawingHandles.add(p);
        bezierDrag = true;
        hover = null;
        redraw();
    }

    /**
     * true while the editor with this layer is on the screen: the keys act
     * only there (Backspace in the lighttable stays "delete photo").
     */
    private boolean inShownEditor() {
        for (javafx.scene.Node n = this; n != null; n = n.getParent()) {
            if (!n.isVisible()) {
                return false;
            }
        }
        return getScene() != null && getScene().getWindow() != null && getScene().getWindow().isFocused();
    }

    // ------------------------------------------------------------------
    // editing single points (LightZone's EditCurveMode and CurveNudger)
    // ------------------------------------------------------------------
    /** Arrow keys move the chosen point (or the whole selection), Delete removes it, Escape unchooses. */
    private boolean editKey(javafx.scene.input.KeyEvent e) {
        boolean tool = selTool && selContour >= 0;
        Region region = regionOf(tool);
        if (!editable(tool) || region.isEmpty()) {
            return false;
        }
        boolean outline = selContour >= 0 && selContour < region.contours().size();
        boolean chosen = outline && selPoint >= 0 && selPoint < region.contours().get(selContour).points().size();
        switch (e.getCode()) {
            case ESCAPE -> {
                selContour = -1;
                selPoint = -1;
                redraw();
                return true;
            }
            case DELETE, BACK_SPACE -> {
                if (chosen) {
                    deletePoint(tool, selContour, selPoint);
                    return true;
                }
                if (outline) {
                    // no point chosen: the clicked outline goes
                    List<Contour> l = new ArrayList<>(region.contours());
                    l.remove(selContour);
                    selContour = -1;
                    selPoint = -1;
                    commit(tool, l);
                    return true;
                }
                return false;
            }
            case LEFT, RIGHT, UP, DOWN -> {
                ViewMapping m = mapping();
                if (m == null) {
                    return false;
                }
                // one screen pixel in pixels of the original, Shift: ten
                javafx.geometry.Point2D a = m.toLayer(0, 0), b = m.toLayer(1000, 0);
                double perScreenPixel = 1000 / Math.max(1e-6, b.getX() - a.getX());
                double step = perScreenPixel * (e.isShiftDown() ? 10 : 1);
                double dx = e.getCode() == KeyCode.LEFT ? -step : e.getCode() == KeyCode.RIGHT ? step : 0;
                double dy = e.getCode() == KeyCode.UP ? -step : e.getCode() == KeyCode.DOWN ? step : 0;
                List<Contour> l = new ArrayList<>(region.contours());
                for (int ci = 0; ci < l.size(); ci++) {
                    if (outline && ci != selContour) {
                        continue;                   // only the clicked outline
                    }
                    Contour c = l.get(ci);
                    l.set(ci, chosen ? movedPoint(c, selPoint, dx, dy)
                            : c.transformed(q -> new Contour.Point(q.x() + dx, q.y() + dy)));
                }
                commit(tool, l);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** Inserts a point on the segment of the outline nearest to p. */
    private void insertPoint(boolean tool, int contour, Contour.Point p) {
        if (p == null) {
            return;
        }
        Contour c = regionOf(tool).contours().get(contour);
        if (c.isBezier()) {
            insertBezierPoint(tool, contour, c, p);
            return;
        }
        List<Contour.Point> pts = new ArrayList<>(c.points());
        int n = pts.size();
        int best = 0;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            Contour.Point a = pts.get(i), b = pts.get((i + 1) % n);
            double d = segmentDistance(p, a, b);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        pts.add(best + 1, p);
        List<Contour> l = new ArrayList<>(regionOf(tool).contours());
        l.set(contour, c.withPoints(pts, null));
        selTool = tool;
        selContour = contour;
        selPoint = best + 1;
        commit(tool, l);
    }

    /**
     * Inserts a point on a Bézier curve where it is nearest to p: the segment
     * is split (de Casteljau), so the shape stays the same.
     */
    private void insertBezierPoint(boolean tool, int contour, Contour c, Contour.Point p) {
        int n = c.points().size();
        int best = 0;
        double bestT = 0.5, bestDist = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            Contour.Point p0 = c.points().get(i), p1 = c.handleOut(i), p2 = c.handleIn((i + 1) % n),
                    p3 = c.points().get((i + 1) % n);
            for (int s = 1; s < 64; s++) {
                double t = s / 64.0, u = 1 - t;
                double x = u * u * u * p0.x() + 3 * u * u * t * p1.x() + 3 * u * t * t * p2.x() + t * t * t * p3.x();
                double y = u * u * u * p0.y() + 3 * u * u * t * p1.y() + 3 * u * t * t * p2.y() + t * t * t * p3.y();
                double d = Math.hypot(x - p.x(), y - p.y());
                if (d < bestDist) {
                    bestDist = d;
                    best = i;
                    bestT = t;
                }
            }
        }
        int i1 = (best + 1) % n;
        Contour.Point p0 = c.points().get(best), p1 = c.handleOut(best), p2 = c.handleIn(i1), p3 = c.points().get(i1);
        Contour.Point q0 = lerp(p0, p1, bestT), q1 = lerp(p1, p2, bestT), q2 = lerp(p2, p3, bestT);
        Contour.Point r0 = lerp(q0, q1, bestT), r1 = lerp(q1, q2, bestT);
        Contour.Point s = lerp(r0, r1, bestT);
        List<Contour.Point> pts = new ArrayList<>(c.points());
        List<Contour.Point> h = new ArrayList<>(c.handles());
        h.set(2 * best + 1, q0);
        h.set(2 * i1, q2);
        pts.add(best + 1, s);
        h.add(2 * (best + 1), r1);
        h.add(2 * (best + 1), r0);
        List<Contour> l = new ArrayList<>(regionOf(tool).contours());
        l.set(contour, c.withPoints(pts, h));
        selTool = tool;
        selContour = contour;
        selPoint = best + 1;
        commit(tool, l);
    }

    private static Contour.Point lerp(Contour.Point a, Contour.Point b, double t) {
        return new Contour.Point(a.x() + (b.x() - a.x()) * t, a.y() + (b.y() - a.y()) * t);
    }

    /** Removes a point; an outline keeps at least three. */
    private void deletePoint(boolean tool, int contour, int index) {
        Contour c = regionOf(tool).contours().get(contour);
        if (c.points().size() <= 3 || index < 0 || index >= c.points().size()) {
            return;
        }
        List<Contour.Point> pts = new ArrayList<>(c.points());
        pts.remove(index);
        List<Contour.Point> h = null;
        if (c.isBezier()) {
            h = new ArrayList<>(c.handles());
            h.remove(2 * index + 1);
            h.remove(2 * index);
        }
        List<Contour> l = new ArrayList<>(regionOf(tool).contours());
        l.set(contour, c.withPoints(pts, h));
        selPoint = -1;
        commit(tool, l);
    }

    /** The yellow selection or the area of the shown tool. */
    private Region regionOf(boolean tool) {
        return tool ? (shown != null ? shown.getRegion() : Region.EMPTY) : selection;
    }

    private boolean editable(boolean tool) {
        return !isBusy() && (tool ? shown != null && !shown.isLocked() && toolRegionEdited != null
                : selectionEdited != null);
    }

    /** Hands the changed outlines on: to the selection or straight into the tool (as in LightZone). */
    private void commit(boolean tool, List<Contour> contours) {
        Region next = contours.isEmpty() ? Region.EMPTY : regionOf(tool).withContours(contours);
        if (tool) {
            if (shown != null && toolRegionEdited != null) {
                toolRegionEdited.accept(shown, next);  // the tool list shows the tool again (redraw)
            }
        } else {
            selection = next;
            if (selectionEdited != null) {
                selectionEdited.accept(selection);
            }
        }
        redraw();
    }

    private static double segmentDistance(Contour.Point p, Contour.Point a, Contour.Point b) {
        double vx = b.x() - a.x(), vy = b.y() - a.y();
        double len2 = vx * vx + vy * vy;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((p.x() - a.x()) * vx + (p.y() - a.y()) * vy) / len2));
        return Math.hypot(p.x() - (a.x() + t * vx), p.y() - (a.y() + t * vy));
    }

    private static double scale(double now, double was) {
        if (Math.abs(was) < 1e-9) {
            return 1;
        }
        double s = now / was;
        return Math.abs(s) < 0.01 ? Math.copySign(0.01, s == 0 ? 1 : s) : s;
    }

    /** {minX, minY, maxX, maxY} of an outline. */
    private static double[] bounds(Contour c) {
        double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Contour.Point q : c.points()) {
            b[0] = Math.min(b[0], q.x());
            b[1] = Math.min(b[1], q.y());
            b[2] = Math.max(b[2], q.x());
            b[3] = Math.max(b[3], q.y());
        }
        return b;
    }

    private void finishOutline() {
        if (bezierRequest != null) {
            List<Contour.Point> pts = List.copyOf(drawing);
            List<Contour.Point> h = List.copyOf(drawingHandles);
            BiConsumer<List<Contour.Point>, List<Contour.Point>> r = bezierRequest;
            cancel();
            if (pts.size() >= 3 && h.size() == 2 * pts.size()) {
                r.accept(pts, h);
            }
            return;
        }
        if (outlineRequest == null) {
            return;
        }
        List<Contour.Point> pts = thin(drawing);
        Consumer<List<Contour.Point>> r = outlineRequest;
        cancel();
        if (pts.size() >= 3) {
            r.accept(pts);
        }
    }

    /** At most 200 points (freehand outlines can have many). */
    private static List<Contour.Point> thin(List<Contour.Point> pts) {
        if (pts.size() <= 200) {
            return List.copyOf(pts);
        }
        List<Contour.Point> out = new ArrayList<>();
        double step = pts.size() / 200.0;
        for (double i = 0; i < pts.size(); i += step) {
            out.add(pts.get((int) i));
        }
        return out;
    }

    // ------------------------------------------------------------------
    // coordinates
    // ------------------------------------------------------------------
    private ViewMapping mapping() {
        return ViewMapping.of(view, preview, this);
    }

    /**
     * @param clamp true = points outside the image are moved to its edge
     * (while dragging), false = they give null
     */
    private Contour.Point toOriginal(double lx, double ly, boolean clamp) {
        ViewMapping m = mapping();
        if (m == null) {
            return null;
        }
        double[] p = m.fromLayer(lx, ly, clamp);
        return p == null ? null : new Contour.Point(p[0], p[1]);
    }

    /** Pixel of the original under the scene position, or null outside the shown photo. */
    public Contour.Point originalAt(double sceneX, double sceneY) {
        javafx.geometry.Point2D l = sceneToLocal(sceneX, sceneY);
        return l == null ? null : toOriginal(l.getX(), l.getY(), false);
    }

    // ------------------------------------------------------------------
    // drawing
    // ------------------------------------------------------------------
    public void redraw() {
        if (edit != null) {
            return;                             // keep the pressed node while dragging
        }
        getChildren().clear();
        ViewMapping m = mapping();
        if (m == null) {
            return;
        }
        for (int i = 0; areasVisible.get() && i < selection.contours().size(); i++) {
            outlineWithHandles(false, i, selection.contours().get(i), m);
        }
        if (areasVisible.get() && selection.inverted() && !selection.isEmpty()) {
            Text t = new Text(labelX(m), labelY(m) + 20, I18n.t("overlay.inverted"));
            t.setFill(OUTLINE);
            t.setMouseTransparent(true);
            getChildren().add(t);
        }
        if (shown != null && areasVisible.get()) {
            Region r = shown.getRegion();
            for (int i = 0; i < r.contours().size(); i++) {
                Contour c = r.contours().get(i);
                if (!c.hasSource()) {
                    outlineWithHandles(true, i, c, m);   // the tool's own area: editable
                    continue;
                }
                getChildren().add(path(c, m, OUTLINE, false));
                Contour.Point t = c.center();
                javafx.geometry.Point2D from = m.toLayer(c.sourceX(), c.sourceY());
                javafx.geometry.Point2D to = m.toLayer(t.x(), t.y());
                Line l = new Line(from.getX(), from.getY(), to.getX(), to.getY());
                l.setStroke(SOURCE);
                l.getStrokeDashArray().addAll(4.0, 4.0);
                Circle s = new Circle(from.getX(), from.getY(), 5, Color.TRANSPARENT);
                s.setStroke(SOURCE);
                s.setStrokeWidth(2);
                l.setMouseTransparent(true);
                s.setMouseTransparent(true);
                getChildren().addAll(l, s);
            }
            if (r.inverted() && !r.isEmpty()) {
                Text t = new Text(labelX(m), labelY(m) + 38, I18n.t("overlay.outside", shown.title()));
                t.setFill(TOOL_AREA);
                t.setMouseTransparent(true);
                getChildren().add(t);
            }
        }
        if (bezierRequest != null && !drawing.isEmpty()) {
            drawBezierInProgress(m);
        } else if (!drawing.isEmpty()) {
            Polyline line = new Polyline();
            for (Contour.Point p : drawing) {
                javafx.geometry.Point2D q = m.toLayer(p.x(), p.y());
                line.getPoints().addAll(q.getX(), q.getY());
            }
            if (!freehand && hover != null) {
                javafx.geometry.Point2D q = m.toLayer(hover.x(), hover.y());
                line.getPoints().addAll(q.getX(), q.getY());   // rubber band
            }
            line.setStroke(Color.WHITE);
            line.setStrokeWidth(1.5);
            line.setMouseTransparent(true);
            getChildren().add(line);
            if (!freehand) {
                for (Contour.Point p : drawing) {
                    javafx.geometry.Point2D q = m.toLayer(p.x(), p.y());
                    Circle c = new Circle(q.getX(), q.getY(), 3, Color.WHITE);
                    c.setMouseTransparent(true);
                    getChildren().add(c);
                }
            }
        }
        if (dragStart != null && dragNow != null && (boxRequest != null || circleRequest != null)) {
            javafx.geometry.Point2D q0 = m.toLayer(dragStart.x(), dragStart.y());
            javafx.geometry.Point2D q1 = m.toLayer(dragNow.x(), dragNow.y());
            double x0 = q0.getX(), y0 = q0.getY();
            double x1 = q1.getX(), y1 = q1.getY();
            javafx.scene.shape.Shape live;
            if (circleRequest != null) {
                live = new Circle(x0, y0, Math.hypot(x1 - x0, y1 - y0));
            } else if (boxEllipse) {
                live = new javafx.scene.shape.Ellipse((x0 + x1) / 2, (y0 + y1) / 2, Math.abs(x1 - x0) / 2, Math.abs(y1 - y0) / 2);
            } else {
                live = new javafx.scene.shape.Rectangle(Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0));
            }
            live.setFill(Color.color(1, 1, 1, 0.08));
            live.setStroke(Color.WHITE);
            live.setStrokeWidth(1.5);
            live.getStrokeDashArray().addAll(5.0, 4.0);
            live.setMouseTransparent(true);
            getChildren().add(live);
        }
    }

    /**
     * An outline and, when editable, its handles: drag the outline to move,
     * the corners to resize, the points (outlines with few points) one by one.
     */
    private void outlineWithHandles(boolean tool, int i, Contour c, ViewMapping m) {
        Color color = tool ? TOOL_AREA : OUTLINE;
        Path outline = path(c, m, color, tool);
        boolean pointwise = c.points().size() <= MAX_POINT_HANDLES;
        boolean editable = editable(tool);
        if (editable) {
            outline.setMouseTransparent(false);
            outline.setCursor(Cursor.MOVE);
            outline.setUserData(new Hit(tool, i, Hit.MOVE));
            String tip = I18n.t(pointwise ? "overlay.outlineTip" : "overlay.outlineFreehandTip");
            if (tool) {
                tip = I18n.t("overlay.toolOutline", shown.title()) + "\n" + tip;
            }
            javafx.scene.control.Tooltip.install(outline, new javafx.scene.control.Tooltip(tip));
        }
        getChildren().add(outline);
        if (!editable) {
            return;
        }
        // selection: white handles, chosen point yellow; tool area: orange handles, chosen point white
        Color fill = tool ? TOOL_AREA : Color.WHITE;
        Color chosenFill = tool ? Color.WHITE : OUTLINE;
        double[] b = bounds(c);
        double[][] corners = {{b[0], b[1]}, {b[2], b[1]}, {b[2], b[3]}, {b[0], b[3]}};
        Cursor[] cursors = {Cursor.NW_RESIZE, Cursor.NE_RESIZE, Cursor.SE_RESIZE, Cursor.SW_RESIZE};
        for (int h = 0; h < 4; h++) {
            javafx.geometry.Point2D q = m.toLayer(corners[h][0], corners[h][1]);
            javafx.scene.shape.Rectangle handle = new javafx.scene.shape.Rectangle(q.getX() - 5, q.getY() - 5, 10, 10);
            handle.setFill(fill);
            handle.setStroke(Color.web("#333333"));
            handle.setCursor(cursors[h]);
            handle.setUserData(new Hit(tool, i, h));
            getChildren().add(handle);
        }
        if (pointwise && tool == selTool && i == selContour && selPoint >= 0 && selPoint < c.points().size()
                && (c.isBezier() || c.smooth())) {
            // Bézier handles of the chosen point (a round outline shows the handles it would get)
            Contour b2 = c.toBezier();
            Contour.Point a = b2.points().get(selPoint);
            javafx.geometry.Point2D qa = m.toLayer(a.x(), a.y());
            javafx.scene.control.Tooltip htip = new javafx.scene.control.Tooltip(I18n.t("overlay.handleTip"));
            for (int side = 0; side < 2; side++) {
                Contour.Point hp = side == 0 ? b2.handleIn(selPoint) : b2.handleOut(selPoint);
                javafx.geometry.Point2D qh = m.toLayer(hp.x(), hp.y());
                if (Math.hypot(qh.getX() - qa.getX(), qh.getY() - qa.getY()) < 3) {
                    continue;                   // corner: no handle to grab (double click makes it round)
                }
                Line stick = new Line(qa.getX(), qa.getY(), qh.getX(), qh.getY());
                stick.setStroke(Color.web("#dddddd"));
                stick.setMouseTransparent(true);
                javafx.scene.shape.Rectangle knob = new javafx.scene.shape.Rectangle(qh.getX() - 4, qh.getY() - 4, 8, 8);
                knob.setRotate(45);
                knob.setFill(SOURCE);
                knob.setStroke(Color.web("#333333"));
                knob.setCursor(Cursor.HAND);
                knob.setUserData(new Hit(tool, i, (side == 0 ? Hit.IN_BASE : Hit.OUT_BASE) + selPoint));
                javafx.scene.control.Tooltip.install(knob, htip);
                getChildren().addAll(stick, knob);
            }
        }
        if (pointwise) {
            javafx.scene.control.Tooltip tip = new javafx.scene.control.Tooltip(I18n.t("overlay.pointTip"));
            for (int k = 0; k < c.points().size(); k++) {
                Contour.Point pt = c.points().get(k);
                javafx.geometry.Point2D q = m.toLayer(pt.x(), pt.y());
                Circle dot = new Circle(q.getX(), q.getY(), 4);
                boolean chosen = tool == selTool && i == selContour && k == selPoint;
                dot.setFill(chosen ? chosenFill : fill);
                dot.setStroke(Color.web("#333333"));
                dot.setCursor(Cursor.HAND);
                dot.setUserData(new Hit(tool, i, Hit.POINT_BASE + k));
                javafx.scene.control.Tooltip.install(dot, tip);
                getChildren().add(dot);
            }
        }
    }

    /** The Bézier curve being drawn, the rubber band to the mouse and the handles of the last point. */
    private void drawBezierInProgress(ViewMapping m) {
        Path path = new Path();
        javafx.geometry.Point2D s = m.toLayer(drawing.get(0).x(), drawing.get(0).y());
        path.getElements().add(new MoveTo(s.getX(), s.getY()));
        for (int i = 1; i < drawing.size(); i++) {
            javafx.geometry.Point2D c1 = m.toLayer(drawingHandles.get(2 * (i - 1) + 1).x(), drawingHandles.get(2 * (i - 1) + 1).y());
            javafx.geometry.Point2D c2 = m.toLayer(drawingHandles.get(2 * i).x(), drawingHandles.get(2 * i).y());
            javafx.geometry.Point2D q = m.toLayer(drawing.get(i).x(), drawing.get(i).y());
            path.getElements().add(new CubicCurveTo(c1.getX(), c1.getY(), c2.getX(), c2.getY(), q.getX(), q.getY()));
        }
        if (hover != null && !bezierDrag) {
            Contour.Point lastOut = drawingHandles.get(drawingHandles.size() - 1);
            javafx.geometry.Point2D c1 = m.toLayer(lastOut.x(), lastOut.y());
            javafx.geometry.Point2D q = m.toLayer(hover.x(), hover.y());
            path.getElements().add(new CubicCurveTo(c1.getX(), c1.getY(), q.getX(), q.getY(), q.getX(), q.getY()));
        }
        path.setStroke(Color.WHITE);
        path.setStrokeWidth(1.5);
        path.setMouseTransparent(true);
        getChildren().add(path);
        for (int i = 0; i < drawing.size(); i++) {
            javafx.geometry.Point2D q = m.toLayer(drawing.get(i).x(), drawing.get(i).y());
            Circle c = new Circle(q.getX(), q.getY(), i == 0 ? 5 : 3, i == 0 ? OUTLINE : Color.WHITE);
            c.setMouseTransparent(true);
            getChildren().add(c);
        }
        int last = drawing.size() - 1;
        javafx.geometry.Point2D qa = m.toLayer(drawing.get(last).x(), drawing.get(last).y());
        for (int side = 0; side < 2; side++) {
            Contour.Point hp = drawingHandles.get(2 * last + side);
            javafx.geometry.Point2D qh = m.toLayer(hp.x(), hp.y());
            if (Math.hypot(qh.getX() - qa.getX(), qh.getY() - qa.getY()) < 2) {
                continue;
            }
            Line stick = new Line(qa.getX(), qa.getY(), qh.getX(), qh.getY());
            stick.setStroke(Color.web("#dddddd"));
            Circle knob = new Circle(qh.getX(), qh.getY(), 3, SOURCE);
            stick.setMouseTransparent(true);
            knob.setMouseTransparent(true);
            getChildren().addAll(stick, knob);
        }
    }

    private static double labelX(ViewMapping m) {
        return Math.max(0, m.viewInLayer().getMinX()) + 8;
    }

    private static double labelY(ViewMapping m) {
        return Math.max(0, m.viewInLayer().getMinY());
    }

    private static Path path(Contour c, ViewMapping m, Color color, boolean dashed) {
        java.awt.Shape shape = m.toLayer(c.shape(1, 0, 0));
        Path path = new Path();
        double[] co = new double[6];
        for (PathIterator it = shape.getPathIterator(null); !it.isDone(); it.next()) {
            switch (it.currentSegment(co)) {
                case PathIterator.SEG_MOVETO -> path.getElements().add(new MoveTo(co[0], co[1]));
                case PathIterator.SEG_LINETO -> path.getElements().add(new LineTo(co[0], co[1]));
                case PathIterator.SEG_QUADTO -> path.getElements().add(new QuadCurveTo(co[0], co[1], co[2], co[3]));
                case PathIterator.SEG_CUBICTO -> path.getElements().add(new CubicCurveTo(co[0], co[1], co[2], co[3], co[4], co[5]));
                case PathIterator.SEG_CLOSE -> path.getElements().add(new ClosePath());
                default -> {
                }
            }
        }
        path.setStroke(color);
        path.setStrokeWidth(1.5);
        if (dashed) {
            path.getStrokeDashArray().addAll(6.0, 4.0);
        }
        path.setFill(Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.08));
        path.setMouseTransparent(true);
        return path;
    }
}
