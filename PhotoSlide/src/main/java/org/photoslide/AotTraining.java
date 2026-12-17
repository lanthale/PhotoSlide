package org.photoslide;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import org.photoslide.datamodel.Display16;
import org.photoslide.datamodel.Image16;
import org.photoslide.datamodel.RenderContext;
import org.photoslide.editpipeline.EditPipeline;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.BlendMode;
import org.photoslide.imageops.ImageFilter;
import org.photoslide.imageops.ParamSpec;
import org.photoslide.imageops.Styles;
import org.photoslide.imageops.ToolRegistry;

/**
 * Training run for the AOT cache (JEP 514/515) that the installer ships:
 * the build starts the packaged app once with -Dphotoslide.aotTraining=true
 * and -XX:AOTCacheOutput. The app starts as usual (so the classes of the
 * window are in the cache), then renders every tool and style a few times
 * on a synthetic photo (so the cache has profiles of the filters and the JIT
 * compiles them right away) and quits.
 */
public final class AotTraining {

    private static final Logger LOG = Logger.getLogger(AotTraining.class.getName());

    /** Time for the window and the background modules to settle before training. */
    private static final long SETTLE_MILLIS = 5_000;
    /** Ends the JVM if the training hangs (the cache is written at exit anyway). */
    private static final long TIMEOUT_MILLIS = 180_000;
    private static final int ROUNDS = 3;
    private static final BlendMode[] MODES = {BlendMode.NORMAL, BlendMode.SOFT_LIGHT, BlendMode.MULTIPLY,
        BlendMode.OVERLAY, BlendMode.COLOR_DODGE};

    private AotTraining() {
    }

    /** @return true if this run only trains the AOT cache */
    public static boolean active() {
        return Boolean.getBoolean("photoslide.aotTraining");
    }

    /** Starts the training after the main window is shown, then quits the app. */
    public static void start() {
        LOG.log(Level.INFO, "AOT training: window shown {0} ms after JVM start",
                java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime());
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(SETTLE_MILLIS);
                long t0 = System.nanoTime();
                exercise();
                LOG.log(Level.INFO, "AOT training done in {0} ms", (System.nanoTime() - t0) / 1_000_000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException | Error ex) {
                LOG.log(Level.WARNING, "AOT training failed", ex);
            }
            Platform.runLater(() -> {
                App.shutdownApp();
                Platform.exit();
            });
        }, "aotTraining");
        t.setDaemon(true);
        t.start();
        Thread timeout = new Thread(() -> {
            try {
                Thread.sleep(TIMEOUT_MILLIS);
                LOG.warning("AOT training timed out");
                System.exit(0);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }, "aotTrainingTimeout");
        timeout.setDaemon(true);
        timeout.start();
    }

    /** Renders every tool (in a few blend modes) and every style at two sizes. */
    static void exercise() {
        List<List<ImageFilter>> styles = new ArrayList<>();
        for (List<Styles.Style> l : Styles.byCategory().values()) {
            for (Styles.Style s : l) {
                styles.add(tools(s));
            }
        }
        int[][] sizes = {{800, 533}, {1600, 1067}};
        for (int round = 0; round < ROUNDS; round++) {
            for (int[] size : sizes) {
                Image16 src = synthetic(size[0], size[1]);
                RenderContext ctx = new RenderContext(size[0] / 6000.0);
                for (ToolRegistry.Tool t : ToolRegistry.tools()) {
                    for (BlendMode mode : MODES) {
                        AbstractImageFilter f = active(t.create());
                        f.setBlendMode(mode);
                        f.setOpacity(0.8f);
                        Display16.toArgb(EditPipeline.chain(List.of(f), ctx).render(src), false);
                    }
                }
                for (List<ImageFilter> tools : styles) {
                    Display16.toArgb(EditPipeline.chain(tools, ctx).render(src), false);
                }
            }
        }
    }

    private static List<ImageFilter> tools(Styles.Style s) {
        List<ImageFilter> tools = new ArrayList<>();
        int pos = 0;
        for (Supplier<AbstractImageFilter> t : s.tools()) {
            AbstractImageFilter f = t.get();
            f.setPosition(pos++);
            tools.add(f);
        }
        return tools;
    }

    /** The tool with its first slider moved, so it has an effect. */
    private static AbstractImageFilter active(AbstractImageFilter f) {
        for (ParamSpec p : f.params()) {
            if (p.kind() == ParamSpec.Kind.SLIDER) {
                f.setValue(p.index(), p.min() + 0.6f * (p.max() - p.min()));
                break;
            }
        }
        return f;
    }

    /** A gradient with some colour and noise, linear 16 bit. */
    private static Image16 synthetic(int w, int h) {
        short[] d = new short[w * h * 3];
        long seed = 42;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                double noise = ((seed >>> 40) & 0xFFFF) / 65535.0 - 0.5;
                double base = 0.02 + 0.6 * Math.pow((double) x / w, 2.2);
                double[] c = {base * (1 + 0.5 * Math.sin(y * 0.01)), base * (1 + 0.3 * Math.cos(x * 0.007)), base * 0.8};
                for (int k = 0; k < 3; k++) {
                    double v = Math.max(0, Math.min(1, c[k] + noise * 0.02));
                    d[(y * w + x) * 3 + k] = (short) Math.round(v * 65535);
                }
            }
        }
        return new Image16(w, h, d, true);
    }
}
