package org.photoslide.help;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.commonmark.node.Heading;
import org.commonmark.node.Node;

/**
 * Full text search in the help topics of one language, in memory. All words
 * of the query must be in the topic: as a word, the beginning of a word or
 * (from 4 letters on) inside one, for German compounds. Case and accents do
 * not matter, "ü" is found as "u" and "ue".
 */
public final class HelpSearch {

    /** @param anchor the section with the best match, null = the beginning of the topic */
    public record Hit(HelpContent.Topic topic, String anchor, String section, String excerpt, double score) {
    }

    /** A section of a topic: its words with their weight. */
    private record Section(String anchor, String heading, String text, Map<String, Double> words) {
    }

    private record Entry(HelpContent.Topic topic, List<Section> sections) {
    }

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
    private static final int INFIX_LENGTH = 4;
    private static final int EXCERPT = 130;
    private static final double TITLE = 12;
    private static final double KEYWORD = 7;
    private static final double HEADING = 5;
    /** a section that is about exactly this: its heading has all words (not just inside other words) */
    private static final double WHOLE_HEADING = 8;

    private final List<Entry> entries = new ArrayList<>();

    public HelpSearch(HelpContent content) {
        content.topics().values().forEach(t -> entries.add(index(t)));
    }

    private static Entry index(HelpContent.Topic topic) {
        List<Section> sections = new ArrayList<>();
        Map<String, Double> words = new HashMap<>();
        add(words, topic.title(), TITLE);
        add(words, topic.keywords(), KEYWORD);
        StringBuilder text = new StringBuilder();
        String anchor = null;
        String heading = "";
        for (Node n = topic.document().getFirstChild(); n != null; n = n.getNext()) {
            if (n instanceof Heading h) {
                if (h.getLevel() == 1) {
                    continue;
                }
                sections.add(new Section(anchor, heading, text.toString(), words));
                words = new HashMap<>();
                text = new StringBuilder();
                anchor = HelpContent.anchor(h);
                heading = HelpContent.text(h);
                add(words, heading, HEADING);
            } else {
                String s = HelpContent.text(n);
                text.append(s).append(' ');
                add(words, s, 1);
            }
        }
        sections.add(new Section(anchor, heading, text.toString(), words));
        return new Entry(topic, sections);
    }

    private static void add(Map<String, Double> words, String text, double weight) {
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            // a word that comes often counts a little more
            words.merge(m.group().toLowerCase(Locale.ROOT), weight, (a, b) -> Math.max(a, b) + 0.1);
        }
    }

    /** The words of a query, as {@link #matches} takes them. */
    public static List<String> terms(String query) {
        List<String> terms = new ArrayList<>();
        Matcher m = WORD.matcher(query);
        while (m.find()) {
            String t = fold(m.group());
            if (!terms.contains(t)) {
                terms.add(t);
            }
        }
        return terms;
    }

    /** Lower case without accents: "Übergröße" becomes "ubergrosse". */
    private static String fold(String word) {
        return Normalizer.normalize(word.toLowerCase(Locale.ROOT).replace("ß", "ss"), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
    }

    /** Lower case with the umlauts written out: "Übergröße" becomes "uebergroesse". */
    private static String writtenOut(String word) {
        return fold(Normalizer.normalize(word.toLowerCase(Locale.ROOT), Normalizer.Form.NFC)
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue"));
    }

    /** 1 = the word, less for a part of it, 0 = no match. */
    private static double quality(String word, String term) {
        return Math.max(foldedQuality(fold(word), term), foldedQuality(writtenOut(word), term));
    }

    private static double foldedQuality(String word, String term) {
        if (word.equals(term)) {
            return 1;
        }
        if (word.startsWith(term)) {
            return 0.7;
        }
        return term.length() >= INFIX_LENGTH && word.contains(term) ? 0.35 : 0;
    }

    /** True if one of the terms finds this word (to mark it in the text). */
    public static boolean matches(String word, List<String> terms) {
        return terms.stream().anyMatch(t -> quality(word, t) > 0);
    }

    /** The topics with all words of the query, the best first. */
    public List<Hit> search(String query) {
        List<String> terms = terms(query);
        List<Hit> hits = new ArrayList<>();
        if (terms.isEmpty()) {
            return hits;
        }
        for (Entry e : entries) {
            double[] best = new double[terms.size()];
            Section bestSection = null;
            double bestSum = 0;
            double bonus = 0;
            for (Section s : e.sections()) {
                double sum = 0;
                for (int i = 0; i < best.length; i++) {
                    double score = 0;
                    for (Map.Entry<String, Double> w : s.words().entrySet()) {
                        score = Math.max(score, quality(w.getKey(), terms.get(i)) * w.getValue());
                    }
                    best[i] = Math.max(best[i], score);
                    // a section with several of the words is better than one with a single word
                    sum += score > 0 ? 10 + score : 0;
                }
                if (headingHasAll(s.heading(), terms)) {
                    bonus = WHOLE_HEADING;
                    sum += WHOLE_HEADING;
                }
                if (sum > bestSum) {
                    bestSum = sum;
                    bestSection = s;
                }
            }
            double total = bonus;
            boolean all = true;
            for (double b : best) {
                total += b;
                all &= b > 0;
            }
            if (all) {
                String text = bestSection.text();
                if (text.isBlank()) {
                    // found in the title: how the topic begins
                    text = e.sections().stream().map(Section::text).filter(t -> !t.isBlank()).findFirst().orElse("");
                }
                hits.add(new Hit(e.topic(), bestSection.anchor(), bestSection.heading(), excerpt(text, terms), total));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed());
        return hits;
    }

    private static boolean headingHasAll(String heading, List<String> terms) {
        List<String> words = new ArrayList<>();
        Matcher m = WORD.matcher(heading);
        while (m.find()) {
            words.add(m.group());
        }
        return terms.stream().allMatch(t -> words.stream().anyMatch(w -> quality(w, t) > 0.5));
    }

    /** Some words of the text around the first match. */
    private static String excerpt(String text, List<String> terms) {
        String s = text.replaceAll("\\s+", " ").strip();
        int at = 0;
        Matcher m = WORD.matcher(s);
        while (m.find()) {
            if (matches(m.group(), terms)) {
                at = m.start();
                break;
            }
        }
        int from = Math.max(0, at - EXCERPT / 3);
        if (from > 0) {
            from = s.indexOf(' ', from) + 1;
            from = from == 0 || from > at ? at : from;
        }
        int to = Math.min(s.length(), from + EXCERPT);
        if (to < s.length()) {
            int space = s.lastIndexOf(' ', to);
            to = space > at ? space : to;
        }
        return (from > 0 ? "… " : "") + s.substring(from, to) + (to < s.length() ? " …" : "");
    }
}
