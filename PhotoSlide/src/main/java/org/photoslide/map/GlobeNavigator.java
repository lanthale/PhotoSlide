package org.photoslide.map;

import com.jogamp.newt.event.MouseAdapter;
import com.jogamp.newt.event.MouseEvent;
import com.jogamp.newt.opengl.GLWindow;
import gov.nasa.worldwind.SceneController;
import gov.nasa.worldwind.View;
import gov.nasa.worldwind.geom.Angle;
import gov.nasa.worldwind.geom.Position;
import gov.nasa.worldwind.pick.PickedObject;
import gov.nasa.worldwind.pick.PickedObjectList;
import gov.nasa.worldwind.view.orbit.OrbitView;
import java.awt.Point;
import java.util.function.BiConsumer;

/**
 * Mouse navigation of the globe with NEWT events (WorldWind's own input
 * handler needs AWT): drag = pan, right drag / shift drag = rotate and tilt,
 * wheel = zoom, click = pick. Runs on the NEWT event thread.
 */
class GlobeNavigator extends MouseAdapter {

    private static final double MIN_ZOOM = 150;
    private static final double MAX_ZOOM = 4.0e7;
    /** Zoom factor per notch of a mouse wheel. */
    private static final double WHEEL_ZOOM_STEP = 1.12;
    /** Zoom factor per unit of a trackpad scroll event (many come per gesture). */
    private static final double TRACKPAD_ZOOM_STEP = 1.015;
    /** Wheel events closer together than this belong to a trackpad gesture. */
    private static final long WHEEL_STREAM_MS = 40;
    /** Accelerated or momentum events can be large: at most this many units per event. */
    private static final double MAX_WHEEL_AMOUNT = 3;

    private final NewtWorldWindow wwd;
    private final BiConsumer<Object, Point> onPicked;
    private int lastX, lastY;
    private boolean rotating;
    private long lastWheelMs;

    /**
     * @param onPicked gets the user object of the clicked renderable and the
     * click position in window units (JavaFX units of the canvas)
     */
    GlobeNavigator(NewtWorldWindow wwd, BiConsumer<Object, Point> onPicked) {
        this.wwd = wwd;
        this.onPicked = onPicked;
    }

    /**
     * NEWT mouse events are in pixel units, and so is the WorldWind viewport
     * (the GL surface): picking and panning use them unchanged.
     */
    private static Point pixelPoint(MouseEvent e) {
        return new Point(e.getX(), e.getY());
    }

    /** WorldWind's picking and screen point methods count from the bottom (GL). */
    private Point glPoint(Point p) {
        return new Point(p.x, wwd.getGLWindow().getSurfaceHeight() - 1 - p.y);
    }

    /** Pixel units to window units (as JavaFX positions nodes). */
    private Point toWindowUnits(Point p) {
        GLWindow w = wwd.getGLWindow();
        double sx = w.getWidth() > 0 ? (double) w.getSurfaceWidth() / w.getWidth() : 1;
        double sy = w.getHeight() > 0 ? (double) w.getSurfaceHeight() / w.getHeight() : 1;
        return new Point((int) Math.round(p.x / sx), (int) Math.round(p.y / sy));
    }

    @Override
    public void mousePressed(MouseEvent e) {
        Point p = pixelPoint(e);
        lastX = p.x;
        lastY = p.y;
        rotating = e.getButton() == MouseEvent.BUTTON3 || e.isShiftDown() || e.isControlDown();
        View view = wwd.getView();
        if (view != null) {
            view.stopAnimations();
            view.stopMovement();
        }
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (!(wwd.getView() instanceof OrbitView view)) {
            return;
        }
        Point p = pixelPoint(e);
        int dx = p.x - lastX;
        int dy = p.y - lastY;
        if (rotating) {
            view.setHeading(normalize(view.getHeading().degrees - dx * 0.4));
            double pitch = Math.max(0, Math.min(80, view.getPitch().degrees - dy * 0.4));
            view.setPitch(Angle.fromDegrees(pitch));
        } else {
            Point a = glPoint(new Point(lastX, lastY));
            Point b = glPoint(p);
            Position from = view.computePositionFromScreenPoint(a.x, a.y);
            Position to = view.computePositionFromScreenPoint(b.x, b.y);
            Position center = view.getCenterPosition();
            if (from != null && to != null) {
                double lat = clamp(center.getLatitude().degrees + from.getLatitude().degrees - to.getLatitude().degrees, -89, 89);
                double lon = Angle.normalizedLongitude(Angle.fromDegrees(
                        center.getLongitude().degrees + from.getLongitude().degrees - to.getLongitude().degrees)).degrees;
                view.setCenterPosition(onGround(lat, lon));
            } else {
                // beside the globe: move proportional to the altitude
                double degPerPixel = view.getZoom() / 6.371e6 * 57.3 / Math.max(1, wwd.getGLWindow().getSurfaceHeight());
                double lat = clamp(center.getLatitude().degrees + dy * degPerPixel, -89, 89);
                double lon = Angle.normalizedLongitude(Angle.fromDegrees(center.getLongitude().degrees - dx * degPerPixel)).degrees;
                view.setCenterPosition(onGround(lat, lon));
            }
        }
        lastX = p.x;
        lastY = p.y;
        wwd.redraw();
    }

    @Override
    public void mouseWheelMoved(MouseEvent e) {
        if (!(wwd.getView() instanceof OrbitView view)) {
            return;
        }
        float[] rot = e.getRotation();
        // vertical only: a sideways swipe on the trackpad does not zoom
        // (shift + wheel turns into a horizontal rotation on macOS)
        float amount = rot[1] != 0 ? rot[1] : (e.isShiftDown() ? rot[0] : 0);
        if (amount == 0) {
            return;
        }
        // a trackpad (two fingers) sends a dense stream of events, with
        // momentum after the fingers lift: each of them zooms much less than
        // a notch of a mouse wheel, else the globe races away
        long now = e.getWhen();
        boolean stream = now - lastWheelMs < WHEEL_STREAM_MS;
        lastWheelMs = now;
        double step = stream ? TRACKPAD_ZOOM_STEP : WHEEL_ZOOM_STEP;
        // the first event of a gesture counts as one notch at most
        double max = stream ? MAX_WHEEL_AMOUNT : 1;
        double factor = Math.pow(step, -clamp(amount, -max, max));
        view.setZoom(clamp(view.getZoom() * factor, MIN_ZOOM, MAX_ZOOM));
        wwd.redraw();
    }

    @Override
    public void mouseClicked(MouseEvent e) {
        if (e.getButton() != MouseEvent.BUTTON1) {
            return;
        }
        Point p = pixelPoint(e);
        SceneController sc = wwd.getSceneController();
        if (sc == null) {
            return;
        }
        // the scene controller picks in GL coordinates: origin bottom left
        sc.setPickPoint(glPoint(p));
        try {
            wwd.redrawNow();
            // WorldWindowImpl.getObjectsAtCurrentPosition() always answers null
            PickedObjectList picked = sc.getPickedObjectList();
            PickedObject top = picked != null ? picked.getTopPickedObject() : null;
            if (top != null && !top.isTerrain()) {
                onPicked.accept(top.getObject(), toWindowUnits(p));
            } else if (e.getClickCount() == 2 && top != null && wwd.getView() instanceof OrbitView view) {
                // double click on the ground: fly closer
                Position pos = top.getPosition();
                if (pos != null) {
                    view.setCenterPosition(onGround(pos.getLatitude().degrees, pos.getLongitude().degrees));
                    view.setZoom(clamp(view.getZoom() / 2.5, MIN_ZOOM, MAX_ZOOM));
                }
            }
        } finally {
            sc.setPickPoint(null);
            wwd.redraw();
        }
    }

    /** The orbit center on the (exaggerated) terrain, so the camera stays above the mountains. */
    private Position onGround(double lat, double lon) {
        double elevation = wwd.getModel().getGlobe().getElevation(Angle.fromDegrees(lat), Angle.fromDegrees(lon))
                * wwd.getSceneController().getVerticalExaggeration();
        return Position.fromDegrees(lat, lon, Math.max(0, elevation));
    }

    private static Angle normalize(double degrees) {
        return Angle.fromDegrees(((degrees % 360) + 360) % 360);
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
