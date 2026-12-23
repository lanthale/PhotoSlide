package org.photoslide.help;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.Node;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;

/**
 * The help texts of one language: chapters and topics as listed in
 * help/index.json, one Markdown file per topic. On top of Markdown:
 * <ul>
 * <li><code>Keywords: a, b</code> on a line of its own: words the search finds the topic with</li>
 * <li><code>{ui:key}</code>: the text of the user interface (messages.properties), in bold</li>
 * <li><code>{key:Shortcut+Shift+Z}</code>: a key, written as usual on this system</li>
 * <li><code>## Title {#anchor}</code>: a section other topics can link to</li>
 * <li><code>[text](help:topic#anchor)</code> and <code>![text](shot:name)</code></li>
 * </ul>
 */
public final class HelpContent {

    public record Topic(String id, String title, String keywords, Node document) {
    }

    public record Chapter(String title, String icon, List<Topic> topics) {
    }

    static final String ROOT = "/org/photoslide/help/";
    private static final Pattern MACRO = Pattern.compile("\\{(ui|key):([^}]+)}");
    private static final Pattern KEYWORDS = Pattern.compile("(?m)^Keywords:(.*)$");
    private static final Pattern ANCHOR = Pattern.compile("\\s*\\{#([\\w-]+)}\\s*$");
    private static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");

    private final String language;
    private final ResourceBundle ui;
    private final List<Chapter> chapters = new ArrayList<>();
    private final Map<String, Topic> topics = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();

    private HelpContent(String language) {
        this.language = language;
        ui = ResourceBundle.getBundle("org.photoslide.i18n.messages", Locale.of(language),
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }

    /** @param language "de" or "en" */
    public static HelpContent load(String language) throws IOException {
        HelpContent c = new HelpContent(language);
        Parser parser = Parser.builder().extensions(List.of(TablesExtension.create())).build();
        for (JsonNode chapter : new ObjectMapper().readTree(read(ROOT + "index.json")).path("chapters")) {
            List<Topic> list = new ArrayList<>();
            for (JsonNode id : chapter.path("topics")) {
                Topic t = c.parse(parser, id.asText());
                list.add(t);
                c.topics.put(t.id(), t);
            }
            c.chapters.add(new Chapter(chapter.path("title").path(language).asText(), chapter.path("icon").asText(), list));
        }
        return c;
    }

    private Topic parse(Parser parser, String id) throws IOException {
        String source = read(ROOT + language + "/" + id + ".md").replace("\r\n", "\n");
        String keywords = "";
        Matcher k = KEYWORDS.matcher(source);
        if (k.find()) {
            keywords = k.group(1).strip();
            source = k.replaceFirst("");
        }
        Node doc = parser.parse(expand(id, source));
        String title = id;
        if (doc.getFirstChild() instanceof Heading h && h.getLevel() == 1) {
            title = text(h);
        } else {
            problems.add(id + ": does not start with a title");
        }
        return new Topic(id, title, keywords, doc);
    }

    /** Replaces the {ui:} and {key:} macros. */
    private String expand(String id, String source) {
        return MACRO.matcher(source).replaceAll(m -> {
            String arg = m.group(2).strip();
            if (m.group(1).equals("key")) {
                return Matcher.quoteReplacement("`" + key(arg) + "`");
            }
            if (!ui.containsKey(arg)) {
                problems.add(id + ": no text of the user interface " + arg);
                return Matcher.quoteReplacement(arg);
            }
            String s = ui.getString(arg).strip().replaceAll("(…|\\.\\.\\.|:)$", "");
            return Matcher.quoteReplacement("**" + s.replaceAll("([\\\\`*_\\[\\]<>&#|])", "\\\\$1") + "**");
        });
    }

    /** "Shortcut+Shift+Z" as it is written on the keyboard and in the menus of this system. */
    private String key(String keys) {
        boolean german = language.equals("de");
        List<String> out = new ArrayList<>();
        for (String k : keys.split("\\+")) {
            out.add(switch (k.strip()) {
                case "Shortcut" -> MAC ? "⌘" : german ? "Strg" : "Ctrl";
                case "Shift" -> MAC ? "⇧" : german ? "Umschalt" : "Shift";
                case "Alt" -> MAC ? "⌥" : "Alt";
                case "Space" -> german ? "Leertaste" : "Space";
                case "Enter" -> german ? "Eingabe" : "Enter";
                case "Delete" -> MAC ? "⌦" : german ? "Entf" : "Delete";
                case "Backspace" -> MAC ? "⌫" : german ? "Rück" : "Backspace";
                case "PageUp" -> german ? "Bild ↑" : "Page Up";
                case "PageDown" -> german ? "Bild ↓" : "Page Down";
                case "Left" -> "←";
                case "Right" -> "→";
                case "Up" -> "↑";
                case "Down" -> "↓";
                case "Plus" -> "+";
                default -> k.strip();
            });
        }
        return String.join(MAC && out.size() > 1 && keys.matches("(Shortcut|Shift|Alt)\\+.*") ? " " : "+", out);
    }

    private static String read(String resource) throws IOException {
        try (InputStream in = HelpContent.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new FileNotFoundException(resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The plain text of a node; without the anchor of a heading. */
    static String text(Node node) {
        StringBuilder sb = new StringBuilder();
        node.accept(new AbstractVisitor() {
            @Override
            public void visit(Text t) {
                sb.append(t.getLiteral());
            }

            @Override
            public void visit(Code c) {
                sb.append(c.getLiteral());
            }

            @Override
            public void visit(SoftLineBreak b) {
                sb.append(' ');
            }

            @Override
            public void visit(HardLineBreak b) {
                sb.append(' ');
            }

            @Override
            protected void visitChildren(Node parent) {
                super.visitChildren(parent);
                if (parent instanceof org.commonmark.node.Block || parent instanceof org.commonmark.ext.gfm.tables.TableCell) {
                    sb.append(' ');
                }
            }
        });
        String s = sb.toString().strip();
        return node instanceof Heading ? withoutAnchor(s) : s;
    }

    static String withoutAnchor(String heading) {
        return ANCHOR.matcher(heading).replaceFirst("");
    }

    /** The anchor of a heading, null = none. */
    static String anchor(Heading h) {
        StringBuilder raw = new StringBuilder();
        h.accept(new AbstractVisitor() {
            @Override
            public void visit(Text t) {
                raw.append(t.getLiteral());
            }
        });
        Matcher m = ANCHOR.matcher(raw);
        return m.find() ? m.group(1) : null;
    }

    public String language() {
        return language;
    }

    public List<Chapter> chapters() {
        return chapters;
    }

    public Map<String, Topic> topics() {
        return topics;
    }

    /** The topic, or null. */
    public Topic topic(String id) {
        return topics.get(id);
    }

    /** Mistakes in the texts, for HelpVerify. */
    public List<String> problems() {
        return problems;
    }
}
