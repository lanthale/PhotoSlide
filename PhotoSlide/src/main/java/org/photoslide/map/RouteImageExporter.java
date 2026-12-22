package org.photoslide.map;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.VPos;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Transform;
import javafx.stage.Screen;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.photoslide.I18n;

/**
 * Renders the route of an event (its photos in the order they were taken) on
 * OpenStreetMap tiles into a PNG in the event folder: the tiles are loaded in
 * the background, drawn on a JavaFX canvas and saved from its snapshot,
 * independent of the map on the screen.
 */
final class RouteImageExporter {

    private static final Logger LOG = Logger.getLogger(RouteImageExporter.class.getName());
    private static final int WIDTH = 1600;
    private static final int HEIGHT = 1100;
    private static final int BANNER = 96;
    private static final int TILE = MapMath.TILE_SIZE;
    private static final String TILE_URL = "https://tile.openstreetmap.org/%d/%d/%d.png";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private record PlacedTile(double x, double y, Image image) {
    }

    private RouteImageExporter() {
    }

    static Path targetFile(GeoEvent event) {
        String safe = event.getName().replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return event.getFolder().resolve((safe.isEmpty() ? "route" : safe) + "_route.png");
    }

    /**
     * Call on the JavaFX thread (asks before replacing a file). Completes with
     * the written file, or null when the user did not want to replace it.
     */
    static CompletableFuture<Path> export(GeoEvent event, Window owner) {
        Path target = targetFile(event);
        if (Files.exists(target) && !confirmOverwrite(target, owner)) {
            return CompletableFuture.completedFuture(null);
        }
        List<GeoPhoto> photos = event.getPhotos();
        int zoom = photos.size() == 1 ? 15
                : MapMath.fitZoom(event.getMinLat(), event.getMaxLat(), event.getMinLon(), event.getMaxLon(),
                        WIDTH, HEIGHT, 100);
        double worldSize = TILE * Math.pow(2, zoom);
        double[] center = MapMath.center(event.getMinLat(), event.getMaxLat(), event.getMinLon(), event.getMaxLon());
        // world pixel of the top left corner of the image
        double left = MapMath.mercatorX(center[1]) * worldSize - WIDTH / 2.0;
        double top = MapMath.mercatorY(center[0]) * worldSize - HEIGHT / 2.0;

        CompletableFuture<Path> result = new CompletableFuture<>();
        Thread.ofVirtual().name("route-image").start(() -> {
            try {
                List<PlacedTile> tiles = loadTiles(zoom, left, top, WIDTH, HEIGHT, false);
                // drawing and snapshot on the JavaFX thread
                CompletableFuture<WritableImage> drawn = new CompletableFuture<>();
                Platform.runLater(() -> {
                    try {
                        drawn.complete(draw(event, tiles, worldSize, left, top));
                    } catch (RuntimeException ex) {
                        drawn.completeExceptionally(ex);
                    }
                });
                WritableImage image = drawn.get();
                // JavaFX has no PNG encoder: ImageIO writes it
                ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", target.toFile());
                result.complete(target);
            } catch (ExecutionException ex) {
                result.completeExceptionally(ex.getCause());
            } catch (Exception ex) {
                result.completeExceptionally(ex);
            }
        });
        return result;
    }

    private static WritableImage draw(GeoEvent event, List<PlacedTile> tiles, double worldSize, double left, double top) {
        Canvas canvas = new Canvas(WIDTH, HEIGHT + BANNER);
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setFill(Color.rgb(0xdd, 0xdd, 0xdd));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        drawMap(g, event, tiles, worldSize, left, top);
        drawBanner(g, event);
        return canvas.snapshot(new SnapshotParameters(), null);
    }

    /** The tiles with the route, the photos and the flag. */
    private static void drawMap(GraphicsContext g, GeoEvent event, List<PlacedTile> tiles, double worldSize, double left, double top) {
        for (PlacedTile t : tiles) {
            g.drawImage(t.image(), t.x(), t.y());
        }

        List<GeoPhoto> photos = event.getPhotos();
        int n = photos.size();
        double[] xs = new double[n];
        double[] ys = new double[n];
        for (int i = 0; i < n; i++) {
            xs[i] = MapMath.mercatorX(photos.get(i).lon()) * worldSize - left;
            ys[i] = MapMath.mercatorY(photos.get(i).lat()) * worldSize - top;
        }
        if (n > 1) {
            g.setLineCap(StrokeLineCap.ROUND);
            g.setLineJoin(StrokeLineJoin.ROUND);
            g.setStroke(Color.rgb(255, 255, 255, 0.67));
            g.setLineWidth(7);
            g.strokePolyline(xs, ys, n);
            g.setStroke(Color.rgb(225, 8, 15));
            g.setLineWidth(4);
            g.strokePolyline(xs, ys, n);
        }
        for (int i = 0; i < n; i++) {
            dot(g, xs[i], ys[i], 4.5, Color.rgb(47, 125, 225));
        }
        dot(g, xs[n - 1], ys[n - 1], 8, Color.rgb(198, 40, 40));
        dot(g, xs[0], ys[0], 8, Color.rgb(46, 158, 62));
        FlagShape.drawAtFoot(g, xs[0], ys[0], 1.4);
    }

    /**
     * The map as a slide: like the route image, but in the format of the
     * slideshow and with the text on the map. Not on the JavaFX thread. Fails
     * if a part of the map cannot be loaded.
     */
    static WritableImage slide(GeoEvent event, String title, int width, int height)
            throws IOException, InterruptedException, ExecutionException {
        // not closer than a village, also if all photos were taken at one place
        int zoom = Math.min(16, MapMath.fitZoom(event.getMinLat(), event.getMaxLat(), event.getMinLon(), event.getMaxLon(),
                width, height, 140));
        double worldSize = TILE * Math.pow(2, zoom);
        double[] center = MapMath.center(event.getMinLat(), event.getMaxLat(), event.getMinLon(), event.getMaxLon());
        // whole pixels: no seams between the tiles
        double left = Math.round(MapMath.mercatorX(center[1]) * worldSize - width / 2.0);
        double top = Math.round(MapMath.mercatorY(center[0]) * worldSize - height / 2.0);
        List<PlacedTile> tiles = loadTiles(zoom, left, top, width, height, true);
        CompletableFuture<WritableImage> drawn = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                // JavaFX keeps a canvas in the resolution of the sharpest screen:
                // smaller by that, or it gets too big for the graphics card
                double screen = Screen.getScreens().stream()
                        .mapToDouble(s -> Math.max(s.getOutputScaleX(), s.getOutputScaleY())).max().orElse(1);
                double scale = SLIDE_SCALE / screen;
                Canvas canvas = new Canvas(width * scale, height * scale);
                GraphicsContext g = canvas.getGraphicsContext2D();
                g.scale(scale, scale);
                g.setFill(Color.rgb(0xdd, 0xdd, 0xdd));
                g.fillRect(0, 0, width, height);
                drawMap(g, event, tiles, worldSize, left, top);
                drawPlate(g, event, title, width, height);
                SnapshotParameters p = new SnapshotParameters();
                p.setTransform(Transform.scale(screen, screen));
                p.setViewport(new Rectangle2D(0, 0, width * SLIDE_SCALE, height * SLIDE_SCALE));
                drawn.complete(canvas.snapshot(p, null));
            } catch (RuntimeException ex) {
                drawn.completeExceptionally(ex);
            }
        });
        return drawn.get();
    }

    private static final int SLIDE_SCALE = 2;

    /** Title and info of the event at the lower left, the source of the map at the lower right. */
    private static void drawPlate(GraphicsContext g, GeoEvent event, String title, int width, int height) {
        Text name = new Text(title);
        double size = 40;
        name.setFont(Font.font(null, FontWeight.BOLD, size));
        double max = width - 120;
        if (name.getLayoutBounds().getWidth() > max) {
            size = size * max / name.getLayoutBounds().getWidth();
            name.setFont(Font.font(null, FontWeight.BOLD, size));
        }
        Text info = new Text(EventPhotosPopup.infoText(event));
        info.setFont(Font.font(22));
        double w = Math.max(name.getLayoutBounds().getWidth(), info.getLayoutBounds().getWidth()) + 48;
        double y = height - 40 - 108;
        g.setFill(Color.rgb(0x1e, 0x1e, 0x1e, 0.82));
        g.fillRoundRect(36, y, w, 108, 16, 16);
        g.setTextBaseline(VPos.BASELINE);
        g.setTextAlign(TextAlignment.LEFT);
        g.setFill(Color.WHITE);
        g.setFont(name.getFont());
        g.fillText(title, 60, y + 52);
        g.setFill(Color.rgb(0xdd, 0xdd, 0xdd));
        g.setFont(info.getFont());
        g.fillText(info.getText(), 60, y + 86);

        Text source = new Text(I18n.t("mapView.osmAttribution"));
        source.setFont(Font.font(14));
        double sw = source.getLayoutBounds().getWidth() + 16;
        g.setFill(Color.rgb(255, 255, 255, 0.8));
        g.fillRect(width - sw, height - 24, sw, 24);
        g.setFill(Color.rgb(0x33, 0x33, 0x33));
        g.setFont(source.getFont());
        g.fillText(source.getText(), width - sw + 8, height - 7);
    }

    private static void dot(GraphicsContext g, double x, double y, double r, Color fill) {
        g.setFill(fill);
        g.fillOval(x - r, y - r, 2 * r, 2 * r);
        g.setStroke(Color.WHITE);
        g.setLineWidth(2);
        g.strokeOval(x - r, y - r, 2 * r, 2 * r);
    }

    /**
     * The OpenStreetMap tiles of the image area; at most two downloads at once (tile usage policy).
     *
     * @param all fail if one is missing (after a second try), else it is left out
     */
    private static List<PlacedTile> loadTiles(int zoom, double left, double top, int width, int height, boolean all)
            throws InterruptedException, ExecutionException {
        int count = 1 << zoom;
        int tx0 = (int) Math.floor(left / TILE);
        int tx1 = (int) Math.floor((left + width - 1) / TILE);
        int ty0 = Math.max(0, (int) Math.floor(top / TILE));
        int ty1 = Math.min(count - 1, (int) Math.floor((top + height - 1) / TILE));
        record Job(int tx, int ty, Future<Image> tile) {
        }
        List<Job> jobs = new ArrayList<>();
        List<PlacedTile> tiles = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(2, Thread.ofVirtual().factory())) {
            for (int ty = ty0; ty <= ty1; ty++) {
                for (int tx = tx0; tx <= tx1; tx++) {
                    int x = Math.floorMod(tx, count);
                    int y = ty;
                    jobs.add(new Job(tx, ty, pool.submit(() -> {
                        try {
                            return loadTile(zoom, x, y);
                        } catch (IOException ex) {
                            if (!all || ex instanceof java.net.ConnectException) {
                                throw ex;
                            }
                            return loadTile(zoom, x, y);
                        }
                    })));
                }
            }
            for (Job job : jobs) {
                try {
                    tiles.add(new PlacedTile(Math.round(job.tx() * (double) TILE - left),
                            Math.round(job.ty() * (double) TILE - top), job.tile().get()));
                } catch (ExecutionException ex) {
                    if (all) {
                        pool.shutdownNow();
                        throw ex;
                    }
                    LOG.log(Level.FINE, "Map tile not loaded", ex.getCause());
                } catch (InterruptedException ex) {
                    pool.shutdownNow();
                    throw ex;
                }
            }
        }
        return tiles;
    }

    private static Image loadTile(int zoom, int x, int y) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(String.format(TILE_URL, zoom, x, y)))
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", "PhotoSlide (route image of a photo event)")
                .GET().build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode() + " for tile " + zoom + "/" + x + "/" + y);
        }
        Image image = new Image(new ByteArrayInputStream(response.body()));
        if (image.isError()) {
            throw new IOException("Tile " + zoom + "/" + x + "/" + y + " cannot be read", image.getException());
        }
        return image;
    }

    private static void drawBanner(GraphicsContext g, GeoEvent event) {
        g.setFill(Color.rgb(0x2b, 0x2b, 0x2b));
        g.fillRect(0, HEIGHT, WIDTH, BANNER);
        g.setTextBaseline(VPos.BASELINE);
        g.setTextAlign(TextAlignment.LEFT);
        g.setFill(Color.WHITE);
        g.setFont(Font.font(null, FontWeight.BOLD, 30));
        g.fillText(event.getName(), 24, HEIGHT + 42);
        g.setFill(Color.rgb(0xdd, 0xdd, 0xdd));
        g.setFont(Font.font(17));
        g.fillText(EventPhotosPopup.infoText(event), 24, HEIGHT + 74);
        g.setFill(Color.rgb(0xaa, 0xaa, 0xaa));
        g.setFont(Font.font(13));
        g.setTextAlign(TextAlignment.RIGHT);
        g.fillText(I18n.t("mapView.osmAttribution"), WIDTH - 24, HEIGHT + 56);
        g.fillText("PhotoSlide", WIDTH - 24, HEIGHT + 74);
    }

    private static boolean confirmOverwrite(Path target, Window owner) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, I18n.t("mapView.overwriteRouteImage", target.getFileName()),
                ButtonType.NO, ButtonType.YES);
        alert.setHeaderText(I18n.t("mapView.saveRouteImage"));
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.getDialogPane().getStylesheets().add(
                RouteImageExporter.class.getResource("/org/photoslide/css/Dialogs.css").toExternalForm());
        Optional<ButtonType> answer = alert.showAndWait();
        return answer.isPresent() && answer.get() == ButtonType.YES;
    }
}
