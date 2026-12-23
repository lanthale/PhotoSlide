package org.photoslide.help;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.ThematicBreak;

/** Draws a help topic (Markdown) with JavaFX nodes; the looks are in Help.css. */
final class HelpRenderer {

    static final String HELP = "help:";
    static final String SHOT = "shot:";
    /** the picture shown last has numbers on it */
    private boolean marked;
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");

    private final String language;
    private final List<String> terms;
    private final Consumer<String> onLink;
    private final Consumer<String> onPicture;
    private final Map<String, Node> anchors = new HashMap<>();
    private Node firstMatch;

    /**
     * @param terms the words to mark, see HelpSearch.terms
     * @param onLink gets the destination of a clicked link
     * @param onPicture gets the name of a clicked picture
     */
    HelpRenderer(String language, List<String> terms, Consumer<String> onLink, Consumer<String> onPicture) {
        this.language = language;
        this.terms = terms;
        this.onLink = onLink;
        this.onPicture = onPicture;
    }

    /** The headings with an anchor, after render(). */
    Map<String, Node> anchors() {
        return anchors;
    }

    /** The first paragraph with a marked word, null = none. */
    Node firstMatch() {
        return firstMatch;
    }

    VBox render(HelpContent.Topic topic) {
        VBox box = new VBox();
        box.getStyleClass().add("help-topic");
        blocks(topic.document(), box);
        return box;
    }

    private void blocks(org.commonmark.node.Node parent, VBox box) {
        for (org.commonmark.node.Node n = parent.getFirstChild(); n != null; n = n.getNext()) {
            Node node = block(n);
            if (node != null) {
                box.getChildren().add(node);
            }
        }
    }

    private Node block(org.commonmark.node.Node n) {
        return switch (n) {
            case Heading h -> {
                TextFlow flow = flow(h, "help-h" + Math.min(3, h.getLevel()));
                String anchor = HelpContent.anchor(h);
                if (anchor != null) {
                    anchors.put(anchor, flow);
                }
                yield flow;
            }
            case Paragraph p when p.getFirstChild() instanceof Image i && i.getNext() == null -> picture(i);
            case Paragraph p -> flow(p, "help-text");
            case BulletList l -> list(l, 0);
            case OrderedList l -> list(l, l.getMarkerStartNumber() == null ? 1 : l.getMarkerStartNumber());
            case BlockQuote q -> {
                VBox hint = new VBox();
                hint.getStyleClass().add("help-hint");
                blocks(q, hint);
                yield hint;
            }
            case TableBlock t -> table(t);
            case ThematicBreak b -> {
                Region line = new Region();
                line.getStyleClass().add("help-line");
                yield line;
            }
            // nothing else is used in the texts: at least its words are shown
            default -> new TextFlow(text(HelpContent.text(n), "help-run"));
        };
    }

    private Node picture(Image i) {
        String name = i.getDestination().substring(i.getDestination().startsWith(SHOT) ? SHOT.length() : 0);
        HelpImage picture = HelpImage.load(language, name);
        marked = picture != null && picture.hasMarks();
        if (picture == null) {
            return null;
        }
        picture.setAccessibleText(HelpContent.text(i));
        picture.setOnOpen(() -> onPicture.accept(name));
        return picture;
    }

    /** @param number the first number, 0 = bullets */
    private Node list(org.commonmark.node.Node list, int number) {
        // the numbered list below a picture explains the marks on it
        boolean legend = list.getPrevious() instanceof Paragraph p && p.getFirstChild() instanceof Image && marked;
        VBox box = new VBox();
        box.getStyleClass().add("help-list");
        for (org.commonmark.node.Node item = list.getFirstChild(); item != null; item = item.getNext()) {
            Label sign = new Label(number == 0 ? "•" : Integer.toString(number++));
            sign.getStyleClass().add(number == 0 ? "help-bullet" : legend ? "help-number" : "help-step");
            sign.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            VBox content = new VBox();
            content.getStyleClass().add("help-item");
            blocks(item, content);
            HBox.setHgrow(content, Priority.ALWAYS);
            HBox row = new HBox(sign, content);
            row.getStyleClass().add("help-row");
            box.getChildren().add(row);
        }
        return box;
    }

    private Node table(TableBlock table) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("help-table");
        int row = 0;
        int columns = 0;
        for (org.commonmark.node.Node part = table.getFirstChild(); part != null; part = part.getNext()) {
            for (org.commonmark.node.Node r = part.getFirstChild(); r != null; r = r.getNext()) {
                if (!(r instanceof TableRow)) {
                    continue;
                }
                int col = 0;
                for (org.commonmark.node.Node c = r.getFirstChild(); c != null; c = c.getNext()) {
                    boolean head = c instanceof TableCell cell && cell.isHeader();
                    TextFlow flow = flow(c, head ? "help-table-head" : "help-table-cell");
                    GridPane.setHgrow(flow, Priority.ALWAYS);
                    grid.add(flow, col++, row);
                }
                columns = Math.max(columns, col);
                row++;
            }
        }
        for (int i = 0; i < columns; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            // the first column names things, the last ones explain them
            cc.setPercentWidth(columns == 1 ? 100 : i == 0 ? 32 : 68.0 / (columns - 1));
            grid.getColumnConstraints().add(cc);
        }
        return grid;
    }

    private TextFlow flow(org.commonmark.node.Node parent, String style) {
        TextFlow flow = new TextFlow();
        flow.getStyleClass().add(style);
        List<Node> runs = new ArrayList<>();
        inline(parent, runs, "help-run");
        flow.getChildren().addAll(runs);
        if (firstMatch == null && runs.stream().anyMatch(r -> r.getStyleClass().contains("help-match"))) {
            firstMatch = flow;
        }
        return flow;
    }

    private void inline(org.commonmark.node.Node parent, List<Node> out, String style) {
        for (org.commonmark.node.Node n = parent.getFirstChild(); n != null; n = n.getNext()) {
            switch (n) {
                case org.commonmark.node.Text t -> words(parent instanceof Heading && t.getNext() == null
                        ? HelpContent.withoutAnchor(t.getLiteral()) : t.getLiteral(), out, style);
                case StrongEmphasis s -> inline(s, out, "help-strong");
                case Emphasis e -> inline(e, out, "help-emphasis");
                case Code c -> {
                    Label key = new Label(c.getLiteral());
                    key.getStyleClass().add("help-key");
                    key.setMinWidth(Region.USE_PREF_SIZE);
                    out.add(key);
                }
                case SoftLineBreak b -> out.add(text(" ", style));
                case HardLineBreak b -> out.add(text("\n", style));
                case Link l -> {
                    Hyperlink link = new Hyperlink(HelpContent.text(l));
                    link.getStyleClass().add("help-link");
                    link.setOnAction(e -> {
                        link.setVisited(false);
                        onLink.accept(l.getDestination());
                    });
                    out.add(link);
                }
                default -> words(HelpContent.text(n), out, style);
            }
        }
    }

    /** The text; words the search has found are marked. */
    private void words(String s, List<Node> out, String style) {
        int from = 0;
        if (!terms.isEmpty()) {
            Matcher m = WORD.matcher(s);
            while (m.find()) {
                if (HelpSearch.matches(m.group(), terms)) {
                    if (m.start() > from) {
                        out.add(text(s.substring(from, m.start()), style));
                    }
                    Label mark = new Label(m.group());
                    mark.getStyleClass().addAll("help-match", style);
                    mark.setMinWidth(Region.USE_PREF_SIZE);
                    out.add(mark);
                    from = m.end();
                }
            }
        }
        if (from < s.length()) {
            out.add(text(s.substring(from), style));
        }
    }

    private static Text text(String s, String style) {
        Text t = new Text(s);
        t.getStyleClass().add(style);
        return t;
    }
}
