package org.photoslide.map;

import com.jogamp.newt.opengl.GLWindow;
import com.jogamp.opengl.GLAutoDrawable;
import gov.nasa.worldwind.WorldWindowGLAutoDrawable;
import gov.nasa.worldwind.WorldWindowImpl;
import gov.nasa.worldwind.event.NoOpInputHandler;
import gov.nasa.worldwind.view.orbit.BasicOrbitView;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;

/**
 * A WorldWind window on a NEWT {@link GLWindow} (embedded into JavaFX with
 * NewtCanvasJFX) instead of an AWT canvas: the parts of
 * WorldWindowGLAutoDrawable that need AWT components are replaced. All calls
 * that touch the scene belong on the NEWT event thread
 * ({@link #runOnEDT(Runnable)}), as they belong on the AWT thread in WorldWind.
 */
public class NewtWorldWindow extends WorldWindowGLAutoDrawable {

    private final GLWindow glWindow;
    private final AtomicBoolean redrawPending = new AtomicBoolean();

    public NewtWorldWindow(GLWindow glWindow) {
        this.glWindow = glWindow;
        initDrawable(glWindow);
        initGpuResourceCache(WorldWindowImpl.createGpuResourceCache());
        setView(new BasicOrbitView());
        setInputHandler(new NoOpInputHandler());
        endInitialization();
    }

    public GLWindow getGLWindow() {
        return glWindow;
    }

    /** Runs the task on the NEWT event thread (the rendering thread of this window). */
    public void runOnEDT(Runnable task) {
        glWindow.runOnEDTIfAvail(false, task);
    }

    @Override
    public void endInitialization() {
        // no dashboard (an AWT dialog) and no credits controller (needs an AWT component)
    }

    @Override
    public void reshape(GLAutoDrawable glAutoDrawable, int x, int y, int w, int h) {
        // the AWT version sets a minimum size on the component; the drawable
        // displays after a reshape by itself
    }

    @Override
    public void redraw() {
        // coalesce the requests (tiles arriving, view changes) into one frame.
        // Always deferred: inside NewtCanvasJFX the NEWT event thread is the
        // JavaFX thread, where runOnEDT would display at once, also from
        // within a display (endless recursion).
        if (redrawPending.compareAndSet(false, true)) {
            Platform.runLater(() -> runOnEDT(() -> {
                redrawPending.set(false);
                if (glWindow.isNativeValid() && glWindow.isVisible()) {
                    glWindow.display();
                }
            }));
        }
    }
}
