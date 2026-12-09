package org.photoslide.map;

import com.jogamp.newt.NewtFactory;
import com.jogamp.newt.Screen;
import com.jogamp.newt.javafx.NewtCanvasJFX;
import com.jogamp.newt.opengl.GLWindow;
import com.jogamp.opengl.GLCapabilities;
import com.jogamp.opengl.GLProfile;
import gov.nasa.worldwind.BasicModel;
import gov.nasa.worldwind.Configuration;
import gov.nasa.worldwind.WorldWind;
import gov.nasa.worldwind.BasicFactory;
import gov.nasa.worldwind.avlist.AVKey;
import gov.nasa.worldwind.geom.Angle;
import gov.nasa.worldwind.geom.Position;
import gov.nasa.worldwind.geom.Vec4;
import gov.nasa.worldwind.globes.Earth;
import gov.nasa.worldwind.layers.CompassLayer;
import gov.nasa.worldwind.layers.Earth.BMNGOneImage;
import gov.nasa.worldwind.layers.Layer;
import gov.nasa.worldwind.layers.LayerList;
import gov.nasa.worldwind.layers.TiledImageLayer;
import gov.nasa.worldwind.layers.RenderableLayer;
import gov.nasa.worldwind.layers.ScalebarLayer;
import gov.nasa.worldwind.layers.SkyGradientLayer;
import gov.nasa.worldwind.layers.StarsLayer;
import gov.nasa.worldwind.render.BasicShapeAttributes;
import gov.nasa.worldwind.render.Material;
import gov.nasa.worldwind.render.Offset;
import gov.nasa.worldwind.render.Path;
import gov.nasa.worldwind.render.PointPlacemark;
import gov.nasa.worldwind.render.PointPlacemarkAttributes;
import gov.nasa.worldwind.view.orbit.OrbitView;
import java.awt.Color;
import java.awt.Point;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import org.w3c.dom.Element;
import org.w3c.dom.Document;
import javax.xml.xpath.XPath;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import gov.nasa.worldwind.util.WWXML;
import javafx.geometry.Point2D;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.photoslide.I18n;

/**
 * The 3D globe (WorldWind Reforged) in a NewtCanvasJFX: OpenStreetMap imagery,
 * a dot per photo, a flag per event. Created when the tab is shown first.
 */
public class Map3DPane extends StackPane {

    private static final Logger LOG = Logger.getLogger(Map3DPane.class.getName());
    /** Blue Marble of one month: the configuration of WorldWind with another layer of the server. */
    private static final String BLUE_MARBLE = "config/Earth/BMNGWMSLayer2.xml";
    /** Month shown before any photo has a time: the one of WorldWind's own configuration. */
    private static final int DEFAULT_MONTH = 5;
    /** Landsat and Bing (no seasons) hide above this eye altitude, so the month shows in the overview. */
    private static final double SEASONLESS_MAX_ALTITUDE = 150_000;
    /** Landsat and Bing aerial imagery (via NASA's WMS servers), above Blue Marble. */
    private static final List<String> IMAGERY = List.of(
            "config/Earth/LandsatI3WMSLayer2.xml",
            "config/Earth/BingImagery.xml");
    /** Degrees from looking straight down: the globe starts with a tilted view. */
    private static final double DEFAULT_PITCH = 55;
    /**
     * Heights times this: WorldWind does not shade the terrain, so from a few
     * hundred kilometres the mountains look flat at their true height.
     */
    private static final double VERTICAL_EXAGGERATION = 2.0;
    private static final String PHOTO_KEY = "org.photoslide.map.photo";
    private static final String EVENT_KEY = "org.photoslide.map.event";

    /** Called with the clicked event and the click position on the screen (JavaFX thread). */
    private final BiConsumer<GeoEvent, Point2D> onEventClicked;
    private final Label statusLabel = new Label();
    private final RenderableLayer photoLayer = new RenderableLayer();
    private final RenderableLayer eventLayer = new RenderableLayer();
    private final RenderableLayer routeLayer = new RenderableLayer();
    /** the lines through the photos of each event (not pickable, unlike the dots) */
    private final RenderableLayer trackLayer = new RenderableLayer();
    private BiConsumer<GeoPhoto, Point2D> onPhotoClicked;
    private NewtCanvasJFX canvas;
    private GLWindow glWindow;
    private NewtWorldWindow wwd;
    private boolean started;
    private boolean shown;
    private List<GeoEvent> events = List.of();
    private GeoEvent routeEvent;
    private GeoEvent pendingFly;
    /** Blue Marble layers by month (1-12), made when first shown. NEWT event thread. */
    private final Layer[] monthLayers = new Layer[13];
    private int monthLayerIndex = -1;
    private final ReadOnlyIntegerWrapper imageryMonth = new ReadOnlyIntegerWrapper(DEFAULT_MONTH);
    private Runnable onFlyStart;
    private AnimationTimer flight;
    private boolean pendingFitAll;
    /** Keep all events in view (on resizes, new data) until the user moves the globe. */
    private volatile boolean autoFit = true;

    public Map3DPane(BiConsumer<GeoEvent, Point2D> onEventClicked) {
        this.onEventClicked = onEventClicked;
        setMinSize(0, 0);
        statusLabel.setStyle("-fx-text-fill: #9f9f9f; -fx-font-size: 16px;");
        statusLabel.setWrapText(true);
        getChildren().add(statusLabel);
        photoLayer.setName("Photos");
        trackLayer.setName("Tracks");
        trackLayer.setPickEnabled(false);
        eventLayer.setName("Events");
        routeLayer.setName("Route");
        routeLayer.setPickEnabled(false);
    }

    /**
     * The tab is shown (true) or hidden. The GL window is a native child
     * window that would cover anything else, so it is only visible while the
     * tab is.
     */
    public void setShown(boolean shown) {
        this.shown = shown;
        if (shown && !started) {
            start();
        }
        if (glWindow != null) {
            wwd.runOnEDT(() -> {
                if (glWindow.isNativeValid()) {
                    glWindow.setVisible(shown);
                    if (shown) {
                        wwd.redraw();
                    }
                }
            });
        }
        if (canvas != null) {
            canvas.setVisible(shown);
        }
    }

    private void start() {
        started = true;
        statusLabel.setText(I18n.t("mapView.globeLoading"));
        // JOGL must not be initialized on the JavaFX thread: on macOS it waits
        // for the AWT event thread, which needs the main thread (deadlock)
        Thread.ofPlatform().daemon().name("globe-init").start(() -> {
            try {
                GLProfile.initSingleton();
                com.jogamp.newt.Display display = NewtFactory.createDisplay(null, false);
                Screen screen = NewtFactory.createScreen(display, 0);
                GLCapabilities caps = Configuration.getRequiredGLCapabilities();
                Platform.runLater(() -> build(screen, caps));
            } catch (Throwable t) {
                fail(t);
            }
        });
    }

    private void build(Screen screen, GLCapabilities caps) {
        try {
            glWindow = GLWindow.create(screen, caps);
            wwd = new NewtWorldWindow(glWindow);
            LayerList layers = new LayerList();
            layers.add(new StarsLayer());
            layers.add(new SkyGradientLayer());
            layers.add(new BMNGOneImage());
            // satellite and aerial imagery of WorldWind's own configuration,
            // coarse to fine; the terrain (elevations) comes with the Earth globe.
            // Blue Marble of the month the photos were taken in (seasons)
            monthLayerIndex = layers.size();
            layers.add(monthLayer(imageryMonth.get()));
            for (String config : IMAGERY) {
                Layer imagery = (Layer) BasicFactory.create(AVKey.LAYER_FACTORY, config);
                initImagery(imagery);
                imagery.setMaxActiveAltitude(SEASONLESS_MAX_ALTITUDE);
                layers.add(imagery);
            }
            layers.add(trackLayer);
            layers.add(routeLayer);
            layers.add(photoLayer);
            layers.add(eventLayer);
            layers.add(new ScalebarLayer());
            layers.add(new CompassLayer());
            wwd.setModel(new BasicModel(new Earth(), layers));
            wwd.getSceneController().setVerticalExaggeration(VERTICAL_EXAGGERATION);
            wwd.addRenderingExceptionListener(t -> LOG.log(Level.WARNING, "Globe rendering", t));
            glWindow.addMouseListener(new GlobeNavigator(wwd, this::picked));
            glWindow.addMouseListener(new com.jogamp.newt.event.MouseAdapter() {
                @Override
                public void mousePressed(com.jogamp.newt.event.MouseEvent e) {
                    // the user takes over: a running flight stops
                    Platform.runLater(Map3DPane.this::stopFlight);
                }

                @Override
                public void mouseDragged(com.jogamp.newt.event.MouseEvent e) {
                    autoFit = false;
                }

                @Override
                public void mouseWheelMoved(com.jogamp.newt.event.MouseEvent e) {
                    autoFit = false;
                }
            });

            canvas = new NewtCanvasJFX(glWindow);
            canvas.widthProperty().bind(widthProperty());
            canvas.heightProperty().bind(heightProperty());
            javafx.beans.InvalidationListener refit = o -> {
                if (autoFit) {
                    fitAll();
                }
            };
            widthProperty().addListener(refit);
            heightProperty().addListener(refit);
            canvas.setVisible(shown);
            getChildren().add(canvas);
            statusLabel.setText("");
            updateRenderables();
            wwd.runOnEDT(() -> glWindow.setVisible(shown));
            if (pendingFly != null) {
                flyTo(pendingFly);
            } else if (pendingFitAll) {
                fitAll();
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    private void fail(Throwable t) {
        LOG.log(Level.SEVERE, "The 3D globe cannot be shown", t);
        Platform.runLater(() -> {
            if (canvas != null) {
                getChildren().remove(canvas);
            }
            statusLabel.setText(I18n.t("mapView.globeError", String.valueOf(t.getMessage())));
        });
    }

    /** On a HiDPI screen the globe has more pixels: finer tiles. */
    private void initImagery(Layer imagery) {
        if (imagery instanceof TiledImageLayer tiled) {
            tiled.setDetailHint(Math.log10(Math.max(1, outputScale())));
        }
        imagery.setEnabled(true);
    }

    /** The Blue Marble layer of a month (1-12): WorldWind's configuration with that month's layer of the server. */
    private Layer monthLayer(int month) {
        if (monthLayers[month] == null) {
            Document doc = WWXML.openDocument(BLUE_MARBLE);
            Element root = doc.getDocumentElement();
            XPath xpath = WWXML.makeXPath();
            String suffix = String.format("2004%02d", month);
            WWXML.getElement(root, "Service/LayerNames", xpath).setTextContent("BlueMarble-" + suffix);
            WWXML.getElement(root, "DataCacheName", xpath).setTextContent("Earth/BMNGWMS2/BlueMarble-" + suffix);
            WWXML.getElement(root, "DisplayName", xpath).setTextContent("Blue Marble " + suffix);
            Layer layer = (Layer) BasicFactory.create(AVKey.LAYER_FACTORY, root);
            initImagery(layer);
            monthLayers[month] = layer;
        }
        return monthLayers[month];
    }

    /** The month (1-12) of the Blue Marble imagery shown. */
    public ReadOnlyIntegerProperty imageryMonthProperty() {
        return imageryMonth.getReadOnlyProperty();
    }

    /** Shows the Blue Marble imagery of this month (1-12; 0 = keep the current one). FX thread. */
    private void showMonth(int month) {
        if (month < 1 || month > 12 || month == imageryMonth.get()) {
            return;
        }
        imageryMonth.set(month);
        if (wwd == null || monthLayerIndex < 0) {
            return;     // the globe starts with this month
        }
        wwd.runOnEDT(() -> {
            LayerList layers = wwd.getModel().getLayers();
            layers.set(monthLayerIndex, monthLayer(month));
            wwd.redraw();
        });
    }

    /** Gets the photo of a clicked dot and the screen position of the click. */
    public void setOnPhotoClicked(BiConsumer<GeoPhoto, Point2D> onPhotoClicked) {
        this.onPhotoClicked = onPhotoClicked;
    }

    /**
     * A click on a flag flies to its event, then opens its photos at the
     * flag; a click on a dot shows its photo.
     */
    private void picked(Object object, Point windowPoint) {
        if (object instanceof PointPlacemark placemark && placemark.getValue(PHOTO_KEY) instanceof GeoPhoto photo) {
            Platform.runLater(() -> {
                if (onPhotoClicked != null) {
                    onPhotoClicked.accept(photo, canvas.localToScreen(windowPoint.x, windowPoint.y));
                }
            });
            return;
        }
        if (object instanceof PointPlacemark placemark && placemark.getValue(EVENT_KEY) instanceof GeoEvent event) {
            Platform.runLater(() -> {
                if (onFlyStart != null) {
                    onFlyStart.run();
                }
                autoFit = false;
                showMonth(event.getMainMonth());
                lookAt(event.getMinLat(), event.getMaxLat(), event.getMinLon(), event.getMaxLon(), true,
                        () -> onEventClicked.accept(event, flagOnScreen(event)));
            });
        }
    }

    /** Called when a flight to an event starts (the photos of the last one are hidden then). */
    public void setOnFlyStart(Runnable onFlyStart) {
        this.onFlyStart = onFlyStart;
    }

    /** Screen position of the foot of the event's flag (JavaFX units), its center if not visible. */
    private Point2D flagOnScreen(GeoEvent event) {
        if (wwd.getView() instanceof OrbitView view) {
            wwd.redrawNow(); // the view matrices of the final position
            double elevation = wwd.getModel().getGlobe().getElevation(
                    Angle.fromDegrees(event.getFlagLat()), Angle.fromDegrees(event.getFlagLon())) * VERTICAL_EXAGGERATION;
            Vec4 point = wwd.getModel().getGlobe().computePointFromPosition(
                    Position.fromDegrees(event.getFlagLat(), event.getFlagLon(), elevation));
            Vec4 screen = view.project(point);
            double scale = outputScale();
            if (screen != null) {
                double x = screen.x / scale;
                double y = (view.getViewport().height - screen.y) / scale; // GL counts from the bottom
                if (x >= 0 && y >= 0 && x <= canvas.getWidth() && y <= canvas.getHeight()) {
                    return canvas.localToScreen(x, y);
                }
            }
        }
        return canvas.localToScreen(canvas.getWidth() / 2, canvas.getHeight() / 2);
    }

    public void setEvents(List<GeoEvent> events) {
        this.events = List.copyOf(events);
        if (routeEvent != null && !this.events.contains(routeEvent)) {
            routeEvent = null;
        }
        updateRenderables();
        if (autoFit) {
            fitAll();
        }
    }

    public void showRoute(GeoEvent event) {
        routeEvent = event;
        updateRenderables();
    }

    /** A line on the terrain through the photos of the event, in time order. */
    private static Path groundPath(GeoEvent event) {
        List<Position> positions = new ArrayList<>();
        for (GeoPhoto p : event.getPhotos()) {
            positions.add(Position.fromDegrees(p.lat(), p.lon(), 0));
        }
        Path path = new Path(positions);
        path.setAltitudeMode(WorldWind.CLAMP_TO_GROUND);
        path.setFollowTerrain(true);
        path.setSurfacePath(true);
        path.setPathType(AVKey.GREAT_CIRCLE);
        return path;
    }

    private void updateRenderables() {
        if (wwd == null) {
            return;
        }
        List<GeoEvent> evts = events;
        GeoEvent route = routeEvent;
        double scale = outputScale();
        java.awt.image.BufferedImage flagImage = FlagShape.image(scale);
        wwd.runOnEDT(() -> {
            photoLayer.removeAllRenderables();
            trackLayer.removeAllRenderables();
            eventLayer.removeAllRenderables();
            routeLayer.removeAllRenderables();
            PointPlacemarkAttributes dot = new PointPlacemarkAttributes();
            dot.setUsePointAsDefaultImage(true);
            dot.setScale(7d * scale);
            dot.setLineMaterial(new Material(new Color(47, 125, 225)));
            PointPlacemarkAttributes flag = new PointPlacemarkAttributes();
            flag.setImage(flagImage);
            flag.setImageOffset(new Offset(FlagShape.FOOT_X * scale, 0.0, AVKey.PIXELS, AVKey.PIXELS));
            flag.setScale(1d);
            flag.setLabelScale(0.9 * scale);
            flag.setLabelMaterial(Material.WHITE);
            PointPlacemarkAttributes flagHighlight = new PointPlacemarkAttributes(flag);
            flagHighlight.setScale(1.25);
            flagHighlight.setLabelScale(0.9 * scale);
            List<PointPlacemark> dots = new ArrayList<>();
            Set<Long> seen = new HashSet<>();
            BasicShapeAttributes trackAttrs = new BasicShapeAttributes();
            trackAttrs.setOutlineMaterial(new Material(new Color(47, 125, 225)));
            trackAttrs.setOutlineOpacity(0.8);
            trackAttrs.setOutlineWidth(2 * scale);
            for (GeoEvent e : evts) {
                // the photos joined in the order they were taken: an open
                // line from the first to the last, no loop back
                if (e != route && e.getPhotos().size() > 1) {
                    Path track = groundPath(e);
                    track.setAttributes(trackAttrs);
                    trackLayer.addRenderable(track);
                }
                for (GeoPhoto p : e.getPhotos()) {
                    // one dot per ~10 m is enough
                    long key = Math.round(p.lat() * 1e4) * 4_000_000L + Math.round(p.lon() * 1e4);
                    if (seen.add(key)) {
                        PointPlacemark pm = new PointPlacemark(Position.fromDegrees(p.lat(), p.lon(), 0));
                        pm.setAltitudeMode(WorldWind.CLAMP_TO_GROUND);
                        pm.setAttributes(dot);
                        pm.setEnableBatchPicking(false);
                        pm.setValue(PHOTO_KEY, p);
                        dots.add(pm);
                    }
                }
                PointPlacemark pm = new PointPlacemark(Position.fromDegrees(e.getFlagLat(), e.getFlagLon(), 0));
                pm.setAltitudeMode(WorldWind.CLAMP_TO_GROUND);
                pm.setAttributes(flag);
                pm.setHighlightAttributes(flagHighlight);
                pm.setLabelText(e.getName());
                pm.setValue(AVKey.DISPLAY_NAME, I18n.t("mapView.flagTooltip", e.getName(), e.getPhotos().size()));
                pm.setValue(EVENT_KEY, e);
                eventLayer.addRenderable(pm);
            }
            photoLayer.addRenderables(dots);
            if (route != null && route.getPhotos().size() > 1) {
                Path path = groundPath(route);
                BasicShapeAttributes attrs = new BasicShapeAttributes();
                attrs.setOutlineMaterial(new Material(new Color(225, 8, 15)));
                attrs.setOutlineWidth(3 * scale);
                path.setAttributes(attrs);
                routeLayer.addRenderable(path);
            }
            wwd.redraw();
        });
    }

    /** Pixels per JavaFX unit (2 on a Retina screen): the globe draws in pixels. */
    private double outputScale() {
        if (getScene() != null && getScene().getWindow() != null) {
            return Math.max(1, getScene().getWindow().getOutputScaleX());
        }
        return 1;
    }

    /** Looks at all photos (tilted view), and keeps them in view until the user moves the globe. */
    public void fitAll() {
        fitAll(false);
    }

    /** @param animate fly there (the user asked), else jump */
    public void fitAll(boolean animate) {
        autoFit = true;
        if (wwd == null) {
            pendingFitAll = true;
            return;
        }
        pendingFitAll = false;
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
        // the season most of the photos were taken in
        showMonth(GeoEvent.mainMonth(events.stream().flatMap(e -> e.getPhotos().stream()).toList()));
        lookAt(minLat, maxLat, minLon, maxLon, animate, null);
    }

    public void flyTo(GeoEvent e) {
        autoFit = false;
        if (wwd == null) {
            pendingFly = e;
            return;
        }
        pendingFly = null;
        showMonth(e.getMainMonth());
        lookAt(e.getMinLat(), e.getMaxLat(), e.getMinLon(), e.getMaxLon(), false, null);
    }

    /**
     * Looks at the box from a tilted view, at once or in a flight (on the FX
     * thread, which is the NEWT event thread of the globe).
     *
     * @param then run after the view has arrived, may be null
     */
    private void lookAt(double minLat, double maxLat, double minLon, double maxLon, boolean animate, Runnable then) {
        if (!(wwd.getView() instanceof OrbitView view)) {
            return;
        }
        stopFlight();
        double lat = (minLat + maxLat) / 2;
        double lon = (minLon + maxLon) / 2;
        // extent of the box on the ground, with room for the flags and their labels
        double widthM = Math.max(MapMath.distanceKm(lat, minLon, lat, maxLon), 1) * 1000 * 1.4;
        double heightM = Math.max(MapMath.distanceKm(minLat, lon, maxLat, lon), 1) * 1000 * 1.4;
        double aspect = getWidth() > 0 && getHeight() > 0 ? getWidth() / getHeight() : 1.5;
        // looking straight down, the horizontal field of view covers
        // 2 * zoom * tan(fov / 2) on the ground, the vertical one that / aspect
        double tan = Math.tan(view.getFieldOfView().radians / 2);
        double zoom = Math.max(widthM, heightM * aspect) / (2 * tan);
        zoom = Math.max(5000, Math.min(2.0e7, zoom));
        // orbit around the ground, not around sea level: else the
        // tilted camera ends up inside the mountains
        double ground = wwd.getModel().getGlobe().getElevation(
                Angle.fromDegrees(lat), Angle.fromDegrees(lon)) * VERTICAL_EXAGGERATION;
        Position center = Position.fromDegrees(lat, lon, Math.max(0, ground));
        view.stopAnimations();
        if (!animate) {
            setView(view, center, 0, DEFAULT_PITCH, zoom);
            if (then != null) {
                then.run();
            }
            return;
        }
        flight = new Flight(view, center, zoom, then);
        flight.start();
    }

    private void setView(OrbitView view, Position center, double heading, double pitch, double zoom) {
        view.setHeading(Angle.fromDegrees(heading));
        // tilted towards the horizon, so the mountains show at once
        view.setPitch(Angle.fromDegrees(pitch));
        view.setCenterPosition(center);
        view.setZoom(zoom);
        wwd.redraw();
    }

    private void stopFlight() {
        if (flight != null) {
            flight.stop();
            flight = null;
        }
    }

    /** Flies the camera to a new center and zoom: up and over for far targets, eased. */
    private class Flight extends AnimationTimer {

        private final OrbitView view;
        private final Position from;
        private final Position to;
        private final double fromZoom, toZoom, peakZoom;
        private final double fromHeading, fromPitch;
        private final double durationNs;
        private final Runnable then;
        private long startNs = -1;

        Flight(OrbitView view, Position to, double toZoom, Runnable then) {
            this.view = view;
            this.from = view.getCenterPosition();
            this.to = to;
            this.fromZoom = view.getZoom();
            this.toZoom = toZoom;
            double distanceM = MapMath.distanceKm(from.getLatitude().degrees, from.getLongitude().degrees,
                    to.getLatitude().degrees, to.getLongitude().degrees) * 1000;
            // far apart: climb so that both ends are in view on the way
            this.peakZoom = Math.max(Math.max(fromZoom, toZoom), Math.min(2.0e7, distanceM * 1.2));
            double heading = view.getHeading().degrees;
            this.fromHeading = heading > 180 ? heading - 360 : heading; // shortest turn to north
            this.fromPitch = view.getPitch().degrees;
            // short flights get time too, to follow where the camera goes
            double seconds = Math.max(2.2, Math.min(3.5, 1.8 + Math.log10(1 + distanceM / 1000) * 0.6));
            this.durationNs = seconds * 1e9;
            this.then = then;
        }

        @Override
        public void handle(long now) {
            if (startNs < 0) {
                startNs = now;
            }
            double t = Math.min(1, (now - startNs) / durationNs);
            double e = t * t * (3 - 2 * t); // smoothstep
            double lat = lerp(from.getLatitude().degrees, to.getLatitude().degrees, e);
            double lon = lerp(from.getLongitude().degrees, to.getLongitude().degrees, e);
            double elevation = lerp(from.getElevation(), to.getElevation(), e);
            // zoom on a log scale, with an arc up to the peak in between
            double zoom = Math.exp(lerp(Math.log(fromZoom), Math.log(toZoom), e));
            zoom += Math.max(0, peakZoom - Math.max(fromZoom, toZoom)) * Math.sin(Math.PI * e);
            setView(view, Position.fromDegrees(lat, lon, elevation), lerp(fromHeading, 0, e),
                    lerp(fromPitch, DEFAULT_PITCH, e), zoom);
            if (t >= 1) {
                stop();
                if (flight == this) {
                    flight = null;
                }
                if (then != null) {
                    then.run();
                }
            }
        }

        private static double lerp(double a, double b, double t) {
            return a + (b - a) * t;
        }
    }

    public void shutdown() {
        stopFlight();
        if (wwd != null) {
            try {
                wwd.shutdown();
                NewtCanvasJFX c = canvas;
                GLWindow w = glWindow;
                if (c != null) {
                    c.destroy();
                }
                if (w != null) {
                    w.destroy();
                }
            } catch (Throwable t) {
                LOG.log(Level.FINE, "Globe shutdown", t);
            }
        }
    }
}
