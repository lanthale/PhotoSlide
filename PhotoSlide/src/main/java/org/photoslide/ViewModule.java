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
     * The module is hidden: another module or the browser is shown. Its
     * background loads must end here, they slow down the view shown now.
     */
    default void deactivate() {
    }

    /**
     * True if the module is thrown away when it is left (after deactivate()
     * and shutdown()) and loaded again on its next use.
     */
    default boolean unloadOnLeave() {
        return false;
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

    /** The topic the help button shows while the module is shown, see HelpTopics. */
    String helpTopic();

    void shutdown();
}
