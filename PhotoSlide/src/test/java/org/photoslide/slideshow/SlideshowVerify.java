package org.photoslide.slideshow;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

/**
 * Checks the parts of the slideshow without user interface: total time,
 * order of the files, folder names, saving and renaming.
 *
 * <pre>
 * java ... org.photoslide.slideshow.SlideshowVerify
 * </pre>
 */
public final class SlideshowVerify {

    private SlideshowVerify() {
    }

    public static void main(String[] args) throws Exception {
        List<Double> hundred = Collections.nCopies(100, 3.0);
        check(SlideshowTiming.total(hundred, SlideTransition.CROSSFADE) == 399, "100 photos with transitions");
        check(SlideshowTiming.total(hundred, SlideTransition.NONE) == 300, "100 photos without transitions");
        check(SlideshowTiming.total(List.of(3.0, 3.0, 12.5), SlideTransition.WIPE) == 20.5, "title, photo and video");
        check(SlideshowTiming.total(List.of(), SlideTransition.WIPE) == 0, "empty show");
        check(SlideshowTiming.format(399).equals("6:39"), "minutes");
        check(SlideshowTiming.format(3725).equals("1:02:05"), "hours");

        check(SlideshowModel.merge(List.of("c", "x", "a"), List.of("a", "b", "c")).equals(List.of("c", "a", "b")),
                "saved order, missing left out, new at the end");

        check(SlideshowStore.folderName(null).equals("Unbenannt"), "no title");
        check(SlideshowStore.folderName("Rom: 1/2 \"A\"?").equals("Rom_ 1_2 _A__"), "forbidden characters");
        check(SlideshowStore.folderName("..").equals("_"), "no parent folder");
        check(SlideshowStore.folderName("Urlaub. ").equals("Urlaub_"), "ends with a dot");
        check(SlideshowStore.isReserved("unbenannt"), "reserved title");

        for (SlideTransition t : SlideTransition.values()) {
            SlideTransition.Frame end = t.at(1);
            check(end.in().equals(SlideTransition.Look.FULL), t.name() + " ends with the new slide");
        }
        for (SlideFormat f : SlideFormat.values()) {
            double[] s = f.fit(1920, 1080);
            check(s[0] <= 1920.001 && s[1] <= 1080.001 && Math.abs(s[0] / s[1] - f.ratio()) < 1e-6, "format " + f.name());
        }

        Path root = Files.createTempDirectory("slideshows");
        try {
            SlideshowStore store = new SlideshowStore(root);
            SlideshowModel m = new SlideshowModel();
            m.event = "/photos/a";
            m.order = List.of("2", "1");
            store.saveDraft(m);
            Files.createDirectories(store.cacheFolder(null));
            Files.writeString(store.cacheFolder(null).resolve("x.jpg"), "x");
            check(store.load(null).order.equals(List.of("2", "1")), "draft without title");
            check(store.names().isEmpty(), "not a saved show");
            store.rename(null, "Rom");
            m.name = "Rom";
            store.save(m);
            check(store.names().equals(List.of("Rom")), "saved");
            check(Files.exists(store.cacheFolder("Rom").resolve("x.jpg")) && !store.exists(null), "copies move with the title");
            m.seconds = 7;
            m.changed = true;
            store.saveDraft(m);
            check(store.load("Rom").seconds == 7 && store.load("Rom").changed, "draft of a saved show");
            store.discardDraft(m);
            check(store.load("Rom").seconds == 3, "draft discarded");
            store.rename("Rom", "rom");
            check(Files.exists(store.cacheFolder("rom").resolve("x.jpg")), "only the case changed");
            store.delete("rom");
            check(!store.exists("rom"), "deleted");
        } finally {
            SlideshowStore.deleteFolder(root);
        }
        System.out.println("Slideshow OK");
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok: " + what);
    }
}
