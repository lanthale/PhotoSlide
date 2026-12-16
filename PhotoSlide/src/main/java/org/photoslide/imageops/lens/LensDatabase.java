package org.photoslide.imageops.lens;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * The lens database of the lensfun project (XML files in
 * resources/org/photoslide/lensfun, CC BY-SA 3.0, see
 * THIRD-PARTY-NOTICES.md), read in pure Java: cameras, mounts and the
 * calibrations of the lenses (distortion, lateral chromatic aberration,
 * vignetting). Loaded once on first use.
 */
public final class LensDatabase {

    private static final Logger LOG = Logger.getLogger(LensDatabase.class.getName());
    private static final String FOLDER = "/org/photoslide/lensfun/";

    public record Camera(String maker, String model, String mount, float crop) {
    }

    public record Distortion(float focal, float realFocal, int model, float[] terms) {

        public static final int POLY3 = 1, POLY5 = 2, PTLENS = 3;
    }

    public record Tca(float focal, int model, float[] terms) {

        /** linear: terms kr, kb; poly3: terms vr, vb, cr, cb, br, bb */
        public static final int LINEAR = 1, POLY3 = 2;
    }

    public record Vignetting(float focal, float aperture, float distance, float[] k) {
    }

    public record Lens(String maker, String model, List<String> mounts, float crop, float aspect,
            float centerX, float centerY, boolean rectilinear,
            List<Distortion> distortion, List<Tca> tca, List<Vignetting> vignetting) {

        /** "Maker Model", without repeating the maker. */
        public String displayName() {
            return model.toLowerCase(Locale.ROOT).startsWith(maker.toLowerCase(Locale.ROOT))
                    ? model : maker + " " + model;
        }

        public boolean hasCalibration() {
            return !distortion.isEmpty() || !tca.isEmpty() || !vignetting.isEmpty();
        }
    }

    private static volatile LensDatabase instance;

    private final List<Camera> cameras = new ArrayList<>();
    private final List<Lens> lenses = new ArrayList<>();
    /** mount -> compatible mounts (lenses of these fit) */
    private final Map<String, Set<String>> compat = new HashMap<>();

    private LensDatabase() {
    }

    /** The database (read on the first call, any thread). */
    public static LensDatabase get() {
        LensDatabase db = instance;
        if (db == null) {
            synchronized (LensDatabase.class) {
                db = instance;
                if (db == null) {
                    db = new LensDatabase();
                    db.load();
                    instance = db;
                }
            }
        }
        return db;
    }

    public List<Lens> lenses() {
        return Collections.unmodifiableList(lenses);
    }

    // ------------------------------------------------------------------
    // reading
    // ------------------------------------------------------------------
    private void load() {
        long start = System.currentTimeMillis();
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(false);
            f.setValidating(false);
            // the files name a DTD that is not shipped: never load it
            f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            for (String name : index()) {
                try (InputStream in = LensDatabase.class.getResourceAsStream(FOLDER + name)) {
                    if (in != null) {
                        read(b.parse(in));
                    }
                } catch (Exception ex) {
                    LOG.log(Level.WARNING, "Cannot read lens database file " + name, ex);
                }
            }
        } catch (Exception ex) {
            LOG.log(Level.WARNING, "Cannot read the lens database", ex);
        }
        lenses.sort(Comparator.comparing(Lens::displayName, String.CASE_INSENSITIVE_ORDER));
        LOG.log(Level.FINE, "Lens database: {0} cameras, {1} lenses in {2} ms",
                new Object[]{cameras.size(), lenses.size(), System.currentTimeMillis() - start});
    }

    private static List<String> index() throws IOException {
        List<String> names = new ArrayList<>();
        try (InputStream in = LensDatabase.class.getResourceAsStream(FOLDER + "index.txt")) {
            if (in == null) {
                return names;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null;) {
                if (!line.isBlank()) {
                    names.add(line.trim());
                }
            }
        }
        return names;
    }

    private void read(Document doc) {
        Element root = doc.getDocumentElement();
        for (Element m : children(root, "mount")) {
            String name = text(m, "name");
            if (name != null) {
                Set<String> set = compat.computeIfAbsent(name, k -> new HashSet<>());
                for (Element c : children(m, "compat")) {
                    set.add(c.getTextContent().trim());
                }
            }
        }
        for (Element c : children(root, "camera")) {
            String maker = text(c, "maker");
            String model = text(c, "model");
            if (maker != null && model != null) {
                cameras.add(new Camera(maker, model, text(c, "mount"), number(text(c, "cropfactor"), 1)));
            }
        }
        for (Element l : children(root, "lens")) {
            String maker = text(l, "maker");
            String model = text(l, "model");
            if (maker == null || model == null) {
                continue;
            }
            List<String> mounts = new ArrayList<>();
            for (Element m : children(l, "mount")) {
                mounts.add(m.getTextContent().trim());
            }
            String type = text(l, "type");
            float cx = 0, cy = 0;
            Element center = first(l, "center");
            if (center != null) {
                cx = number(center.getAttribute("x"), 0);
                cy = number(center.getAttribute("y"), 0);
            }
            List<Distortion> dist = new ArrayList<>();
            List<Tca> tca = new ArrayList<>();
            List<Vignetting> vig = new ArrayList<>();
            for (Element cal : children(l, "calibration")) {
                for (Element d : children(cal, "distortion")) {
                    float focal = number(d.getAttribute("focal"), 0);
                    float real = number(d.getAttribute("real-focal"), focal);
                    switch (d.getAttribute("model")) {
                        case "poly3" -> dist.add(new Distortion(focal, real, Distortion.POLY3,
                                new float[]{number(d.getAttribute("k1"), 0), 0, 0}));
                        case "poly5" -> dist.add(new Distortion(focal, real, Distortion.POLY5,
                                new float[]{number(d.getAttribute("k1"), 0), number(d.getAttribute("k2"), 0), 0}));
                        case "ptlens" -> dist.add(new Distortion(focal, real, Distortion.PTLENS,
                                new float[]{number(d.getAttribute("a"), 0), number(d.getAttribute("b"), 0),
                                    number(d.getAttribute("c"), 0)}));
                        default -> {
                        }
                    }
                }
                for (Element t : children(cal, "tca")) {
                    float focal = number(t.getAttribute("focal"), 0);
                    switch (t.getAttribute("model")) {
                        case "linear" -> tca.add(new Tca(focal, Tca.LINEAR,
                                new float[]{number(t.getAttribute("kr"), 1), number(t.getAttribute("kb"), 1), 0, 0, 0, 0}));
                        case "poly3" -> tca.add(new Tca(focal, Tca.POLY3, new float[]{
                            number(t.getAttribute("vr"), 1), number(t.getAttribute("vb"), 1),
                            number(t.getAttribute("cr"), 0), number(t.getAttribute("cb"), 0),
                            number(t.getAttribute("br"), 0), number(t.getAttribute("bb"), 0)}));
                        default -> {
                        }
                    }
                }
                for (Element v : children(cal, "vignetting")) {
                    if ("pa".equals(v.getAttribute("model"))) {
                        vig.add(new Vignetting(number(v.getAttribute("focal"), 0),
                                number(v.getAttribute("aperture"), 0), number(v.getAttribute("distance"), 1000),
                                new float[]{number(v.getAttribute("k1"), 0), number(v.getAttribute("k2"), 0),
                                    number(v.getAttribute("k3"), 0)}));
                    }
                }
            }
            dist.sort(Comparator.comparingDouble(Distortion::focal));
            tca.sort(Comparator.comparingDouble(Tca::focal));
            lenses.add(new Lens(maker, model, mounts, number(text(l, "cropfactor"), 1),
                    aspect(text(l, "aspect-ratio")), cx, cy, type == null || type.equals("rectilinear"),
                    dist, tca, vig));
        }
    }

    /** "3:2" or "1.5"; lensfun's default is 3:2. */
    private static float aspect(String s) {
        if (s == null || s.isBlank()) {
            return 1.5f;
        }
        int colon = s.indexOf(':');
        if (colon > 0) {
            float a = number(s.substring(0, colon), 3);
            float b = number(s.substring(colon + 1), 2);
            return b == 0 ? 1.5f : a / b;
        }
        return number(s, 1.5f);
    }

    private static List<Element> children(Element parent, String tag) {
        List<Element> list = new ArrayList<>();
        NodeList nl = parent.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            Node n = nl.item(i);
            if (n instanceof Element e && e.getTagName().equals(tag)) {
                list.add(e);
            }
        }
        return list;
    }

    private static Element first(Element parent, String tag) {
        List<Element> l = children(parent, tag);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Text of the child without lang attribute (the others are translations). */
    private static String text(Element parent, String tag) {
        String any = null;
        for (Element e : children(parent, tag)) {
            String t = e.getTextContent().trim();
            if (!e.hasAttribute("lang")) {
                return t;
            }
            if (any == null) {
                any = t;
            }
        }
        return any;
    }

    private static float number(String s, float def) {
        if (s == null || s.isBlank()) {
            return def;
        }
        try {
            return Float.parseFloat(s.trim());
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    // ------------------------------------------------------------------
    // matching
    // ------------------------------------------------------------------
    /** The camera of the EXIF maker and model, or null. */
    public Camera findCamera(String make, String model) {
        if (make == null || model == null) {
            return null;
        }
        String mk = squeeze(make);
        String md = squeeze(model);
        Camera contains = null;
        for (Camera c : cameras) {
            if (squeeze(c.maker()).equals(mk)) {
                String cm = squeeze(c.model());
                if (cm.equals(md)) {
                    return c;
                }
                if (contains == null && (md.endsWith(cm) || cm.endsWith(md))) {
                    contains = c;
                }
            }
        }
        return contains;
    }

    /** true if the lens fits the camera (same or compatible mount); true if unknown. */
    public boolean fits(Lens lens, Camera camera) {
        if (camera == null || camera.mount() == null || lens.mounts().isEmpty()) {
            return true;
        }
        Set<String> ok = new HashSet<>();
        ok.add(camera.mount());
        ok.addAll(compat.getOrDefault(camera.mount(), Set.of()));
        for (String m : lens.mounts()) {
            if (ok.contains(m)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The calibrated lens that matches the EXIF lens name best, or null.
     * Focal range and largest aperture in the names must be the same (like
     * lensfun), the words of the names decide between the remaining ones.
     *
     * @param camera the camera (null = unknown): only lenses for its mount
     * @param lensMake EXIF lens maker (may be null)
     * @param lensModel EXIF lens model
     */
    public Lens findLens(Camera camera, String lensMake, String lensModel) {
        if (lensModel == null || lensModel.isBlank()) {
            return null;
        }
        String full = (lensMake == null ? "" : lensMake + " ") + lensModel;
        float[] spec = spec(full);
        List<String> exif = tokens(full);
        Lens best = null;
        double bestScore = spec == null ? 0.55 : 0.2;
        for (Lens l : lenses) {
            if (!l.rectilinear() || !l.hasCalibration() || !fits(l, camera)) {
                continue;
            }
            if (spec != null) {
                float[] ls = spec(l.model());
                if (ls == null || Math.abs(ls[0] - spec[0]) > 0.5 || Math.abs(ls[1] - spec[1]) > 0.5
                        || (ls[2] > 0 && spec[2] > 0 && Math.abs(ls[2] - spec[2]) > 0.05)) {
                    continue;
                }
            }
            List<String> maker = tokens(l.maker());
            double s = score(tokens(l.model()), exif, maker);
            if (exif.containsAll(maker) || (camera != null && l.maker().equalsIgnoreCase(camera.maker()))) {
                s += 0.1;
            }
            if (s > bestScore) {
                bestScore = s;
                best = l;
            }
        }
        return best;
    }

    private static final java.util.regex.Pattern FOCAL = java.util.regex.Pattern.compile(
            "(\\d+(?:\\.\\d+)?)(?:\\s*-\\s*(\\d+(?:\\.\\d+)?))?\\s*mm");
    private static final java.util.regex.Pattern APERTURE = java.util.regex.Pattern.compile(
            "(?:f\\s*/?|1:)\\s*(\\d+(?:\\.\\d+)?)");

    /** {shortest focal, longest focal, largest aperture (0 = unknown)} of a lens name, null if no focal. */
    static float[] spec(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        java.util.regex.Matcher m = FOCAL.matcher(n);
        if (!m.find()) {
            return null;
        }
        float f1 = Float.parseFloat(m.group(1));
        float f2 = m.group(2) == null ? f1 : Float.parseFloat(m.group(2));
        java.util.regex.Matcher a = APERTURE.matcher(n);
        float ap = a.find(m.end()) || a.find(0) ? Float.parseFloat(a.group(1)) : 0;
        return new float[]{f1, f2, ap};
    }

    /** All calibrated rectilinear lenses, the ones fitting the camera first. */
    public List<Lens> choices(Camera camera) {
        List<Lens> fit = new ArrayList<>();
        List<Lens> rest = new ArrayList<>();
        for (Lens l : lenses) {
            if (l.rectilinear() && l.hasCalibration()) {
                (fits(l, camera) ? fit : rest).add(l);
            }
        }
        fit.addAll(rest);
        return fit;
    }

    /**
     * Share of the words of the database name found in the EXIF name (and
     * the other way round).
     */
    private static double score(List<String> db, List<String> exif, List<String> maker) {
        List<String> words = new ArrayList<>(db);
        words.removeAll(maker);             // "Canon EF ..." against "EF ..."
        if (words.isEmpty()) {
            return 0;
        }
        int found = 0;
        for (String w : words) {
            if (exif.contains(w)) {
                found++;
            }
        }
        List<String> rest = new ArrayList<>(exif);
        rest.removeAll(maker);
        return 0.75 * found / words.size() + 0.25 * found / Math.max(1, rest.size());
    }

    /** Lower case words; letters and digits split ("EF-S10-22mm F3.5" -> ef s 10 22 mm f 3.5). */
    static List<String> tokens(String s) {
        String t = s.toLowerCase(Locale.ROOT)
                .replaceAll("(?<=[a-z])(?=[0-9])|(?<=[0-9])(?=[a-z])", " ")
                .replaceAll("[^a-z0-9.]+", " ")
                .replaceAll("(?<![0-9])\\.|\\.(?![0-9])", " ");
        List<String> list = new ArrayList<>();
        for (String w : t.trim().split(" +")) {
            if (w.isEmpty() || w.equals(".")) {
                continue;
            }
            // 3.50 = 3.5, 2.0 = 2
            if (w.matches("[0-9]+\\.[0-9]+")) {
                w = w.replaceAll("0+$", "").replaceAll("\\.$", "");
            }
            list.add(w);
        }
        return list;
    }

    // ------------------------------------------------------------------
    // calibration for one shot
    // ------------------------------------------------------------------
    /**
     * The calibration of the lens at the focal length and f-number,
     * interpolated between the calibrated values (distance: the farthest
     * calibrated, like a landscape shot).
     *
     * @param focal focal length in mm, 0 = unknown (smallest calibrated)
     * @param aperture f-number, 0 = unknown (widest calibrated)
     * @param imageCrop crop factor of the camera, 0 = unknown (the lens's)
     */
    public LensProfile resolve(Lens lens, float focal, float aperture, float imageCrop) {
        if (focal <= 0) {
            focal = !lens.distortion().isEmpty() ? lens.distortion().get(0).focal()
                    : !lens.tca().isEmpty() ? lens.tca().get(0).focal()
                    : !lens.vignetting().isEmpty() ? lens.vignetting().get(0).focal() : 50;
        }
        int distModel = 0;
        float[] dist = new float[3];
        float realFocal = focal;
        if (!lens.distortion().isEmpty()) {
            Distortion[] n = neighbours(lens.distortion(), Distortion::focal, focal);
            double t = weight(n[0].focal(), n[1].focal(), focal);
            if (n[0].model() != n[1].model()) {
                n[1] = n[0];
                t = 0;
            }
            distModel = n[0].model();
            for (int i = 0; i < 3; i++) {
                dist[i] = (float) lerp(n[0].terms()[i], n[1].terms()[i], t);
            }
            realFocal = (float) lerp(n[0].realFocal(), n[1].realFocal(), t);
        }
        int tcaModel = 0;
        float[] tca = new float[6];
        if (!lens.tca().isEmpty()) {
            Tca[] n = neighbours(lens.tca(), Tca::focal, focal);
            double t = weight(n[0].focal(), n[1].focal(), focal);
            if (n[0].model() != n[1].model()) {
                n[1] = n[0];
                t = 0;
            }
            tcaModel = n[0].model();
            for (int i = 0; i < 6; i++) {
                tca[i] = (float) lerp(n[0].terms()[i], n[1].terms()[i], t);
            }
        }
        float[] vig = null;
        if (!lens.vignetting().isEmpty()) {
            vig = vignetting(lens.vignetting(), focal, aperture);
        }
        float crop = imageCrop > 0 ? imageCrop : lens.crop();
        return new LensProfile(lens.displayName(), focal, aperture, crop, lens.crop(), lens.aspect(),
                realFocal, lens.centerX(), lens.centerY(), distModel, dist, tcaModel, tca, vig);
    }

    private static float[] vignetting(List<Vignetting> all, float focal, float aperture) {
        List<Float> focals = new ArrayList<>();
        for (Vignetting v : all) {
            if (!focals.contains(v.focal())) {
                focals.add(v.focal());
            }
        }
        Collections.sort(focals);
        Float[] n = neighbours(focals, x -> x, focal);
        double t = weight(n[0], n[1], focal);
        float[] a = vignettingAt(all, n[0], aperture);
        float[] b = vignettingAt(all, n[1], aperture);
        return new float[]{(float) lerp(a[0], b[0], t), (float) lerp(a[1], b[1], t), (float) lerp(a[2], b[2], t)};
    }

    /** Coefficients at one calibrated focal length, interpolated over the f-number. */
    private static float[] vignettingAt(List<Vignetting> all, float focal, float aperture) {
        float far = 0;
        for (Vignetting v : all) {
            if (v.focal() == focal) {
                far = Math.max(far, v.distance());
            }
        }
        List<Vignetting> list = new ArrayList<>();
        for (Vignetting v : all) {
            if (v.focal() == focal && v.distance() == far) {
                list.add(v);
            }
        }
        list.sort(Comparator.comparingDouble(Vignetting::aperture));
        float ap = aperture > 0 ? aperture : list.get(0).aperture();
        Vignetting[] n = neighbours(list, Vignetting::aperture, ap);
        // vignetting changes with the light: interpolate over 1/N^2
        double t = n[0].aperture() == n[1].aperture() ? 0
                : (1 / (ap * ap) - 1 / (n[0].aperture() * n[0].aperture()))
                / (1 / (n[1].aperture() * n[1].aperture()) - 1 / (n[0].aperture() * n[0].aperture()));
        t = Math.max(0, Math.min(1, t));
        float[] k = new float[3];
        for (int i = 0; i < 3; i++) {
            k[i] = (float) lerp(n[0].k()[i], n[1].k()[i], t);
        }
        return k;
    }

    /** The entries left and right of x in a list sorted by key (both the same at the ends). */
    @SuppressWarnings("unchecked")
    private static <T> T[] neighbours(List<T> sorted, java.util.function.Function<T, Float> key, float x) {
        T lo = sorted.get(0);
        T hi = sorted.get(sorted.size() - 1);
        for (T e : sorted) {
            float k = key.apply(e);
            if (k <= x) {
                lo = e;
            }
            if (k >= x) {
                hi = e;
                break;
            }
        }
        if (key.apply(lo) > x) {
            hi = lo;
        }
        if (key.apply(hi) < x) {
            lo = hi;
        }
        T[] r = (T[]) java.lang.reflect.Array.newInstance(lo.getClass(), 2);
        r[0] = lo;
        r[1] = hi;
        return r;
    }

    private static double weight(double a, double b, double x) {
        return a == b ? 0 : Math.max(0, Math.min(1, (x - a) / (b - a)));
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** The lens with this name (LensProfile.name), or null. */
    public Lens byName(String name) {
        for (Lens l : lenses) {
            if (l.displayName().equals(name)) {
                return l;
            }
        }
        return null;
    }

    /** The lens whose name has this hash (LensProfile.nameHash), or null. */
    public Lens byHash(int hash) {
        for (Lens l : lenses) {
            if (l.displayName().hashCode() == hash) {
                return l;
            }
        }
        return null;
    }

    private static String squeeze(String s) {
        return s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
