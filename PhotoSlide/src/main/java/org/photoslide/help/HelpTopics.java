package org.photoslide.help;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.ExposureFilter;
import org.photoslide.imageops.GainFilter;
import org.photoslide.imageops.lz.BlackWhiteFilter;
import org.photoslide.imageops.lz.CloneFilter;
import org.photoslide.imageops.lz.ColorBalanceFilter;
import org.photoslide.imageops.lz.ContrastMaskFilter;
import org.photoslide.imageops.lz.FilmGrainFilter;
import org.photoslide.imageops.lz.GaussianBlurFilter;
import org.photoslide.imageops.lz.HiPassFilter;
import org.photoslide.imageops.lz.HueSaturationFilter;
import org.photoslide.imageops.lz.LensCorrectionFilter;
import org.photoslide.imageops.lz.NoiseReductionFilter;
import org.photoslide.imageops.lz.RedEyeFilter;
import org.photoslide.imageops.lz.RelightFilter;
import org.photoslide.imageops.lz.SharpenFilter;
import org.photoslide.imageops.lz.SpotFilter;
import org.photoslide.imageops.lz.WhiteBalanceFilter;
import org.photoslide.imageops.lz.WhitePointFilter;
import org.photoslide.imageops.lz.ZonesFilter;

/** The topics the program opens itself (help/index.json); HelpVerify checks that they exist. */
public final class HelpTopics {

    public static final String BROWSER = "lighttable";
    public static final String EDITOR = "editor-overview";
    public static final String MAP = "map-2d";
    public static final String COMPOSITION = "collage-create";
    public static final String SLIDESHOW = "slideshow-create";
    public static final String SHORTCUTS = "shortcuts";

    public static final String EXPORT = "export";
    public static final String PRINT = "print";
    public static final String SEARCH = "search";
    public static final String MOVIE = "movie";
    public static final String COLLAGE_LAYOUT = "collage-design#layout";
    public static final String SLIDESHOW_TITLE = "slideshow-title-map#title";
    public static final String RAW_PROFILES = "raw-profiles";
    public static final String PREFERENCES = "preferences";
    /** about the tools in general: for a tool without its own section */
    private static final String TOOLS = "tools";

    private static final Map<Class<? extends AbstractImageFilter>, String> TOOL = Map.ofEntries(
            Map.entry(ExposureFilter.class, "tool-light#exposure"),
            Map.entry(GainFilter.class, "tool-light#contrast"),
            Map.entry(RelightFilter.class, "tool-light#relight"),
            Map.entry(ContrastMaskFilter.class, "tool-light#contrast-mask"),
            Map.entry(ZonesFilter.class, "tool-zones"),
            Map.entry(WhiteBalanceFilter.class, "tool-color#white-balance"),
            Map.entry(WhitePointFilter.class, "tool-color#color-cast"),
            Map.entry(HueSaturationFilter.class, "tool-color#hue-saturation"),
            Map.entry(ColorBalanceFilter.class, "tool-color#color-balance"),
            Map.entry(BlackWhiteFilter.class, "tool-bw#black-white"),
            Map.entry(FilmGrainFilter.class, "tool-bw#film-grain"),
            Map.entry(SharpenFilter.class, "tool-detail#sharpen"),
            Map.entry(HiPassFilter.class, "tool-detail#hi-pass"),
            Map.entry(NoiseReductionFilter.class, "tool-detail#noise"),
            Map.entry(GaussianBlurFilter.class, "tool-detail#blur"),
            Map.entry(SpotFilter.class, "tool-retouch#spot"),
            Map.entry(CloneFilter.class, "tool-retouch#clone"),
            Map.entry(RedEyeFilter.class, "tool-retouch#red-eyes"),
            Map.entry(LensCorrectionFilter.class, "tool-lens"));

    private HelpTopics() {
    }

    /** The section about a tool of the editor. */
    public static String ofTool(Class<? extends AbstractImageFilter> tool) {
        return TOOL.getOrDefault(tool, TOOLS);
    }

    static boolean hasTool(Class<? extends AbstractImageFilter> tool) {
        return TOOL.containsKey(tool);
    }

    static List<String> all() {
        List<String> all = new ArrayList<>(List.of(BROWSER, EDITOR, MAP, COMPOSITION, SLIDESHOW, SHORTCUTS, EXPORT, PRINT,
                SEARCH, MOVIE, COLLAGE_LAYOUT, SLIDESHOW_TITLE, RAW_PROFILES, PREFERENCES, TOOLS));
        all.addAll(TOOL.values());
        return all;
    }
}
