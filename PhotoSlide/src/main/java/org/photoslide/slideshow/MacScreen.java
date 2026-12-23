package org.photoslide.slideshow;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * What a show that covers the whole screen needs from macOS.
 *
 * The full screen mode of macOS is not used for the show: it moves the window
 * to a space of its own and blocks the JavaFX thread until that is done. An
 * ordinary window without a frame covers the screen instead, while the menu bar
 * and the Dock are hidden.
 */
final class MacScreen {

    private static final Logger LOG = Logger.getLogger(MacScreen.class.getName());
    static final boolean IS_MAC = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("mac");

    // NSApplicationPresentationOptions; the menu bar can only be hidden together with the Dock
    private static final long DEFAULT = 0;
    private static final long HIDE_DOCK = 1 << 1;
    private static final long HIDE_MENU_BAR = 1 << 3;

    /** The brightness reserve that macOS keeps for its own controls. */
    private static final double SYSTEM_HEADROOM = 1.2;
    private static final MemoryLayout RECT = MemoryLayout.structLayout(ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE,
            ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE);

    private MacScreen() {
    }

    /** On the JavaFX thread, which is the main thread of the program on macOS. */
    static void hideMenuBar(boolean hide) {
        if (!IS_MAC) {
            return;
        }
        try (Arena arena = Arena.ofConfined()) {
            ObjC objc = new ObjC(arena);
            objc.call(objc.application(), "setPresentationOptions:", ValueLayout.JAVA_LONG,
                    hide ? HIDE_DOCK | HIDE_MENU_BAR : DEFAULT);
        } catch (Throwable ex) {
            LOG.log(Level.WARNING, "Cannot " + (hide ? "hide" : "show") + " the menu bar", ex);
        }
    }

    /**
     * Keeps the brightness reserve (EDR headroom) of the screen while the
     * frontmost window of the program covers it.
     *
     * The controls of macOS are drawn a little brighter than white. 15 seconds
     * after the last of them is covered, macOS takes the reserve back in 240
     * steps, and gives it again in 240 steps when they reappear. The window
     * server tells every program about every step. That takes 2 seconds, but
     * nearly 30 when the window server is slow, and nothing on the screen moves
     * until then. A dot in the corner that asks for the same reserve prevents
     * both. It is nearly black, and goes with the window.
     *
     * On the JavaFX thread, after the window is shown.
     */
    static void keepHeadroom() {
        if (!IS_MAC) {
            return;
        }
        try (Arena arena = Arena.ofConfined()) {
            ObjC objc = new ObjC(arena);
            MemorySegment layerClass = objc.classOf("CALayer");
            if (!objc.has(layerClass, "setPreferredDynamicRange:")) {
                return;                                              // before macOS 26
            }
            MemorySegment window = objc.get(objc.get(objc.application(), "orderedWindows"), "firstObject");
            double headroom = objc.number(objc.get(window, "screen"),
                    "maximumExtendedDynamicRangeColorComponentValue");
            if (headroom <= 1) {
                return;                                              // no reserve that could be taken back
            }
            SymbolLookup graphics = SymbolLookup.libraryLookup(
                    "/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics", arena);
            SymbolLookup animation = SymbolLookup.libraryLookup(
                    "/System/Library/Frameworks/QuartzCore.framework/QuartzCore", arena);
            Linker linker = Linker.nativeLinker();
            MemorySegment space = (MemorySegment) linker.downcallHandle(graphics.findOrThrow("CGColorSpaceCreateWithName"),
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS))
                    .invokeExact(constant(graphics, "kCGColorSpaceExtendedLinearSRGB"));
            MemorySegment color = (MemorySegment) linker.downcallHandle(
                    graphics.findOrThrow("CGColorCreateWithContentHeadroom"),
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_FLOAT, ValueLayout.ADDRESS,
                            ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE))
                    .invokeExact((float) Math.max(headroom, SYSTEM_HEADROOM), space, 0.001, 0.001, 0.001, 1.0);
            MemorySegment dot = objc.get(layerClass, "layer");
            MemorySegment frame = arena.allocate(RECT);              // one point at 0, 0
            frame.setAtIndex(ValueLayout.JAVA_DOUBLE, 2, 1);
            frame.setAtIndex(ValueLayout.JAVA_DOUBLE, 3, 1);
            objc.call(dot, "setFrame:", RECT, frame);
            objc.call(dot, "setPreferredDynamicRange:", ValueLayout.ADDRESS, constant(animation, "CADynamicRangeHigh"));
            objc.call(dot, "setBackgroundColor:", ValueLayout.ADDRESS, color);
            // a view of its own: JavaFX gives the window its layers only after it is shown
            MemorySegment view = objc.get(objc.get(objc.classOf("NSView"), "alloc"), "init");
            objc.call(view, "setFrame:", RECT, frame);
            objc.call(view, "setWantsLayer:", ValueLayout.JAVA_BOOLEAN, true);
            objc.call(objc.get(view, "layer"), "addSublayer:", ValueLayout.ADDRESS, dot);
            objc.call(objc.get(window, "contentView"), "addSubview:", ValueLayout.ADDRESS, view);
            objc.get(view, "release");                               // the window keeps it
            FunctionDescriptor release = FunctionDescriptor.ofVoid(ValueLayout.ADDRESS);
            linker.downcallHandle(graphics.findOrThrow("CGColorRelease"), release).invokeExact(color);
            linker.downcallHandle(graphics.findOrThrow("CGColorSpaceRelease"), release).invokeExact(space);
        } catch (Throwable ex) {
            LOG.log(Level.WARNING, "Cannot keep the brightness reserve of the screen", ex);
        }
    }

    /** The object that a constant of a framework points to. */
    private static MemorySegment constant(SymbolLookup library, String name) {
        return library.findOrThrow(name).reinterpret(ValueLayout.ADDRESS.byteSize()).get(ValueLayout.ADDRESS, 0);
    }

    /** The few forms of Objective-C messages needed here; a message to nil answers 0. */
    private static final class ObjC {

        private final Arena arena;
        private final Linker linker = Linker.nativeLinker();
        private final MemorySegment send;
        private final MethodHandle getClass;
        private final MethodHandle selector;

        ObjC(Arena arena) {
            this.arena = arena;
            SymbolLookup lib = SymbolLookup.libraryLookup("/usr/lib/libobjc.A.dylib", arena);
            FunctionDescriptor byName = FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS);
            send = lib.findOrThrow("objc_msgSend");
            getClass = linker.downcallHandle(lib.findOrThrow("objc_getClass"), byName);
            selector = linker.downcallHandle(lib.findOrThrow("sel_registerName"), byName);
        }

        MemorySegment classOf(String name) throws Throwable {
            return (MemorySegment) getClass.invokeExact(arena.allocateFrom(name));
        }

        private MemorySegment selector(String name) throws Throwable {
            return (MemorySegment) selector.invokeExact(arena.allocateFrom(name));
        }

        MemorySegment application() throws Throwable {
            return get(classOf("NSApplication"), "sharedApplication");
        }

        MemorySegment get(MemorySegment target, String message) throws Throwable {
            return (MemorySegment) linker.downcallHandle(send,
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS))
                    .invokeExact(target, selector(message));
        }

        double number(MemorySegment target, String message) throws Throwable {
            return (double) linker.downcallHandle(send,
                    FunctionDescriptor.of(ValueLayout.JAVA_DOUBLE, ValueLayout.ADDRESS, ValueLayout.ADDRESS))
                    .invokeExact(target, selector(message));
        }

        boolean has(MemorySegment type, String method) throws Throwable {
            return (boolean) linker.downcallHandle(send,
                    FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS))
                    .invokeExact(type, selector("instancesRespondToSelector:"), selector(method));
        }

        void call(MemorySegment target, String message, MemoryLayout type, Object value) throws Throwable {
            linker.downcallHandle(send, FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, type))
                    .invoke(target, selector(message), value);
        }
    }
}
