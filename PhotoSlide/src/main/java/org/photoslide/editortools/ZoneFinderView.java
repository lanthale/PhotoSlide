package org.photoslide.editortools;

import org.photoslide.I18n;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.photoslide.datamodel.Display16;
import org.photoslide.datamodel.Image16;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.RenderContext;
import org.photoslide.datamodel.WorkingSpace;
import org.photoslide.editpipeline.EditPipeline;
import org.photoslide.editpipeline.ImagePreview16;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.Geometry;
import org.photoslide.imageops.ImageFilter;
import org.photoslide.imageops.lz.ZonesFilter;

/**
 * LightZone's Zone Finder: the edited photo reduced to the 16 zones of the
 * zone mapper, as flat areas of the zone's grey. The zone under the mouse
 * (in the zone mapper or on the photo) is shown in yellow.
 * <p>
 * When a zone mapper is selected, the photo is shown as it leaves that
 * tool, otherwise with all tools. LightZone segments with the native EDISON
 * mean shift; here an edge preserving smoothing of the zone values followed
 * by a majority filter gives the same flat areas in pure Java.
 */
public final class ZoneFinderView {

    /** Long side of the image the zones are computed from (LightZone: 512). */
    private static final int SIZE = 360;
    private static final int ZONES = ZonesFilter.ZONES;
    /** Grey (ARGB) of every zone, the same lightness scale as the zone mapper. */
    private static final int[] GREY = new int[ZONES];
    private static final int YELLOW = 0xFFFFFF00;
    /** encoded sRGB 16 bit -> linear */
    private static final float[] DECODE = new float[65536];

    static {
        for (int i = 0; i < ZONES; i++) {
            int g = (int) Math.round(Display16.srgbEncode(ZonesFilter.zoneX(i)) * 255);
            GREY[i] = 0xFF000000 | (g << 16) | (g << 8) | g;
        }
        for (int i = 0; i < 65536; i++) {
            DECODE[i] = (float) Display16.srgbDecode(i / 65535.0);
        }
    }

    private final StackPane pane = new StackPane();
    private final ImageView view = new ImageView();
    private final Label hint = new Label();
    private final ExecutorService executor;
    private final AtomicBoolean queued = new AtomicBoolean();
    private final AtomicReference<Sample> pendingSample = new AtomicReference<>();
    private ImagePreview16 preview;
    private MediaFile file;
    private AbstractImageFilter tool;
    private boolean shown;
    /** Render thread only: scaled source and the source it belongs to. */
    private Image16 small;
    private Image16 smallOf;
    /** JavaFX thread: zone (0..15) of every pixel of the shown image. */
    private byte[] zones;
    private int zonesW;
    private int zonesH;
    private int focus = -1;
    /** Position of the tools that are shown (all tools = MAX_VALUE). */
    private int position = Integer.MAX_VALUE;

    private record Job(Image16 source, List<ImageFilter> filters, Geometry geometry) {
    }

    private record Sample(List<ImageFilter> filters, Image16 source, int position, int x, int y) {
    }

    public ZoneFinderView(ExecutorService executor) {
        this.executor = executor;
        view.setPreserveRatio(true);
        view.fitWidthProperty().bind(pane.widthProperty());
        view.fitHeightProperty().bind(pane.heightProperty());
        hint.setWrapText(true);
        hint.setTextFill(Color.web("#bfbfbf"));
        hint.setStyle("-fx-background-color: rgba(0,0,0,0.55); -fx-padding: 2 4 2 4; -fx-font-size: 9pt;");
        StackPane.setAlignment(hint, Pos.BOTTOM_LEFT);
        pane.setMinSize(0, 0);
        pane.getChildren().addAll(view, hint);
    }

    public StackPane node() {
        return pane;
    }

    public void setPreview(ImagePreview16 preview) {
        this.preview = preview;
    }

    /** JavaFX thread. */
    public void setFile(MediaFile f) {
        file = f;
        tool = null;
        zones = null;
        focus = -1;
        view.setImage(null);
        update();
    }

    /** The selected tool (null = none); a zone mapper limits the shown tools. JavaFX thread. */
    public void setTool(AbstractImageFilter t) {
        tool = t;
        update();
    }

    /** Only computed while the tab is visible. JavaFX thread. */
    public void setShown(boolean shown) {
        this.shown = shown;
        if (!shown) {
            focus = -1;
        }
        update();
    }

    public boolean isShown() {
        return shown;
    }

    /** Computes the zones again (after the edits or the tool changed). JavaFX thread. */
    public void update() {
        if (!shown || file == null || preview == null || preview.getSource() == null) {
            return;
        }
        if (tool != null && !file.getFilterList().contains(tool)) {
            tool = null;                    // removed, or replaced by a step of the history
        }
        AbstractImageFilter zoneTool = tool instanceof ZonesFilter ? tool : null;
        position = zoneTool == null ? Integer.MAX_VALUE : zoneTool.getPosition() + 1;
        List<ImageFilter> filters = new ArrayList<>();
        for (ImageFilter f : file.getFilterListWithoutImageData()) {
            if (f.getPosition() < position) {
                filters.add(f);
            }
        }
        hint.setText(zoneTool == null ? I18n.t("zoneFinder.hintEdited")
                : I18n.t("zoneFinder.hintTool", zoneTool.displayName()));
        Job job = new Job(preview.getSource(), filters, file.getGeometry());
        if (queued.compareAndSet(false, true)) {
            executor.submit(() -> {
                queued.set(false);
                render(job);
            });
        }
    }

    /**
     * Shows the zone (0..15) in yellow, -1 = none. JavaFX thread.
     */
    public void setFocusedZone(int zone) {
        zone = zone < 0 ? -1 : Math.min(ZONES - 1, zone);
        if (zone != focus) {
            focus = zone;
            paint();
        }
    }

    /**
     * The mouse is over the pixel of the original (null = outside the photo):
     * its zone, as the shown tools leave it, is shown in yellow. JavaFX thread.
     */
    public void sample(Image16 source, double x, double y) {
        if (!shown || file == null) {
            return;
        }
        if (source == null) {
            setFocusedZone(-1);
            return;
        }
        int px = (int) Math.max(0, Math.min(source.width() - 1, x));
        int py = (int) Math.max(0, Math.min(source.height() - 1, y));
        Sample s = new Sample(file.getFilterListWithoutImageData(), source, position, px, py);
        if (pendingSample.getAndSet(s) == null) {
            executor.submit(() -> {
                Sample job = pendingSample.getAndSet(null);
                if (job == null) {
                    return;
                }
                double[] lin = EditPipeline.sampleBelow(job.filters(), job.source(), job.position(), job.x(), job.y());
                double lum = Math.max(0, WorkingSpace.luminance(lin[0], lin[1], lin[2]));
                int z = (int) Math.round(ZonesFilter.zoneOf(Math.min(1, lum)) * (ZONES - 1));
                Platform.runLater(() -> setFocusedZone(z));
            });
        }
    }

    /** Render thread. */
    private void render(Job job) {
        Image16 src = job.source();
        if (smallOf != src) {
            double s = Math.min(1.0, (double) SIZE / Math.max(src.width(), src.height()));
            small = src.scaledTo(Math.max(1, (int) Math.round(src.width() * s)),
                    Math.max(1, (int) Math.round(src.height() * s)));
            smallOf = src;
        }
        RenderContext ctx = new RenderContext((double) small.width() / src.width());
        Image16 edited = EditPipeline.chain(job.filters(), ctx).render(small);
        Image16 img = EditPipeline.chain(List.of(), job.geometry(), ctx).render(edited);
        int w = img.width();
        int h = img.height();
        byte[] z = segment(zoneValues(img), w, h);
        Platform.runLater(() -> {
            zones = z;
            zonesW = w;
            zonesH = h;
            paint();
        });
    }

    /** Zone value (0..15, fractional) of every pixel. */
    private static float[] zoneValues(Image16 img) {
        final int w = img.width();
        final int h = img.height();
        final short[] d = img.data();
        final boolean linear = img.isLinear();
        final double[][] m = WorkingSpace.SRGB_TO_WORKING;
        // luminance weights of encoded sRGB data, after decoding
        final double lr = WorkingSpace.WR * m[0][0] + WorkingSpace.WG * m[1][0] + WorkingSpace.WB * m[2][0];
        final double lg = WorkingSpace.WR * m[0][1] + WorkingSpace.WG * m[1][1] + WorkingSpace.WB * m[2][1];
        final double lb = WorkingSpace.WR * m[0][2] + WorkingSpace.WG * m[1][2] + WorkingSpace.WB * m[2][2];
        final float[] out = new float[w * h];
        IntStream.range(0, h).parallel().forEach(y -> {
            for (int x = 0, o = y * w, i = o * 3; x < w; x++, o++, i += 3) {
                int r = d[i] & 0xFFFF;
                int g = d[i + 1] & 0xFFFF;
                int b = d[i + 2] & 0xFFFF;
                double lum = linear
                        ? WorkingSpace.luminance(r / 65535.0, g / 65535.0, b / 65535.0)
                        : lr * DECODE[r] + lg * DECODE[g] + lb * DECODE[b];
                out[o] = (float) (ZonesFilter.zoneOf(Math.max(0, Math.min(1, lum))) * (ZONES - 1));
            }
        });
        return out;
    }

    /**
     * Flat zone areas: a few passes of an edge preserving (bilateral) blur
     * of the zone values, rounding to whole zones and a majority filter
     * against single stray pixels.
     */
    static byte[] segment(float[] v, int w, int h) {
        final int radius = 2;
        final float range = 0.8f;           // zones: steps larger than that are edges
        final float[] rangeWeight = new float[64];
        for (int i = 0; i < rangeWeight.length; i++) {
            float dz = i / 16f;
            rangeWeight[i] = (float) Math.exp(-dz * dz / (2 * range * range));
        }
        float[] cur = v;
        for (int pass = 0; pass < 3; pass++) {
            final float[] in = cur;
            final float[] out = new float[w * h];
            IntStream.range(0, h).parallel().forEach(y -> {
                for (int x = 0; x < w; x++) {
                    float c = in[y * w + x];
                    float sum = 0;
                    float wsum = 0;
                    for (int yy = Math.max(0, y - radius); yy <= Math.min(h - 1, y + radius); yy++) {
                        for (int xx = Math.max(0, x - radius); xx <= Math.min(w - 1, x + radius); xx++) {
                            float n = in[yy * w + xx];
                            int k = (int) (Math.abs(n - c) * 16);
                            if (k < rangeWeight.length) {
                                float wt = rangeWeight[k];
                                sum += wt * n;
                                wsum += wt;
                            }
                        }
                    }
                    out[y * w + x] = sum / wsum;
                }
            });
            cur = out;
        }
        final float[] smooth = cur;
        final byte[] q = new byte[w * h];
        for (int i = 0; i < q.length; i++) {
            q[i] = (byte) Math.max(0, Math.min(ZONES - 1, Math.round(smooth[i])));
        }
        final byte[] out = new byte[w * h];
        IntStream.range(0, h).parallel().forEach(y -> {
            int[] count = new int[ZONES];
            for (int x = 0; x < w; x++) {
                java.util.Arrays.fill(count, 0);
                for (int yy = Math.max(0, y - 1); yy <= Math.min(h - 1, y + 1); yy++) {
                    for (int xx = Math.max(0, x - 1); xx <= Math.min(w - 1, x + 1); xx++) {
                        count[q[yy * w + xx]]++;
                    }
                }
                int own = q[y * w + x];
                int best = own;
                for (int z = 0; z < ZONES; z++) {
                    if (count[z] > count[best]) {
                        best = z;
                    }
                }
                out[y * w + x] = (byte) (count[own] >= 3 ? own : best);
            }
        });
        return out;
    }

    /** JavaFX thread: draws the zones with the focused one in yellow. */
    private void paint() {
        byte[] z = zones;
        if (z == null) {
            return;
        }
        int[] argb = new int[z.length];
        for (int i = 0; i < z.length; i++) {
            int zone = z[i];
            argb[i] = zone == focus ? YELLOW : GREY[zone];
        }
        WritableImage img = new WritableImage(zonesW, zonesH);
        img.getPixelWriter().setPixels(0, 0, zonesW, zonesH, PixelFormat.getIntArgbPreInstance(), argb, 0, zonesW);
        view.setImage(img);
    }
}
