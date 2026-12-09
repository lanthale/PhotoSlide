package org.photoslide.map;

import com.gluonhq.maps.MapView;
import java.util.List;
import java.util.function.BiConsumer;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Point2D;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;

/** The 2D map (Gluon Maps, OpenStreetMap tiles) with all photos and the event flags. */
public class Map2DPane extends StackPane {

    private final MapView mapView = new MapView();
    private final PhotoMapLayer layer;
    private List<GeoEvent> events = List.of();
    /** Keep all events in view (on resizes, new data) until the user moves the map. */
    private boolean autoFit = true;
    private BiConsumer<GeoPhoto, Point2D> onPhotoClicked;

    public Map2DPane(BiConsumer<GeoEvent, Point2D> onEventClicked) {
        layer = new PhotoMapLayer(onEventClicked);
        mapView.addLayer(layer);
        mapView.setZoom(MapMath.MIN_ZOOM);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
        setMinSize(0, 0);

        Button zoomIn = zoomButton("ti-plus", "mapView.zoomIn", 1);
        Button zoomOut = zoomButton("ti-minus", "mapView.zoomOut", -1);
        VBox zoomBox = new VBox(4, zoomIn, zoomOut);
        zoomBox.setPickOnBounds(false);
        zoomBox.setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
        StackPane.setAlignment(zoomBox, Pos.TOP_LEFT);
        StackPane.setMargin(zoomBox, new Insets(10));

        Label attribution = new Label(I18n.t("mapView.osmAttribution"));
        attribution.setStyle("-fx-background-color: rgba(255,255,255,0.75); -fx-text-fill: #333; -fx-font-size: 10px; -fx-padding: 1 4 1 4;");
        StackPane.setAlignment(attribution, Pos.BOTTOM_RIGHT);
        attribution.setMouseTransparent(true);

        getChildren().addAll(mapView, zoomBox, attribution);

        mapView.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> autoFit = false);
        // the dots are drawn on a canvas: find the photo under the mouse
        mapView.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.isConsumed() || !e.isStillSincePress() || e.getButton() != MouseButton.PRIMARY || onPhotoClicked == null) {
                return;
            }
            GeoPhoto photo = layer.photoAt(layer.sceneToLocal(e.getSceneX(), e.getSceneY()));
            if (photo != null) {
                e.consume();
                onPhotoClicked.accept(photo, new Point2D(e.getScreenX(), e.getScreenY()));
            }
        });
        mapView.addEventHandler(MouseEvent.MOUSE_MOVED, e -> {
            boolean over = layer.photoAt(layer.sceneToLocal(e.getSceneX(), e.getSceneY())) != null;
            mapView.setCursor(over ? Cursor.HAND : null);
        });
        mapView.addEventFilter(ScrollEvent.ANY, e -> autoFit = false);
        mapView.addEventFilter(ZoomEvent.ANY, e -> autoFit = false);
        mapView.layoutBoundsProperty().addListener((o, oldB, newB) -> {
            if (autoFit && newB.getWidth() > 0 && newB.getHeight() > 0
                    && (oldB.getWidth() != newB.getWidth() || oldB.getHeight() != newB.getHeight())) {
                Platform.runLater(() -> {
                    if (autoFit) {
                        fitAll();
                    }
                });
            }
        });
    }

    private Button zoomButton(String icon, String tooltipKey, int delta) {
        Button b = new Button(null, new FontIcon(icon));
        b.setTooltip(new Tooltip(I18n.t(tooltipKey)));
        b.setFocusTraversable(false);
        b.setOnAction(e -> {
            autoFit = false;
            double shown = layer.getShownZoom();
            double current = Double.isNaN(shown) ? mapView.getZoom() : shown;
            setZoom(mapView, Math.max(MapMath.MIN_ZOOM, Math.min(MapMath.MAX_ZOOM + 2, Math.round(current) + delta)));
        });
        return b;
    }

    /** Gets the photo of a clicked dot and the screen position of the click. */
    public void setOnPhotoClicked(BiConsumer<GeoPhoto, Point2D> onPhotoClicked) {
        this.onPhotoClicked = onPhotoClicked;
    }

    public void setEvents(List<GeoEvent> events) {
        this.events = List.copyOf(events);
        GeoEvent route = layer.getRouteEvent();
        layer.setEvents(this.events);
        if (route != null && !this.events.contains(route)) {
            layer.setRouteEvent(null);
        }
        if (autoFit) {
            fitAll();
        }
    }

    public void showRoute(GeoEvent event) {
        layer.setRouteEvent(event);
    }

    /** Zooms so that all photos are visible, and keeps them so until the user moves the map. */
    public void fitAll() {
        autoFit = true;
        if (events.isEmpty()) {
            return;
        }
        double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;
        for (GeoEvent e : events) {
            minLat = Math.min(minLat, e.getMinLat());
            maxLat = Math.max(maxLat, e.getMaxLat());
            minLon = Math.min(minLon, e.getMinLon());
            maxLon = Math.max(maxLon, e.getMaxLon());
        }
        fit(minLat, maxLat, minLon, maxLon);
    }

    public void fitEvent(GeoEvent e) {
        autoFit = false;
        fit(e.getMinLat(), e.getMaxLat(), e.getMinLon(), e.getMaxLon());
    }

    private void fit(double minLat, double maxLat, double minLon, double maxLon) {
        if (mapView.getWidth() <= 0 || mapView.getHeight() <= 0) {
            // not laid out yet (tab not shown): once it has a size
            InvalidationListener[] once = new InvalidationListener[1];
            once[0] = o -> {
                if (mapView.getWidth() > 0 && mapView.getHeight() > 0) {
                    mapView.layoutBoundsProperty().removeListener(once[0]);
                    Platform.runLater(() -> fit(minLat, maxLat, minLon, maxLon));
                }
            };
            mapView.layoutBoundsProperty().addListener(once[0]);
            return;
        }
        int zoom = MapMath.fitZoom(minLat, maxLat, minLon, maxLon, mapView.getWidth(), mapView.getHeight(), 60);
        double[] center = MapMath.center(minLat, maxLat, minLon, maxLon);
        setView(mapView, zoom, center[0], center[1]);
        // the map places the center with the size it knows at that moment:
        // again after the next layout
        Platform.runLater(() -> recenter(mapView, center[0], center[1]));
    }

    static void setView(MapView mapView, double zoom, double lat, double lon) {
        setZoom(mapView, zoom);
        recenter(mapView, lat, lon);
    }

    /**
     * setZoom with the zoom last set by code does nothing (no property
     * change), even when the user has zoomed with the wheel since: nudge first.
     */
    static void setZoom(MapView mapView, double zoom) {
        mapView.setZoom(zoom + 0.5);
        mapView.setZoom(zoom);
    }

    /** setCenter with the current center does nothing (no property change): nudge first. */
    static void recenter(MapView mapView, double lat, double lon) {
        mapView.setCenter(lat + 1e-7, lon);
        mapView.setCenter(lat, lon);
    }
}
