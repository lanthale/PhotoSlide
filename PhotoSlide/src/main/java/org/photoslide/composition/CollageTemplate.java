package org.photoslide.composition;

import java.util.ArrayList;
import java.util.List;
import org.photoslide.I18n;

/**
 * A ready-made layout: photo and text fields on a grid of 12 x 8 units
 * (landscape). On portrait paper it is used turned (x and y swapped).
 */
public record CollageTemplate(String id, List<Slot> slots) {

    /** A field; text fields become titles. */
    public record Slot(double x, double y, double w, double h, boolean text) {
    }

    static final double UNITS_W = 12;
    static final double UNITS_H = 8;

    public long photos() {
        return slots.stream().filter(s -> !s.text()).count();
    }

    public long texts() {
        return slots.stream().filter(Slot::text).count();
    }

    public String displayName() {
        String p = photos() == 1 ? I18n.t("compositionView.template.photo") : I18n.t("compositionView.template.photos", photos());
        long n = texts();
        return n == 0 ? p : p + " + " + (n == 1 ? I18n.t("compositionView.template.text") : I18n.t("compositionView.template.texts", n));
    }

    public static CollageTemplate byId(String id) {
        for (CollageTemplate t : ALL) {
            if (t.id().equals(id)) {
                return t;
            }
        }
        return null;
    }

    private static Slot p(double x, double y, double w, double h) {
        return new Slot(x, y, w, h, false);
    }

    private static Slot t(double x, double y, double w, double h) {
        return new Slot(x, y, w, h, true);
    }

    /** A row of n equal photos. */
    private static List<Slot> row(int n, double y, double h) {
        List<Slot> r = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            r.add(p(i * UNITS_W / n, y, UNITS_W / n, h));
        }
        return r;
    }

    private static CollageTemplate of(String id, Object... parts) {
        List<Slot> slots = new ArrayList<>();
        for (Object o : parts) {
            if (o instanceof Slot s) {
                slots.add(s);
            } else if (o instanceof List<?> l) {
                l.forEach(x -> slots.add((Slot) x));
            }
        }
        return new CollageTemplate(id, List.copyOf(slots));
    }

    public static final List<CollageTemplate> ALL = List.of(
            of("1-title", p(0, 0, 12, 6.6), t(0, 6.6, 12, 1.4)),
            of("2-title", row(2, 0, 6.6), t(0, 6.6, 12, 1.4)),
            of("2-name", p(0, 0, 5.5, 8), t(5.5, 0, 1, 8), p(6.5, 0, 5.5, 8)),
            of("3-big-left", p(0, 0, 7, 8), p(7, 0, 5, 4), p(7, 4, 5, 4)),
            of("3-title", row(3, 0, 6.6), t(0, 6.6, 12, 1.4)),
            of("3-name", p(0, 0, 4, 8), t(4, 0, 1.5, 5), p(5.5, 0, 6.5, 5), t(4, 5, 1.5, 3), p(5.5, 5, 6.5, 3)),
            of("4-grid", p(0, 0, 6, 4), p(6, 0, 6, 4), p(0, 4, 6, 4), p(6, 4, 6, 4)),
            of("4-big-left", p(0, 0, 8, 8), p(8, 0, 4, 8 / 3.0), p(8, 8 / 3.0, 4, 8 / 3.0), p(8, 16 / 3.0, 4, 8 / 3.0)),
            of("4-name", p(0, 0, 5, 4), t(5, 0, 2, 8), p(7, 0, 5, 4), p(0, 4, 5, 4), p(7, 4, 5, 4)),
            of("5-big-centre", p(0, 0, 3, 4), p(0, 4, 3, 4), p(3, 0, 6, 8), p(9, 0, 3, 4), p(9, 4, 3, 4)),
            of("5-band", row(3, 0, 3.5), t(0, 3.5, 12, 1), row(2, 4.5, 3.5)),
            of("5-name", p(0, 0, 3, 4), p(0, 4, 3, 4), t(3, 0, 1.5, 8), p(4.5, 0, 7.5, 5), p(4.5, 5, 3.75, 3), p(8.25, 5, 3.75, 3)),
            // like a print from a photo lab: name upright between the photos, a line of text below the big one
            of("6-name", p(0, 0, 3, 4), p(0, 4, 3, 4), t(3, 0, 1.5, 4.6), p(4.5, 0, 3.5, 4.6),
                    p(3, 4.6, 3.4, 3.4), t(6.4, 4.6, 1.6, 3.4), p(8, 0, 4, 4), p(8, 4, 4, 4)),
            of("6-grid", row(3, 0, 4), row(3, 4, 4)),
            of("6-title", row(3, 0, 3.3), t(0, 3.3, 12, 1.4), row(3, 4.7, 3.3)),
            of("7-big-left", p(0, 0, 6, 8), p(6, 0, 3, 8 / 3.0), p(9, 0, 3, 8 / 3.0), p(6, 8 / 3.0, 3, 8 / 3.0),
                    p(9, 8 / 3.0, 3, 8 / 3.0), p(6, 16 / 3.0, 3, 8 / 3.0), p(9, 16 / 3.0, 3, 8 / 3.0)),
            of("8-centre-title", row(3, 0, 8 / 3.0), p(0, 8 / 3.0, 4, 8 / 3.0), t(4, 8 / 3.0, 4, 8 / 3.0),
                    p(8, 8 / 3.0, 4, 8 / 3.0), row(3, 16 / 3.0, 8 / 3.0)),
            of("9-grid", row(3, 0, 8 / 3.0), row(3, 8 / 3.0, 8 / 3.0), row(3, 16 / 3.0, 8 / 3.0)),
            of("10-ring", row(4, 0, 2.4), p(0, 2.4, 3, 3.2), t(3, 2.4, 6, 3.2), p(9, 2.4, 3, 3.2), row(4, 5.6, 2.4)));
}
