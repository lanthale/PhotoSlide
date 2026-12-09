package org.photoslide.map;

import com.gluonhq.maps.MapLayer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.util.Duration;
import org.photoslide.I18n;

/**
 * The photos of the search index on a Gluon map: every photo is a dot (drawn
 * on one canvas, there may be thousands), every event a flag that can be
 * clicked; optionally the route of one event.
 */
public class PhotoMapLayer extends MapLayer {

    static final Color PHOTO_COLOR = Color.rgb(47, 125, 225, 0.85);
    static final Color ROUTE_COLOR = Color.web("#e1080fcc");
    private static final double DOT_RADIUS = 3.5;

    private final Canvas canvas = new Canvas();
    private final List<Flag> flags = new ArrayList<>();
    private final BiConsumer<GeoEvent, Point2D> onFlagClicked;
    private List<GeoEvent> events = List.of();
    private GeoEvent routeEvent;

    private record Flag(GeoEvent event, Node icon) {
    }

    /**
     * @param onFlagClicked gets the event and the screen position of the foot
     * of its flag
     */
    public PhotoMapLayer(BiConsumer<GeoEvent, Point2D> onFlagClicked) {
        this.onFlagClicked = onFlagClicked;
        canvas.setMouseTransparent(true);
        getChildren().add(canvas);
    }

    public void setEvents(List<GeoEvent> events) {
        this.events = List.copyOf(events);
        getChildren().removeIf(n -> n != canvas);
        flags.clear();
        for (GeoEvent event : this.events) {
            Node icon = FlagShape.node();
            icon.setCursor(Cursor.HAND);
            Tooltip tip = new Tooltip(I18n.t("mapView.flagTooltip", event.getName(), event.getPhotos().size()));
            tip.setShowDelay(Duration.millis(200));
            Tooltip.install(icon, tip);
            icon.setOnMouseClicked(e -> {
                if (e.isStillSincePress()) {
                    e.consume();
                    onFlagClicked.accept(event, icon.localToScreen(FlagShape.FOOT_X, FlagShape.HEIGHT));
                }
            });
            flags.add(new Flag(event, icon));
            getChildren().add(icon);
        }
        markDirty();
    }

    /**
     * The photo whose dot is at this point (in the coordinates of this
     * layer), the nearest if several; null if none.
     */
    public GeoPhoto photoAt(Point2D point) {
        double max = (DOT_RADIUS + 3) * (DOT_RADIUS + 3);
        GeoPhoto best = null;
        double bestDist = Double.MAX_VALUE;
        for (GeoEvent event : events) {
            for (GeoPhoto photo : event.getPhotos()) {
                Point2D p = getMapPoint(photo.lat(), photo.lon());
                if (p == null) {
                    continue;
                }
                double dx = p.getX() - point.getX();
                double dy = p.getY() - point.getY();
                double d = dx * dx + dy * dy;
                if (d <= max && d < bestDist) {
                    best = photo;
                    bestDist = d;
                }
            }
        }
        return best;
    }

    /** The route (photos in time order) of this event, null for none. */
    public void setRouteEvent(GeoEvent event) {
        this.routeEvent = event;
        markDirty();
    }

    /**
     * The zoom level the map shows. MapView.getZoom() answers the last one
     * set by code: wheel and pinch zooming change only this one.
     */
    public double getShownZoom() {
        return baseMap != null ? baseMap.zoom().get() : Double.NaN;
    }

    public GeoEvent getRouteEvent() {
        return routeEvent;
    }

    @Override
    protected void layoutLayer() {
        double w = getParent() instanceof Region r ? r.getWidth() : 0;
        double h = getParent() instanceof Region r ? r.getHeight() : 0;
        if (canvas.getWidth() != w || canvas.getHeight() != h) {
            canvas.setWidth(w);
            canvas.setHeight(h);
        }
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);
        // the photos near each flag joined in the order they were taken
        g.setStroke(PHOTO_COLOR.deriveColor(0, 1, 1, 0.75));
        g.setLineWidth(1.5);
        for (GeoEvent event : events) {
            if (event != routeEvent) {
                strokeTrack(g, event);
            }
        }
        g.setFill(PHOTO_COLOR);
        g.setStroke(Color.WHITE);
        g.setLineWidth(1);
        for (GeoEvent event : events) {
            for (GeoPhoto photo : event.getPhotos()) {
                Point2D p = getMapPoint(photo.lat(), photo.lon());
                if (p == null || p.getX() < -DOT_RADIUS || p.getY() < -DOT_RADIUS
                        || p.getX() > w + DOT_RADIUS || p.getY() > h + DOT_RADIUS) {
                    continue;
                }
                g.fillOval(p.getX() - DOT_RADIUS, p.getY() - DOT_RADIUS, 2 * DOT_RADIUS, 2 * DOT_RADIUS);
                g.strokeOval(p.getX() - DOT_RADIUS, p.getY() - DOT_RADIUS, 2 * DOT_RADIUS, 2 * DOT_RADIUS);
            }
        }
        if (routeEvent != null) {
            drawRoute(g, routeEvent);
        }
        for (Flag flag : flags) {
            Point2D p = getMapPoint(flag.event().getFlagLat(), flag.event().getFlagLon());
            if (p == null) {
                flag.icon().setVisible(false);
                continue;
            }
            flag.icon().setTranslateX(p.getX() - FlagShape.FOOT_X);
            flag.icon().setTranslateY(p.getY() - FlagShape.HEIGHT);
            flag.icon().setVisible(p.getX() > -FlagShape.WIDTH && p.getY() > -FlagShape.HEIGHT
                    && p.getX() < w + FlagShape.WIDTH && p.getY() < h + FlagShape.HEIGHT);
        }
    }

    /** The line through the photos near the flag of the event (see GeoEvent.getTrack). */
    private void strokeTrack(GraphicsContext g, GeoEvent event) {
        for (List<GeoPhoto> track : List.of(event.getTrack())) {
            g.beginPath();
            boolean first = true;
            for (GeoPhoto photo : track) {
                Point2D p = getMapPoint(photo.lat(), photo.lon());
                if (p == null) {
                    continue;
                }
                if (first) {
                    g.moveTo(p.getX(), p.getY());
                    first = false;
                } else {
                    g.lineTo(p.getX(), p.getY());
                }
            }
            g.stroke();
        }
    }

    private void drawRoute(GraphicsContext g, GeoEvent event) {
        List<GeoPhoto> photos = event.getPhotos();
        if (photos.size() < 2) {
            return;
        }
        g.setStroke(ROUTE_COLOR);
        g.setLineWidth(3);
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineJoin(StrokeLineJoin.ROUND);
        g.beginPath();
        boolean first = true;
        for (GeoPhoto photo : photos) {
            Point2D p = getMapPoint(photo.lat(), photo.lon());
            if (first) {
                g.moveTo(p.getX(), p.getY());
                first = false;
            } else {
                g.lineTo(p.getX(), p.getY());
            }
        }
        g.stroke();
        Point2D start = getMapPoint(photos.getFirst().lat(), photos.getFirst().lon());
        Point2D end = getMapPoint(photos.getLast().lat(), photos.getLast().lon());
        g.setLineWidth(2);
        g.setStroke(Color.WHITE);
        g.setFill(Color.web("#2e9e3e"));
        g.fillOval(start.getX() - 7, start.getY() - 7, 14, 14);
        g.strokeOval(start.getX() - 7, start.getY() - 7, 14, 14);
        g.setFill(Color.web("#c62828"));
        g.fillOval(end.getX() - 7, end.getY() - 7, 14, 14);
        g.strokeOval(end.getX() - 7, end.getY() - 7, 14, 14);
    }
}
