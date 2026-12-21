package org.photoslide;

/**
 * A full-width view of the main window (map, compositions, slideshow, ...).
 * Its FXML is loaded by MainViewController on first use.
 */
public interface ViewModule {

    void injectMainController(MainViewController mainController);

    /** The module is shown (again). */
    default void activate() {
    }

    /**
     * The print button of the main window while the module is shown: true if
     * the module printed (or showed why not), false for the normal print dialog.
     */
    default boolean print() {
        return false;
    }

    /** The export button of the main window, like {@link #print()}. */
    default boolean export() {
        return false;
    }

    void shutdown();
}
