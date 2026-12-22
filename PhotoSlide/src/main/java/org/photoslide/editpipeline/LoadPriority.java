package org.photoslide.editpipeline;

/**
 * Gives the image the user looks at priority over thumbnails: while a
 * preview is loading, no new thumbnail starts. On a network share all reads
 * share the bandwidth, so the preview would otherwise wait for the thumbnails
 * of all visible grid cells.
 */
public final class LoadPriority {

    private static final Object LOCK = new Object();
    private static int foreground;

    private LoadPriority() {
    }

    /** A load the user waits for. Closing it twice does no harm. Any thread. */
    public static final class Foreground implements AutoCloseable {

        private boolean open = true;

        private Foreground() {
        }

        /** The thumbnails go on: the load is done, or nobody waits for it any more. */
        @Override
        public void close() {
            synchronized (LOCK) {
                if (open) {
                    open = false;
                    foreground--;
                    LOCK.notifyAll();
                }
            }
        }
    }

    /** Call before a load the user waits for (e.g. the preview), and close the result after it. */
    public static Foreground foreground() {
        synchronized (LOCK) {
            foreground++;
        }
        return new Foreground();
    }

    // a hanging preview must not stop the thumbnails for good
    private static final long MAX_WAIT_MS = 10_000;

    /** Called by background loads (thumbnails) before they start. */
    public static void awaitBackground() throws InterruptedException {
        long deadline = System.currentTimeMillis() + MAX_WAIT_MS;
        synchronized (LOCK) {
            long rest;
            while (foreground > 0 && (rest = deadline - System.currentTimeMillis()) > 0) {
                LOCK.wait(rest);
            }
        }
    }
}
