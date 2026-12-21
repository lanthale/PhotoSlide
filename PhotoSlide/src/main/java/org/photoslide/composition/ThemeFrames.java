package org.photoslide.composition;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiFunction;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.QuadCurveTo;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.transform.Rotate;

/**
 * Frames for occasions (Easter, Christmas, birthday, ...): a coloured band
 * with motifs drawn along it, bigger ones in the corners. All JavaFX shapes,
 * sharp at every size; the random placement is the same each time.
 */
final class ThemeFrames {

    private ThemeFrames() {
    }

    /** A motif of size r (about its radius) centred on 0, 0; i counts the motifs of the frame. */
    private interface Motif extends BiFunction<Integer, Double, Node> {
    }

    /**
     * @param band colour of the band
     * @param line colour of the thin line at the inner edge
     * @param corner the motif of the corners
     * @param edge the motifs along the edges
     * @param tilt the edge motifs are turned randomly by up to this many degrees
     */
    private record Theme(Paint band, Color line, Motif corner, Motif edge, double tilt) {
    }

    static Node build(CollageFrame f, double w, double h, Insets in) {
        Theme t = theme(f, Math.min(w, h));
        if (t == null) {
            return null;
        }
        double b = in.getLeft();
        Group g = new Group();
        g.setMouseTransparent(true);
        Shape ring = Shape.subtract(new Rectangle(0, 0, w, h),
                new Rectangle(in.getLeft(), in.getTop(), w - in.getLeft() - in.getRight(), h - in.getTop() - in.getBottom()));
        ring.setFill(t.band());
        ring.setStroke(null);
        g.getChildren().add(ring);
        Rectangle inner = new Rectangle(in.getLeft(), in.getTop(), w - in.getLeft() - in.getRight(), h - in.getTop() - in.getBottom());
        inner.setFill(null);
        inner.setStroke(t.line());
        inner.setStrokeWidth(b * 0.05);
        g.getChildren().add(inner);

        Random rnd = new Random(f.name().hashCode() * 7919L);
        double r = b * 0.34;
        int i = 0;
        // along the edges, on the middle line of the band, leaving the corners free
        double c = b / 2;
        double step = b * 1.05;
        List<double[]> points = new ArrayList<>();
        // edge by edge, so that the motifs alternate along each of them
        for (double edgeY : new double[]{c, h - c}) {
            for (double x = b * 1.6; x <= w - b * 1.6; x += step) {
                points.add(new double[]{x, edgeY});
            }
        }
        for (double edgeX : new double[]{c, w - c}) {
            for (double y = b * 1.6; y <= h - b * 1.6; y += step) {
                points.add(new double[]{edgeX, y});
            }
        }
        for (double[] p : points) {
            double size = r * (0.85 + rnd.nextDouble() * 0.3);
            Node m = t.edge().apply(i++, size);
            place(m, p[0] + (rnd.nextDouble() - 0.5) * b * 0.12, p[1] + (rnd.nextDouble() - 0.5) * b * 0.12,
                    (rnd.nextDouble() * 2 - 1) * t.tilt());
            g.getChildren().add(m);
        }
        double[][] corners = {{c, c, -12}, {w - c, c, 12}, {c, h - c, 12}, {w - c, h - c, -12}};
        for (double[] p : corners) {
            Node m = t.corner().apply(i++, r * 1.45);
            place(m, p[0], p[1], p[2]);
            g.getChildren().add(m);
        }
        return g;
    }

    private static void place(Node m, double x, double y, double angle) {
        m.setLayoutX(x);
        m.setLayoutY(y);
        if (angle != 0) {
            m.getTransforms().add(new Rotate(angle, 0, 0));
        }
    }

    /** The colours and motifs of the occasion; null if the frame has no theme. */
    private static Theme theme(CollageFrame f, double s) {
        return switch (f) {
            case EASTER -> new Theme(vertical("#fff6cf", "#e9f5d0"), Color.web("#9cc46a"),
                    (i, r) -> group(egg(r, Color.web("#f6a5c0"), Color.WHITE), flower(r * 0.45, Color.web("#ffe066"), Color.web("#f08c00")), -r * 0.7, r * 0.75),
                    (i, r) -> i % 3 == 2 ? flower(r * 0.7, Color.WHITE, Color.web("#ffd43b"))
                    : egg(r, pick(i, "#a5d8ff", "#b2f2bb", "#d0bfff", "#ffc9c9", "#ffec99"), Color.WHITE), 18);
            case CHRISTMAS -> new Theme(vertical("#9b1c1c", "#6e1010"), Color.web("#e0b84f"),
                    (i, r) -> tree(r),
                    (i, r) -> switch (i % 4) {
                        case 0 -> star(r * 0.8, Color.web("#f2c94c"));
                        case 1 -> bauble(r * 0.7, pick(i, "#2f9e44", "#f2c94c", "#ffffff"));
                        case 2 -> snowflake(r * 0.75, Color.WHITE);
                        default -> star(r * 0.55, Color.WHITE);
                    }, 25);
            case BIRTHDAY -> new Theme(vertical("#e7f5ff", "#fff0f6"), Color.web("#74c0fc"),
                    (i, r) -> balloons(r),
                    (i, r) -> switch (i % 3) {
                        case 0 -> balloon(r * 0.85, pick(i, "#ff6b6b", "#4dabf7", "#ffd43b", "#69db7c", "#da77f2"));
                        case 1 -> gift(r * 0.7, pick(i, "#f783ac", "#4dabf7", "#ffa94d"), Color.WHITE);
                        default -> confetti(r, i);
                    }, 15);
            case NAME_DAY -> new Theme(vertical("#f1f8e9", "#e6f2d9"), Color.web("#8bc34a"),
                    (i, r) -> group(flower(r * 0.8, Color.web("#f48fb1"), Color.web("#ffeb3b")), leaf(r * 0.6, Color.web("#7cb342")), r * 0.6, r * 0.5),
                    (i, r) -> i % 2 == 0 ? flower(r * 0.75, pick(i, "#f48fb1", "#ce93d8", "#fff59d", "#90caf9"), Color.web("#ffb300"))
                    : leaf(r * 0.8, Color.web("#7cb342")), 35);
            case WEDDING -> new Theme(vertical("#fffdf7", "#f7efe1"), Color.web("#c9a227"),
                    (i, r) -> rings(r),
                    (i, r) -> i % 2 == 0 ? heart(r * 0.65, Color.web("#e8b4b8")) : star(r * 0.4, Color.web("#d4af37")), 15);
            case BIRTH_BOY -> new Theme(vertical("#e3f2fd", "#d0e8fb"), Color.web("#64b5f6"),
                    (i, r) -> group(moon(r, Color.web("#ffe082")), star(r * 0.35, Color.web("#ffe082")), r * 0.7, -r * 0.6),
                    (i, r) -> switch (i % 3) {
                        case 0 -> star(r * 0.6, Color.web("#ffe082"));
                        case 1 -> cloud(r * 0.8, Color.WHITE);
                        default -> star(r * 0.4, Color.web("#90caf9"));
                    }, 20);
            case BIRTH_GIRL -> new Theme(vertical("#fde7f0", "#f9d5e5"), Color.web("#f48fb1"),
                    (i, r) -> group(moon(r, Color.web("#ffe082")), heart(r * 0.4, Color.web("#f06292")), r * 0.7, -r * 0.6),
                    (i, r) -> switch (i % 3) {
                        case 0 -> heart(r * 0.55, Color.web("#f06292"));
                        case 1 -> cloud(r * 0.8, Color.WHITE);
                        default -> star(r * 0.45, Color.web("#ffe082"));
                    }, 20);
            case VALENTINE -> new Theme(vertical("#c2185b", "#ad1457"), Color.web("#f8bbd0"),
                    (i, r) -> group(heart(r, Color.web("#ff1744")), heart(r * 0.55, Color.WHITE), r * 0.45, r * 0.45),
                    (i, r) -> heart(r * 0.6, pick(i, "#ffffff", "#f8bbd0", "#ff5c8a")), 25);
            case MOTHERS_DAY -> new Theme(vertical("#fff0f3", "#ffe3ea"), Color.web("#f06595"),
                    (i, r) -> group(flower(r * 0.85, Color.web("#f783ac"), Color.web("#ffd43b")), heart(r * 0.45, Color.web("#e64980")), r * 0.65, r * 0.55),
                    (i, r) -> i % 2 == 0 ? flower(r * 0.65, pick(i, "#faa2c1", "#ffffff", "#d0bfff"), Color.web("#ffd43b"))
                    : heart(r * 0.5, Color.web("#e64980")), 25);
            case SUMMER -> new Theme(vertical("#fff3bf", "#ffe8a1"), Color.web("#4dabf7"),
                    (i, r) -> sun(r),
                    (i, r) -> switch (i % 3) {
                        case 0 -> starfish(r * 0.7, Color.web("#ff922b"));
                        case 1 -> wave(r * 0.8, Color.web("#339af0"));
                        default -> shell(r * 0.6, Color.web("#ffc9c9"));
                    }, 25);
            case AUTUMN -> new Theme(vertical("#f8ecd8", "#f1dfc1"), Color.web("#b5651d"),
                    (i, r) -> group(leaf(r, Color.web("#e8590c")), leaf(r * 0.8, Color.web("#f59f00")), -r * 0.3, r * 0.3),
                    (i, r) -> leaf(r * 0.75, pick(i, "#e8590c", "#f59f00", "#c92a2a", "#a0522d", "#fab005")), 60);
            case WINTER -> new Theme(vertical("#e7f5ff", "#d0ebff"), Color.web("#74c0fc"),
                    (i, r) -> snowflake(r, Color.web("#4dabf7")),
                    (i, r) -> snowflake(r * 0.6, pick(i, "#ffffff", "#a5d8ff", "#74c0fc")), 30);
            case NEW_YEAR -> new Theme(vertical("#141433", "#0b0b1f"), Color.web("#d4af37"),
                    (i, r) -> firework(r, i),
                    (i, r) -> i % 2 == 0 ? firework(r * 0.6, i) : star(r * 0.4, Color.web("#ffd43b")), 30);
            case HALLOWEEN -> new Theme(vertical("#2b1b3d", "#1a1026"), Color.web("#ff922b"),
                    (i, r) -> pumpkin(r),
                    (i, r) -> switch (i % 3) {
                        case 0 -> pumpkin(r * 0.6);
                        case 1 -> star(r * 0.4, Color.web("#ffd43b"));
                        default -> moon(r * 0.5, Color.web("#fff3bf"));
                    }, 20);
            case BAPTISM -> new Theme(vertical("#f4f9ff", "#e3eefa"), Color.web("#9ec5e8"),
                    (i, r) -> dove(r),
                    (i, r) -> switch (i % 3) {
                        case 0 -> drop(r * 0.55, Color.web("#74c0fc"));
                        case 1 -> cross(r * 0.5, Color.web("#d4af37"));
                        default -> star(r * 0.35, Color.web("#ffe082"));
                    }, 15);
            case COMMUNION -> new Theme(vertical("#fffdf5", "#f6eedb"), Color.web("#c9a227"),
                    (i, r) -> chalice(r),
                    (i, r) -> switch (i % 3) {
                        case 0 -> grapes(r * 0.7);
                        case 1 -> wheat(r * 0.85);
                        default -> cross(r * 0.45, Color.web("#d4af37"));
                    }, 15);
            case CONFIRMATION -> new Theme(vertical("#b71c1c", "#8e1515"), Color.web("#ffd54f"),
                    (i, r) -> group(dove(r), flame(r * 0.35), 0, -r * 0.8),
                    (i, r) -> i % 2 == 0 ? flame(r * 0.6) : cross(r * 0.45, Color.WHITE), 15);
            case SCHOOL_START -> new Theme(vertical("#fff9db", "#e7f5ff"), Color.web("#4dabf7"),
                    (i, r) -> schoolCone(r),
                    (i, r) -> switch (i % 4) {
                        case 0 -> pencil(r * 0.85, pick(i, "#fa5252", "#4dabf7", "#40c057", "#fab005"));
                        case 1 -> apple(r * 0.55);
                        case 2 -> letter(r * 0.9, "ABC123".substring(i / 4 % 6, i / 4 % 6 + 1), pick(i, "#e64980", "#1c7ed6", "#2b8a3e", "#f08c00"));
                        default -> star(r * 0.4, Color.web("#fcc419"));
                    }, 25);
            case JUBILEE -> new Theme(vertical("#1c2a48", "#111a30"), Color.web("#d4af37"),
                    (i, r) -> rosette(r),
                    (i, r) -> i % 2 == 0 ? star(r * 0.45, Color.web("#f2c94c")) : sprig(r * 0.75, Color.web("#d4af37")), 20);
            default -> null;
        };
    }

    // ------------------------------------------------------------------ motifs

    private static Color pick(int i, String... colors) {
        return Color.web(colors[Math.floorMod(i * 7 + i / 3, colors.length)]);
    }

    private static Paint vertical(String top, String bottom) {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, new Stop(0, Color.web(top)), new Stop(1, Color.web(bottom)));
    }

    /** Two motifs, the second moved by dx, dy. */
    private static Node group(Node a, Node b, double dx, double dy) {
        b.setLayoutX(dx);
        b.setLayoutY(dy);
        return new Group(a, b);
    }

    private static Node egg(double r, Color c, Color stripe) {
        Ellipse e = new Ellipse(0, 0, r * 0.7, r * 0.95);
        e.setFill(c);
        Shape s1 = Shape.intersect(new Ellipse(0, 0, r * 0.7, r * 0.95), zigzag(r, -r * 0.2));
        s1.setFill(stripe);
        Shape s2 = Shape.intersect(new Ellipse(0, 0, r * 0.7, r * 0.95), new Rectangle(-r, r * 0.25, 2 * r, r * 0.12));
        s2.setFill(stripe);
        Circle d1 = new Circle(-r * 0.25, -r * 0.55, r * 0.07, stripe);
        Circle d2 = new Circle(r * 0.22, -r * 0.6, r * 0.07, stripe);
        e.setStroke(c.darker());
        e.setStrokeWidth(r * 0.04);
        return new Group(e, s1, s2, d1, d2);
    }

    private static Polygon zigzag(double r, double y) {
        Polygon p = new Polygon();
        int n = 6;
        for (int k = 0; k <= n; k++) {
            p.getPoints().addAll(-r + k * 2 * r / n, y + (k % 2 == 0 ? 0 : r * 0.14));
        }
        for (int k = n; k >= 0; k--) {
            p.getPoints().addAll(-r + k * 2 * r / n, y + r * 0.12 + (k % 2 == 0 ? 0 : r * 0.14));
        }
        return p;
    }

    private static Node star(double r, Color c) {
        Polygon p = new Polygon();
        for (int k = 0; k < 10; k++) {
            double a = Math.toRadians(-90 + k * 36);
            double rr = k % 2 == 0 ? r : r * 0.42;
            p.getPoints().addAll(Math.cos(a) * rr, Math.sin(a) * rr);
        }
        p.setFill(c);
        p.setStroke(c.deriveColor(0, 1, 0.8, 1));
        p.setStrokeWidth(r * 0.04);
        return p;
    }

    private static Node heart(double r, Color c) {
        SVGPath p = new SVGPath();
        p.setContent("M0,0.85 C-0.15,0.7 -1,0.15 -1,-0.35 C-1,-0.8 -0.55,-1.05 0,-0.55 C0.55,-1.05 1,-0.8 1,-0.35 C1,0.15 0.15,0.7 0,0.85 Z");
        p.setFill(c);
        p.setScaleX(r);
        p.setScaleY(r);
        // SVGPath scales around its centre: the shape is centred on 0, 0 already
        return new Group(p);
    }

    private static Node flower(double r, Color petal, Color centre) {
        Group g = new Group();
        for (int k = 0; k < 5; k++) {
            double a = Math.toRadians(k * 72 - 90);
            Circle c = new Circle(Math.cos(a) * r * 0.55, Math.sin(a) * r * 0.55, r * 0.45, petal);
            c.setStroke(petal.deriveColor(0, 1, 0.85, 1));
            c.setStrokeWidth(r * 0.04);
            g.getChildren().add(c);
        }
        g.getChildren().add(new Circle(0, 0, r * 0.32, centre));
        return g;
    }

    private static Node leaf(double r, Color c) {
        SVGPath p = new SVGPath();
        p.setContent("M0,-1 C0.65,-0.55 0.65,0.45 0,1 C-0.65,0.45 -0.65,-0.55 0,-1 Z");
        p.setFill(c);
        p.setScaleX(r);
        p.setScaleY(r);
        Line vein = new Line(0, -r * 0.8, 0, r * 1.15);
        vein.setStroke(c.darker());
        vein.setStrokeWidth(r * 0.06);
        return new Group(p, vein);
    }

    private static Node snowflake(double r, Color c) {
        Group g = new Group();
        for (int k = 0; k < 3; k++) {
            Group arm = new Group();
            Line l = new Line(-r, 0, r, 0);
            arm.getChildren().add(l);
            for (int sgn : new int[]{-1, 1}) {
                arm.getChildren().add(new Line(sgn * r * 0.55, 0, sgn * r * 0.8, -r * 0.2));
                arm.getChildren().add(new Line(sgn * r * 0.55, 0, sgn * r * 0.8, r * 0.2));
            }
            arm.getChildren().forEach(n -> {
                ((Line) n).setStroke(c);
                ((Line) n).setStrokeWidth(r * 0.1);
                ((Line) n).setStrokeLineCap(StrokeLineCap.ROUND);
            });
            arm.getTransforms().add(new Rotate(k * 60, 0, 0));
            g.getChildren().add(arm);
        }
        return g;
    }

    private static Node bauble(double r, Color c) {
        Circle ball = new Circle(0, r * 0.1, r * 0.8);
        ball.setFill(new RadialGradient(0, 0, 0.35, 0.3, 0.8, true, CycleMethod.NO_CYCLE,
                new Stop(0, c.interpolate(Color.WHITE, 0.6)), new Stop(1, c)));
        Rectangle cap = new Rectangle(-r * 0.22, -r * 0.85, r * 0.44, r * 0.2);
        cap.setFill(Color.web("#d4af37"));
        return new Group(ball, cap);
    }

    private static Node tree(double r) {
        Group g = new Group();
        Color green = Color.web("#2b8a3e");
        for (int k = 0; k < 3; k++) {
            double top = -r + k * r * 0.5;
            double half = r * (0.45 + k * 0.2);
            Polygon p = new Polygon(0, top, -half, top + r * 0.75, half, top + r * 0.75);
            p.setFill(green.deriveColor(0, 1, 1 - k * 0.08, 1));
            g.getChildren().add(p);
        }
        Rectangle trunk = new Rectangle(-r * 0.12, r * 0.75, r * 0.24, r * 0.3);
        trunk.setFill(Color.web("#7a4b2a"));
        g.getChildren().add(0, trunk);
        Node star = star(r * 0.25, Color.web("#f2c94c"));
        star.setLayoutY(-r);
        g.getChildren().add(star);
        g.getChildren().add(new Circle(-r * 0.2, -r * 0.1, r * 0.08, Color.web("#ff6b6b")));
        g.getChildren().add(new Circle(r * 0.25, r * 0.35, r * 0.08, Color.web("#f2c94c")));
        g.getChildren().add(new Circle(-r * 0.3, r * 0.5, r * 0.08, Color.WHITE));
        return g;
    }

    private static Node balloon(double r, Color c) {
        Ellipse e = new Ellipse(0, -r * 0.2, r * 0.65, r * 0.8);
        e.setFill(new RadialGradient(0, 0, 0.35, 0.3, 0.8, true, CycleMethod.NO_CYCLE,
                new Stop(0, c.interpolate(Color.WHITE, 0.5)), new Stop(1, c)));
        Polygon knot = new Polygon(0, r * 0.58, -r * 0.1, r * 0.72, r * 0.1, r * 0.72);
        knot.setFill(c.darker());
        javafx.scene.shape.Path string = new javafx.scene.shape.Path(new javafx.scene.shape.MoveTo(0, r * 0.72),
                new QuadCurveTo(r * 0.25, r * 0.95, 0, r * 1.2));
        string.setStroke(Color.web("#666666"));
        string.setStrokeWidth(r * 0.04);
        return new Group(string, e, knot);
    }

    private static Node balloons(double r) {
        Node a = balloon(r * 0.75, Color.web("#ff6b6b"));
        Node b = balloon(r * 0.75, Color.web("#4dabf7"));
        Node c = balloon(r * 0.75, Color.web("#ffd43b"));
        b.setLayoutX(-r * 0.55);
        b.setLayoutY(r * 0.15);
        c.setLayoutX(r * 0.55);
        c.setLayoutY(r * 0.15);
        return new Group(b, c, a);
    }

    private static Node gift(double r, Color box, Color ribbon) {
        Rectangle b = new Rectangle(-r * 0.7, -r * 0.45, r * 1.4, r * 1.1);
        b.setFill(box);
        Rectangle v = new Rectangle(-r * 0.12, -r * 0.45, r * 0.24, r * 1.1);
        v.setFill(ribbon);
        Rectangle hz = new Rectangle(-r * 0.7, -r * 0.02, r * 1.4, r * 0.2);
        hz.setFill(ribbon);
        Ellipse l = new Ellipse(-r * 0.25, -r * 0.6, r * 0.25, r * 0.15);
        Ellipse rr = new Ellipse(r * 0.25, -r * 0.6, r * 0.25, r * 0.15);
        l.setFill(null);
        rr.setFill(null);
        l.setStroke(ribbon);
        rr.setStroke(ribbon);
        l.setStrokeWidth(r * 0.1);
        rr.setStrokeWidth(r * 0.1);
        return new Group(b, v, hz, l, rr);
    }

    private static Node confetti(double r, int seed) {
        Random rnd = new Random(seed * 31L);
        Group g = new Group();
        String[] colors = {"#ff6b6b", "#4dabf7", "#ffd43b", "#69db7c", "#da77f2", "#ffa94d"};
        for (int k = 0; k < 7; k++) {
            Rectangle c = new Rectangle(-r * 0.09, -r * 0.04, r * 0.18, r * 0.08);
            c.setFill(Color.web(colors[rnd.nextInt(colors.length)]));
            c.setLayoutX((rnd.nextDouble() - 0.5) * r * 1.6);
            c.setLayoutY((rnd.nextDouble() - 0.5) * r * 1.6);
            c.setRotate(rnd.nextDouble() * 180);
            g.getChildren().add(c);
        }
        return g;
    }

    private static Node rings(double r) {
        Group g = new Group();
        for (double dx : new double[]{-r * 0.3, r * 0.3}) {
            Circle c = new Circle(dx, 0, r * 0.5);
            c.setFill(null);
            c.setStroke(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web("#f5e08a")), new Stop(0.5, Color.web("#c9a227")), new Stop(1, Color.web("#f5e08a"))));
            c.setStrokeWidth(r * 0.14);
            g.getChildren().add(c);
        }
        Node d = star(r * 0.16, Color.WHITE);
        d.setLayoutX(-r * 0.3);
        d.setLayoutY(-r * 0.5);
        g.getChildren().add(d);
        return g;
    }

    private static Node moon(double r, Color c) {
        Shape m = Shape.subtract(new Circle(0, 0, r * 0.75), new Circle(r * 0.35, -r * 0.2, r * 0.65));
        m.setFill(c);
        return m;
    }

    private static Node cloud(double r, Color c) {
        Shape s = Shape.union(Shape.union(new Circle(-r * 0.4, 0, r * 0.4), new Circle(0, -r * 0.2, r * 0.5)),
                Shape.union(new Circle(r * 0.45, 0, r * 0.38), new Rectangle(-r * 0.4, -r * 0.05, r * 0.85, r * 0.42)));
        s.setFill(c);
        s.setStroke(c.deriveColor(0, 1, 0.85, 1));
        s.setStrokeWidth(r * 0.04);
        return s;
    }

    private static Node sun(double r) {
        Group g = new Group();
        for (int k = 0; k < 12; k++) {
            Polygon ray = new Polygon(-r * 0.1, -r * 0.6, r * 0.1, -r * 0.6, 0, -r * 1.0);
            ray.setFill(Color.web("#fab005"));
            ray.getTransforms().add(new Rotate(k * 30, 0, 0));
            g.getChildren().add(ray);
        }
        Circle c = new Circle(0, 0, r * 0.55);
        c.setFill(new RadialGradient(0, 0, 0.4, 0.4, 0.7, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#fff3bf")), new Stop(1, Color.web("#fcc419"))));
        g.getChildren().add(c);
        return g;
    }

    private static Node starfish(double r, Color c) {
        Polygon p = new Polygon();
        for (int k = 0; k < 10; k++) {
            double a = Math.toRadians(-90 + k * 36);
            double rr = k % 2 == 0 ? r : r * 0.5;
            p.getPoints().addAll(Math.cos(a) * rr, Math.sin(a) * rr);
        }
        p.setFill(c);
        p.setStroke(c.darker());
        p.setStrokeWidth(r * 0.05);
        p.setStrokeLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        return p;
    }

    private static Node wave(double r, Color c) {
        javafx.scene.shape.Path p = new javafx.scene.shape.Path(new javafx.scene.shape.MoveTo(-r, 0),
                new QuadCurveTo(-r * 0.5, -r * 0.5, 0, 0), new QuadCurveTo(r * 0.5, r * 0.5, r, 0));
        p.setStroke(c);
        p.setStrokeWidth(r * 0.16);
        p.setStrokeLineCap(StrokeLineCap.ROUND);
        p.setFill(null);
        return p;
    }

    private static Node shell(double r, Color c) {
        Group g = new Group();
        Shape fan = Shape.intersect(new Circle(0, r * 0.4, r), new Rectangle(-r, -r * 0.6, 2 * r, r));
        fan.setFill(c);
        fan.setStroke(c.darker());
        fan.setStrokeWidth(r * 0.05);
        g.getChildren().add(fan);
        for (int k = -2; k <= 2; k++) {
            double a = Math.toRadians(-90 + k * 25);
            Line l = new Line(0, r * 0.4, Math.cos(a) * r * 0.95, r * 0.4 + Math.sin(a) * r * 0.95);
            l.setStroke(c.darker());
            l.setStrokeWidth(r * 0.05);
            g.getChildren().add(l);
        }
        return g;
    }

    private static Node firework(double r, int seed) {
        Group g = new Group();
        String[] colors = {"#ffd43b", "#ff6b6b", "#74c0fc", "#b197fc", "#69db7c"};
        Color c = Color.web(colors[Math.floorMod(seed, colors.length)]);
        for (int k = 0; k < 12; k++) {
            double a = Math.toRadians(k * 30);
            Line l = new Line(Math.cos(a) * r * 0.25, Math.sin(a) * r * 0.25, Math.cos(a) * r, Math.sin(a) * r);
            l.setStroke(c);
            l.setStrokeWidth(r * 0.07);
            l.setStrokeLineCap(StrokeLineCap.ROUND);
            g.getChildren().add(l);
            g.getChildren().add(new Circle(Math.cos(a) * r * 1.1, Math.sin(a) * r * 1.1, r * 0.06, Color.WHITE));
        }
        return g;
    }

    private static Node pumpkin(double r) {
        Group g = new Group();
        Color o = Color.web("#fd7e14");
        for (double dx : new double[]{-r * 0.45, r * 0.45, 0}) {
            Ellipse e = new Ellipse(dx, 0, r * 0.5, r * 0.7);
            e.setFill(o);
            e.setStroke(Color.web("#d9480f"));
            e.setStrokeWidth(r * 0.05);
            g.getChildren().add(e);
        }
        Rectangle stem = new Rectangle(-r * 0.08, -r * 0.9, r * 0.16, r * 0.25);
        stem.setFill(Color.web("#2b8a3e"));
        g.getChildren().add(stem);
        Polygon eye1 = new Polygon(-r * 0.35, -r * 0.1, -r * 0.15, -r * 0.1, -r * 0.25, -r * 0.3);
        Polygon eye2 = new Polygon(r * 0.15, -r * 0.1, r * 0.35, -r * 0.1, r * 0.25, -r * 0.3);
        Polygon mouth = new Polygon(-r * 0.4, r * 0.15, r * 0.4, r * 0.15, r * 0.25, r * 0.35, 0, r * 0.25, -r * 0.25, r * 0.35);
        for (Polygon p : new Polygon[]{eye1, eye2, mouth}) {
            p.setFill(Color.web("#2b1b3d"));
        }
        g.getChildren().addAll(eye1, eye2, mouth);
        return g;
    }

    // ------------------------------------------------- motifs of the later occasions

    /** A shape drawn in units around 0, 0 and scaled by r (stroke widths too). */
    private static <T extends Node> T unit(T n, double r) {
        n.getTransforms().add(new javafx.scene.transform.Scale(r, r, 0, 0));
        return n;
    }

    private static Node dove(double r) {
        Shape body = Shape.union(new Ellipse(0, 0.15, 0.55, 0.28), new Circle(0.5, -0.12, 0.2));
        body = Shape.union(body, new Polygon(-0.45, 0.1, -1.0, -0.15, -0.95, 0.35, -0.4, 0.3));
        body.setFill(Color.WHITE);
        body.setStroke(Color.web("#9aa5b1"));
        body.setStrokeWidth(0.04);
        SVGPath wing = new SVGPath();
        wing.setContent("M-0.2,0.05 C-0.3,-0.5 0.05,-0.95 0.35,-0.95 C0.25,-0.6 0.3,-0.25 0.2,0.1 Z");
        wing.setFill(Color.web("#f8f9fa"));
        wing.setStroke(Color.web("#9aa5b1"));
        wing.setStrokeWidth(0.04);
        Polygon beak = new Polygon(0.68, -0.15, 0.85, -0.08, 0.68, -0.03);
        beak.setFill(Color.web("#f59f00"));
        Circle eye = new Circle(0.55, -0.17, 0.035, Color.web("#343a40"));
        // an olive twig in the beak
        Line twig = new Line(0.78, -0.08, 1.0, 0.1);
        twig.setStroke(Color.web("#5c940d"));
        twig.setStrokeWidth(0.04);
        Ellipse leaf = new Ellipse(0.95, 0.02, 0.09, 0.04);
        leaf.setFill(Color.web("#82c91e"));
        leaf.setRotate(30);
        return unit(new Group(body, wing, beak, eye, twig, leaf), r);
    }

    private static Node cross(double r, Color c) {
        Shape s = Shape.union(new Rectangle(-0.13, -0.9, 0.26, 1.8), new Rectangle(-0.55, -0.5, 1.1, 0.26));
        s.setFill(c);
        s.setStroke(c.deriveColor(0, 1, 0.8, 1));
        s.setStrokeWidth(0.04);
        return unit(s, r);
    }

    private static Node drop(double r, Color c) {
        SVGPath p = new SVGPath();
        p.setContent("M0,-1 C0.45,-0.35 0.7,0 0.7,0.3 C0.7,0.7 0.35,0.95 0,0.95 C-0.35,0.95 -0.7,0.7 -0.7,0.3 C-0.7,0 -0.45,-0.35 0,-1 Z");
        p.setFill(new RadialGradient(0, 0, 0.35, 0.6, 0.7, true, CycleMethod.NO_CYCLE,
                new Stop(0, c.interpolate(Color.WHITE, 0.7)), new Stop(1, c)));
        return unit(p, r);
    }

    private static Node chalice(double r) {
        Paint gold = new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#b8860b")), new Stop(0.45, Color.web("#f5e08a")), new Stop(1, Color.web("#b8860b")));
        SVGPath cup = new SVGPath();
        cup.setContent("M-0.5,-0.35 L0.5,-0.35 C0.5,0.05 0.25,0.25 0.08,0.3 L0.08,0.7 L0.4,0.9 L-0.4,0.9 L-0.08,0.7 L-0.08,0.3 C-0.25,0.25 -0.5,0.05 -0.5,-0.35 Z");
        cup.setFill(gold);
        cup.setStroke(Color.web("#8a6d1d"));
        cup.setStrokeWidth(0.03);
        Circle host = new Circle(0, -0.6, 0.32, Color.WHITE);
        host.setStroke(Color.web("#e9dcb5"));
        host.setStrokeWidth(0.03);
        Shape c = Shape.union(new Rectangle(-0.03, -0.78, 0.06, 0.36), new Rectangle(-0.13, -0.68, 0.26, 0.06));
        c.setFill(Color.web("#c9a227"));
        return unit(new Group(cup, host, c), r);
    }

    private static Node grapes(double r) {
        Group g = new Group();
        double[][] p = {{-0.4, -0.35}, {0, -0.35}, {0.4, -0.35}, {-0.2, 0}, {0.2, 0}, {0, 0.35}};
        for (double[] q : p) {
            Circle c = new Circle(q[0], q[1], 0.24);
            c.setFill(new RadialGradient(0, 0, 0.35, 0.3, 0.7, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web("#b197fc")), new Stop(1, Color.web("#5f3dc4"))));
            g.getChildren().add(c);
        }
        Line stem = new Line(0, -0.55, 0.15, -0.85);
        stem.setStroke(Color.web("#7a4b2a"));
        stem.setStrokeWidth(0.07);
        Ellipse leaf = new Ellipse(0.35, -0.75, 0.25, 0.13);
        leaf.setFill(Color.web("#74b816"));
        leaf.setRotate(-20);
        g.getChildren().addAll(stem, leaf);
        return unit(g, r);
    }

    private static Node wheat(double r) {
        Group g = new Group();
        Line stem = new Line(0, -0.6, 0, 1.0);
        stem.setStroke(Color.web("#c99a2e"));
        stem.setStrokeWidth(0.06);
        g.getChildren().add(stem);
        for (int k = 0; k < 4; k++) {
            double y = -0.75 + k * 0.28;
            for (int sgn : new int[]{-1, 1}) {
                Ellipse e = new Ellipse(sgn * 0.13, y, 0.11, 0.2);
                e.setRotate(sgn * 25);
                e.setFill(Color.web("#e8b84a"));
                e.setStroke(Color.web("#b8860b"));
                e.setStrokeWidth(0.02);
                g.getChildren().add(e);
            }
        }
        Ellipse top = new Ellipse(0, -0.95, 0.1, 0.18);
        top.setFill(Color.web("#e8b84a"));
        g.getChildren().add(top);
        return unit(g, r);
    }

    private static Node flame(double r) {
        SVGPath outer = new SVGPath();
        outer.setContent("M0,-1 C0.5,-0.45 0.7,0 0.55,0.45 C0.4,0.85 -0.4,0.85 -0.55,0.45 C-0.7,0 -0.3,-0.3 0,-1 Z");
        outer.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#ff922b")), new Stop(1, Color.web("#e03131"))));
        SVGPath inner = new SVGPath();
        inner.setContent("M0,-0.3 C0.25,0 0.35,0.25 0.25,0.5 C0.15,0.72 -0.15,0.72 -0.25,0.5 C-0.35,0.25 -0.15,0.05 0,-0.3 Z");
        inner.setFill(Color.web("#ffe066"));
        return unit(new Group(outer, inner), r);
    }

    /** A school cone (Schultüte) with crepe paper and a bow. */
    private static Node schoolCone(double r) {
        Polygon cone = new Polygon(-0.5, -0.45, 0.5, -0.45, 0, 1.0);
        cone.setFill(Color.web("#4dabf7"));
        cone.setStroke(Color.web("#1c7ed6"));
        cone.setStrokeWidth(0.03);
        Group g = new Group(cone);
        String[] colors = {"#ffd43b", "#ff6b6b"};
        for (int k = 0; k < 3; k++) {
            double y = -0.2 + k * 0.32;
            double half = 0.5 * (1.0 - y) / 1.45;
            Shape band = Shape.intersect(new Polygon(-0.5, -0.45, 0.5, -0.45, 0, 1.0), new Rectangle(-0.6, y, 1.2, 0.1));
            band.setFill(Color.web(colors[k % 2]));
            g.getChildren().add(band);
            if (half < 0) {
                break;
            }
        }
        // crepe paper on top
        Polygon paper = new Polygon(-0.48, -0.45, -0.4, -0.85, -0.25, -0.7, -0.1, -0.92, 0.05, -0.72, 0.2, -0.9, 0.35, -0.72, 0.45, -0.85, 0.48, -0.45);
        paper.setFill(Color.web("#69db7c"));
        Rectangle tie = new Rectangle(-0.45, -0.52, 0.9, 0.08);
        tie.setFill(Color.web("#e64980"));
        Ellipse b1 = new Ellipse(-0.14, -0.6, 0.14, 0.08);
        Ellipse b2 = new Ellipse(0.14, -0.6, 0.14, 0.08);
        b1.setFill(Color.web("#e64980"));
        b2.setFill(Color.web("#e64980"));
        g.getChildren().addAll(paper, tie, b1, b2);
        return unit(g, r);
    }

    private static Node pencil(double r, Color c) {
        Rectangle body = new Rectangle(-0.75, -0.13, 1.15, 0.26);
        body.setFill(c);
        Rectangle eraser = new Rectangle(-0.95, -0.13, 0.2, 0.26);
        eraser.setFill(Color.web("#faa2c1"));
        Polygon wood = new Polygon(0.4, -0.13, 0.4, 0.13, 0.75, 0);
        wood.setFill(Color.web("#f4d6a0"));
        Polygon lead = new Polygon(0.62, -0.045, 0.62, 0.045, 0.75, 0);
        lead.setFill(Color.web("#343a40"));
        Group g = new Group(body, eraser, wood, lead);
        g.getTransforms().add(new Rotate(-40, 0, 0));
        return unit(new Group(g), r);
    }

    private static Node apple(double r) {
        Shape a = Shape.union(new Circle(-0.3, 0.1, 0.55), new Circle(0.3, 0.1, 0.55));
        a.setFill(new RadialGradient(0, 0, 0.35, 0.3, 0.8, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#ff8787")), new Stop(1, Color.web("#c92a2a"))));
        Line stem = new Line(0, -0.4, 0.08, -0.75);
        stem.setStroke(Color.web("#7a4b2a"));
        stem.setStrokeWidth(0.09);
        Ellipse leaf = new Ellipse(0.3, -0.65, 0.22, 0.1);
        leaf.setRotate(-25);
        leaf.setFill(Color.web("#74b816"));
        return unit(new Group(a, stem, leaf), r);
    }

    private static Node letter(double r, String s, Color c) {
        javafx.scene.text.Text t = new javafx.scene.text.Text(s);
        t.setFont(javafx.scene.text.Font.font("Arial Rounded MT Bold", javafx.scene.text.FontWeight.BOLD, r * 1.4));
        t.setFill(c);
        t.setTextOrigin(javafx.geometry.VPos.CENTER);
        t.setX(-t.getLayoutBounds().getWidth() / 2);
        return t;
    }

    /** A medal rosette with two ribbons. */
    private static Node rosette(double r) {
        Polygon rib1 = new Polygon(-0.35, 0.2, -0.05, 0.3, -0.25, 1.0, -0.4, 0.82, -0.55, 0.95);
        Polygon rib2 = new Polygon(0.35, 0.2, 0.05, 0.3, 0.25, 1.0, 0.4, 0.82, 0.55, 0.95);
        rib1.setFill(Color.web("#c92a2a"));
        rib2.setFill(Color.web("#c92a2a"));
        Polygon scallop = new Polygon();
        for (int k = 0; k < 32; k++) {
            double a = Math.toRadians(k * 360.0 / 32);
            double rr = k % 2 == 0 ? 0.72 : 0.62;
            scallop.getPoints().addAll(Math.cos(a) * rr, Math.sin(a) * rr - 0.1);
        }
        scallop.setFill(Color.web("#d4af37"));
        Circle inner = new Circle(0, -0.1, 0.48);
        inner.setFill(new RadialGradient(0, 0, 0.4, 0.35, 0.7, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#fff3bf")), new Stop(1, Color.web("#d4a017"))));
        inner.setStroke(Color.web("#a67c00"));
        inner.setStrokeWidth(0.03);
        Node star = star(0.28, Color.web("#fffbe6"));
        star.setLayoutY(-0.1);
        return unit(new Group(rib1, rib2, scallop, inner, star), r);
    }

    /** A small laurel sprig. */
    private static Node sprig(double r, Color c) {
        Group g = new Group();
        javafx.scene.shape.Path stem = new javafx.scene.shape.Path(new javafx.scene.shape.MoveTo(-0.1, 0.9),
                new QuadCurveTo(0.25, 0, -0.05, -0.9));
        stem.setStroke(c);
        stem.setStrokeWidth(0.06);
        stem.setFill(null);
        g.getChildren().add(stem);
        for (int k = 0; k < 4; k++) {
            double y = 0.6 - k * 0.42;
            double x = 0.1 - Math.abs(y) * 0.12;
            for (int sgn : new int[]{-1, 1}) {
                Ellipse e = new Ellipse(x + sgn * 0.2, y - 0.05, 0.2, 0.08);
                e.setRotate(sgn * -35);
                e.setFill(c);
                g.getChildren().add(e);
            }
        }
        return unit(g, r);
    }
}
