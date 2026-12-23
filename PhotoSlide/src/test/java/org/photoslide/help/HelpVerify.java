package org.photoslide.help;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Heading;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.photoslide.imageops.ToolRegistry;

/**
 * Checks the help texts: both languages have the same topics and sections,
 * links, pictures and texts of the user interface exist, and the search finds
 * what it should.
 *
 * <pre>
 * java ... org.photoslide.help.HelpVerify
 * </pre>
 */
public final class HelpVerify {

    private static final List<String> PROBLEMS = new ArrayList<>();

    private HelpVerify() {
    }

    public static void main(String[] args) throws Exception {
        HelpContent de = HelpContent.load("de");
        HelpContent en = HelpContent.load("en");
        for (HelpContent c : List.of(de, en)) {
            c.problems().forEach(p -> problem(c, p));
            c.chapters().stream().filter(x -> x.title().isEmpty()).forEach(x -> problem(c, "chapter without title"));
            c.topics().values().forEach(t -> check(c, t));
            for (String id : HelpTopics.all()) {
                String[] to = id.split("#");
                if (c.topic(to[0]) == null || (to.length > 1 && !anchors(c.topic(to[0])).contains(to[1]))) {
                    problem(c, "topic opened by the program is missing: " + id);
                }
            }
        }
        ToolRegistry.tools().stream().filter(t -> !HelpTopics.hasTool(t.type()))
                .forEach(t -> PROBLEMS.add("no topic about the tool " + t));
        for (String id : de.topics().keySet()) {
            if (!anchors(de.topic(id)).equals(anchors(en.topic(id)))) {
                PROBLEMS.add(id + ": sections differ " + anchors(de.topic(id)) + " / " + anchors(en.topic(id)));
            }
        }
        finds(de, "Übergang", "slideshow-manage");
        finds(de, "uebergang", "slideshow-manage");
        finds(de, "ubergang", "slideshow-manage");
        finds(de, "diashow monitor", "slideshow-create");
        finds(de, "helligkeit zone", "tool-zones");
        finds(de, "tisch", "lighttable");                 // inside "Leuchttisch"
        finds(de, "collage drucken", "collage-output");
        finds(de, "weissabgleich", "tool-color");
        finds(de, "Sensorfleck", "tool-retouch");
        finds(de, "Lasso", "selections");                 // a word of a table
        finds(de, "umbenennen ereignis", "collections");
        finds(en, "zone bright", "tool-zones");
        finds(en, "TRANSITION", "slideshow-manage");
        finds(en, "white bal", "tool-color");
        finds(en, "print collage", "collage-output");
        finds(en, "keyboard", "shortcuts");
        if (!new HelpSearch(en).search("zone xyzzy").isEmpty()) {
            PROBLEMS.add("found a topic without one of the words");
        }
        PROBLEMS.forEach(p -> System.out.println("PROBLEM " + p));
        System.out.println(de.topics().size() + " topics, " + PROBLEMS.size() + " problems");
        System.exit(PROBLEMS.isEmpty() ? 0 : 1);
    }

    private static void problem(HelpContent c, String text) {
        PROBLEMS.add(c.language() + " " + text);
    }

    private static void check(HelpContent c, HelpContent.Topic t) {
        t.document().accept(new AbstractVisitor() {
            @Override
            public void visit(Link l) {
                if (l.getDestination().startsWith(HelpRenderer.HELP)) {
                    String[] to = l.getDestination().substring(HelpRenderer.HELP.length()).split("#");
                    if (c.topic(to[0]) == null || (to.length > 1 && !anchors(c.topic(to[0])).contains(to[1]))) {
                        problem(c, t.id() + ": link to " + l.getDestination());
                    }
                } else if (!l.getDestination().startsWith("https://")) {
                    problem(c, t.id() + ": link to " + l.getDestination());
                }
            }

            @Override
            public void visit(Image i) {
                String name = i.getDestination().replaceFirst("^" + HelpRenderer.SHOT, "");
                if (HelpVerify.class.getResource(HelpImage.resource(c.language(), name + ".jpg")) == null) {
                    problem(c, t.id() + ": no picture " + name);
                }
            }
        });
    }

    private static Set<String> anchors(HelpContent.Topic t) {
        Set<String> anchors = new HashSet<>();
        t.document().accept(new AbstractVisitor() {
            @Override
            public void visit(Heading h) {
                if (h.getLevel() > 1) {
                    String a = HelpContent.anchor(h);
                    anchors.add(a == null ? "(without anchor)" : a);
                }
            }
        });
        return anchors;
    }

    private static void finds(HelpContent c, String query, String first) {
        List<HelpSearch.Hit> hits = new HelpSearch(c).search(query);
        if (hits.isEmpty() || !hits.get(0).topic().id().equals(first)) {
            problem(c, "search \"" + query + "\" finds " + hits.stream().map(h -> h.topic().id()).toList());
        }
    }
}
