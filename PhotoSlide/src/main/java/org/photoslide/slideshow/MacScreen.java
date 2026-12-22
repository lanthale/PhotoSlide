package org.photoslide.slideshow;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Hides the menu bar and the Dock of macOS while PhotoSlide is the active
 * program, so that an ordinary window without a frame covers the whole screen.
 *
 * The full screen mode of macOS is not used for the show: it moves the window
 * to a space of its own, and with JavaFX the window server can block the
 * JavaFX thread for up to half a minute on the way in, during the show and on
 * the way out.
 */
final class MacScreen {

    private static final Logger LOG = Logger.getLogger(MacScreen.class.getName());
    static final boolean IS_MAC = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("mac");

    // NSApplicationPresentationOptions; the menu bar can only be hidden together with the Dock
    private static final long DEFAULT = 0;
    private static final long HIDE_DOCK = 1 << 1;
    private static final long HIDE_MENU_BAR = 1 << 3;

    private MacScreen() {
    }

    /** On the JavaFX thread, which is the main thread of the program on macOS. */
    static void hideMenuBar(boolean hide) {
        if (!IS_MAC) {
            return;
        }
        try (Arena arena = Arena.ofConfined()) {
            Linker linker = Linker.nativeLinker();
            SymbolLookup objc = SymbolLookup.libraryLookup("/usr/lib/libobjc.A.dylib", arena);
            FunctionDescriptor byName = FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS);
            MethodHandle getClass = linker.downcallHandle(objc.findOrThrow("objc_getClass"), byName);
            MethodHandle selector = linker.downcallHandle(objc.findOrThrow("sel_registerName"), byName);
            MemorySegment send = objc.findOrThrow("objc_msgSend");
            MemorySegment app = (MemorySegment) linker.downcallHandle(send,
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS))
                    .invokeExact((MemorySegment) getClass.invokeExact(arena.allocateFrom("NSApplication")),
                            (MemorySegment) selector.invokeExact(arena.allocateFrom("sharedApplication")));
            linker.downcallHandle(send,
                    FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG))
                    .invokeExact(app, (MemorySegment) selector.invokeExact(arena.allocateFrom("setPresentationOptions:")),
                            hide ? HIDE_DOCK | HIDE_MENU_BAR : DEFAULT);
        } catch (Throwable ex) {
            LOG.log(Level.WARNING, "Cannot " + (hide ? "hide" : "show") + " the menu bar", ex);
        }
    }
}
