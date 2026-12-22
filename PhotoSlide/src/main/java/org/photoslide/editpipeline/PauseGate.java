package org.photoslide.editpipeline;

/**
 * Stops the background loads of a view while it is hidden: they wait before
 * the next file and go on when the view is shown again. Otherwise they share
 * the disk or network share with the view the user looks at.
 */
public final class PauseGate {

    private boolean paused;

    public synchronized void pause() {
        paused = true;
    }

    public synchronized void resume() {
        paused = false;
        notifyAll();
    }

    /** Called by a background load before it starts a file. Not on the JavaFX thread. */
    public synchronized void await() throws InterruptedException {
        while (paused) {
            wait();
        }
    }
}
