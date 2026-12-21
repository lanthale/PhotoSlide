package org.photoslide.composition;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javafx.geometry.Insets;
import org.photoslide.composition.CollageModel.Item;

/**
 * The patterns of "Arrange": pure geometry in cm, stored as fractions of the
 * paper. The photos are placed inside the frame, with the gap between them
 * and to the inner edge.
 */
public final class CollageLayouts {

    private CollageLayouts() {
    }

    /**
     * Places the items of the model.
     *
     * @param aspects width / height of each photo, in the order of the items
     */
    public static void arrange(CollageModel m, List<Double> aspects) {
        CollageTemplate template = m.template == null ? null : CollageTemplate.byId(m.template);
        if (template != null) {
            applyTemplate(m, template);
            return;
        }
        // a pattern has no empty fields; titles of a template stay where they are
        List<Double> keep = new ArrayList<>();
        for (int i = 0; i < m.items.size(); i++) {
            if (m.items.get(i).path != null) {
                keep.add(aspects.get(i));
            }
        }
        m.items.removeIf(it -> it.path == null);
        aspects = keep;
        for (CollageModel.Title t : m.titles) {
            t.slot = -1;
        }
        List<Item> items = m.items;
        if (items.isEmpty()) {
            return;
        }
        double pw = m.widthCm();
        double ph = m.heightCm();
        Insets in = m.frame.insets(pw, ph);
        double gap = Math.max(0, m.gapMm) / 10.0;
        // the area for the photos
        double ax = in.getLeft() + gap;
        double ay = in.getTop() + gap;
        double aw = pw - in.getLeft() - in.getRight() - 2 * gap;
        double ah = ph - in.getTop() - in.getBottom() - 2 * gap;
        if (aw <= 0 || ah <= 0) {
            return;
        }
        List<double[]> boxes = switch (m.pattern) {
            case GRID ->
                grid(items.size(), aspects, aw, ah, gap);
            case MOSAIC ->
                mosaic(aspects, aw, ah, gap);
            case POLAROID ->
                grid(items.size(), aspects, aw, ah, gap);
        };
        Random rnd = new Random(m.seed);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            double[] b = boxes.get(i);
            double x = ax + b[0], y = ay + b[1], w = b[2], h = b[3];
            it.polaroid = m.pattern == CollagePattern.POLAROID;
            it.rotation = 0;
            if (it.polaroid) {
                // a bit smaller than its cell, turned and moved a little
                double k = 0.9;
                double nx = x + w * (1 - k) / 2 + (rnd.nextDouble() - 0.5) * w * 0.08;
                double ny = y + h * (1 - k) / 2 + (rnd.nextDouble() - 0.5) * h * 0.08;
                x = nx;
                y = ny;
                w *= k;
                h *= k;
                it.rotation = (rnd.nextDouble() * 2 - 1) * 8;
            }
            it.x = x / pw;
            it.y = y / ph;
            it.w = w / pw;
            it.h = h / ph;
            it.fitOnLoad = false;
        }
        m.arranged = true;
    }

    /**
     * Puts the photos into the photo fields of the template in their order
     * (photos beyond the fields are taken off, missing ones leave empty
     * fields) and a title into each text field. Titles of text fields of the
     * template used before keep their text and look.
     */
    public static void applyTemplate(CollageModel m, CollageTemplate template) {
        double pw = m.widthCm();
        double ph = m.heightCm();
        boolean turned = ph > pw;
        double uw = turned ? CollageTemplate.UNITS_H : CollageTemplate.UNITS_W;
        double uh = turned ? CollageTemplate.UNITS_W : CollageTemplate.UNITS_H;
        Insets in = m.frame.insets(pw, ph);
        double gap = Math.max(0, m.gapMm) / 10.0;
        // half a gap around each field: a gap between them and at the edge
        double ax = in.getLeft() + gap / 2;
        double ay = in.getTop() + gap / 2;
        double aw = pw - in.getLeft() - in.getRight() - gap;
        double ah = ph - in.getTop() - in.getBottom() - gap;
        if (aw <= 0 || ah <= 0) {
            return;
        }
        double sx = aw / uw;
        double sy = ah / uh;

        List<Item> photos = new ArrayList<>(m.items);
        // fields filled first, empty ones last
        photos.sort((a, b) -> Boolean.compare(a.path == null, b.path == null));
        List<CollageModel.Title> oldTitles = new ArrayList<>();
        for (CollageModel.Title t : m.titles) {
            if (t.slot >= 0) {
                oldTitles.add(t);
            }
        }
        oldTitles.sort((a, b) -> Integer.compare(a.slot, b.slot));
        m.titles.removeAll(oldTitles);

        List<Item> items = new ArrayList<>();
        int photoIndex = 0;
        int textIndex = 0;
        for (CollageTemplate.Slot s : template.slots()) {
            double x = turned ? s.y() : s.x();
            double y = turned ? s.x() : s.y();
            double w = turned ? s.h() : s.w();
            double h = turned ? s.w() : s.h();
            double bx = ax + x * sx + gap / 2;
            double by = ay + y * sy + gap / 2;
            double bw = Math.max(0.1, w * sx - gap);
            double bh = Math.max(0.1, h * sy - gap);
            if (!s.text()) {
                Item it = photoIndex < photos.size() ? photos.get(photoIndex) : new Item();
                photoIndex++;
                it.x = bx / pw;
                it.y = by / ph;
                it.w = bw / pw;
                it.h = bh / ph;
                it.rotation = 0;
                it.polaroid = false;
                it.fitOnLoad = false;
                items.add(it);
            } else {
                CollageModel.Title t = textIndex < oldTitles.size() ? oldTitles.get(textIndex) : newTitle(m, textIndex, bw, bh, pw, ph);
                t.slot = textIndex;
                t.x = (bx + bw / 2) / pw;
                t.y = (by + bh / 2) / ph;
                t.boxW = bw / pw;
                t.boxH = bh / ph;
                t.vertical = bh > bw * 2.5;
                m.titles.add(t);
                textIndex++;
            }
        }
        // titles of text fields the new template does not have belonged to the old layout: gone
        m.items.clear();
        m.items.addAll(items);
        m.template = template.id();
        m.arranged = true;
    }

    /** The title of a text field: handwriting in dark blue, as large as the field allows. */
    private static CollageModel.Title newTitle(CollageModel m, int index, double bw, double bh, double pw, double ph) {
        CollageModel.Title t = new CollageModel.Title();
        t.text = index == 0
                ? (m.name != null ? m.name : org.photoslide.I18n.t("compositionView.sampleTitle"))
                : org.photoslide.I18n.t("compositionView.sampleText");
        t.fontFamily = scriptFont();
        t.color = "#1f3a93";
        t.bold = false;
        t.shadow = false;
        boolean vertical = bh > bw * 2.5;
        // the text is made smaller in the renderer until it fits the field
        t.size = (vertical ? bw * 0.75 : bh * 0.6) / Math.min(pw, ph);
        return t;
    }

    private static String scriptFont;

    /** A handwriting font of the system, otherwise a serif one. */
    static synchronized String scriptFont() {
        if (scriptFont == null) {
            List<String> families = javafx.scene.text.Font.getFamilies();
            scriptFont = "Georgia";
            for (String f : List.of("Bradley Hand", "Segoe Print", "Snell Roundhand", "URW Chancery L", "Comic Neue", "Georgia")) {
                if (families.contains(f)) {
                    scriptFont = f;
                    break;
                }
            }
        }
        return scriptFont;
    }

    /**
     * Equal cells: the number of columns whose cells come closest to the
     * shape of the photos, with few empty cells. The last row is centred.
     */
    static List<double[]> grid(int n, List<Double> aspects, double aw, double ah, double gap) {
        double mean = Math.exp(aspects.stream().mapToDouble(a -> Math.log(Math.max(0.05, a))).average().orElse(0));
        int bestCols = 1;
        double bestScore = Double.MAX_VALUE;
        for (int cols = 1; cols <= n; cols++) {
            int rows = (n + cols - 1) / cols;
            double cw = (aw - (cols - 1) * gap) / cols;
            double ch = (ah - (rows - 1) * gap) / rows;
            if (cw <= 0 || ch <= 0) {
                continue;
            }
            double shape = Math.abs(Math.log((cw / ch) / mean));
            double empty = (double) (rows * cols - n) / (rows * cols);
            double score = shape + empty * 1.5;
            if (score < bestScore) {
                bestScore = score;
                bestCols = cols;
            }
        }
        int cols = bestCols;
        int rows = (n + cols - 1) / cols;
        double cw = (aw - (cols - 1) * gap) / cols;
        double ch = (ah - (rows - 1) * gap) / rows;
        List<double[]> boxes = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int r = i / cols;
            int c = i % cols;
            int inRow = r == rows - 1 ? n - r * cols : cols;
            double offset = (cols - inRow) * (cw + gap) / 2;
            boxes.add(new double[]{offset + c * (cw + gap), r * (ch + gap), cw, ch});
        }
        return boxes;
    }

    /**
     * Rows of equal height in which the photos keep their shape; the number
     * of rows that covers most of the area, centred.
     */
    static List<double[]> mosaic(List<Double> aspects, double aw, double ah, double gap) {
        int n = aspects.size();
        List<double[]> best = null;
        double bestArea = -1;
        for (int rows = 1; rows <= n; rows++) {
            List<List<Integer>> split = splitRows(aspects, rows);
            // height of each row so that it fills the width
            double[] rh = new double[split.size()];
            double total = 0;
            for (int r = 0; r < split.size(); r++) {
                double sum = split.get(r).stream().mapToDouble(aspects::get).sum();
                rh[r] = (aw - (split.get(r).size() - 1) * gap) / sum;
                total += rh[r];
            }
            double free = ah - (split.size() - 1) * gap;
            if (free <= 0) {
                continue;
            }
            double k = Math.min(1, free / total);
            List<double[]> boxes = new ArrayList<>(n);
            double used = 0;
            double y = 0;
            double heightAll = total * k + (split.size() - 1) * gap;
            double y0 = (ah - heightAll) / 2;
            for (int r = 0; r < split.size(); r++) {
                double h = rh[r] * k;
                double rowW = 0;
                for (int i : split.get(r)) {
                    rowW += aspects.get(i) * h;
                }
                rowW += (split.get(r).size() - 1) * gap;
                double x = (aw - rowW) / 2;
                for (int i : split.get(r)) {
                    double w = aspects.get(i) * h;
                    boxes.add(new double[]{i, x, y0 + y, w, h});
                    used += w * h;
                    x += w + gap;
                }
                y += h + gap;
            }
            if (used > bestArea) {
                bestArea = used;
                best = boxes;
            }
        }
        // back into the order of the items
        double[][] ordered = new double[n][];
        for (double[] b : best) {
            ordered[(int) b[0]] = new double[]{b[1], b[2], b[3], b[4]};
        }
        return List.of(ordered);
    }

    /** The photos in their order into rows of about the same total width. */
    private static List<List<Integer>> splitRows(List<Double> aspects, int rows) {
        double total = aspects.stream().mapToDouble(Double::doubleValue).sum();
        double target = total / rows;
        List<List<Integer>> result = new ArrayList<>();
        List<Integer> row = new ArrayList<>();
        double sum = 0;
        for (int i = 0; i < aspects.size(); i++) {
            double a = aspects.get(i);
            int left = aspects.size() - i;
            int rowsLeft = rows - result.size();
            // close the row when adding the photo goes further past the target than stopping before it
            if (!row.isEmpty() && rowsLeft > 1 && left >= rowsLeft - 1
                    && Math.abs(sum + a - target) > Math.abs(sum - target)) {
                result.add(row);
                row = new ArrayList<>();
                sum = 0;
            }
            row.add(i);
            sum += a;
        }
        if (!row.isEmpty()) {
            result.add(row);
        }
        return result;
    }
}
