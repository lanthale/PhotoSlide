package org.photoslide.slideshow;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** A slideshow as it is saved (JSON): the photos and videos of one event and how they are shown. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class SlideshowModel {

    public static final int DEFAULT_SECONDS = 3;
    public static final int MAX_SECONDS = 60;

    /** null until it is saved the first time */
    public String name;
    /** the folder or the virtual path of an album, null: nothing chosen yet */
    public String event;
    /** the event is an album of a photo library */
    public boolean library;
    public String eventTitle;
    /** the paths in the order of the show, also of files left out */
    public List<String> order = new ArrayList<>();
    /** files that are not shown */
    public Set<String> excluded = new HashSet<>();
    public SlideTransition transition = SlideTransition.CROSSFADE;
    /** how long a photo is shown */
    public int seconds = DEFAULT_SECONDS;
    public SlideFormat format = SlideFormat.F16_9;
    /** the photo behind the title: an extra slide at the start */
    public String titlePhoto;
    public String titleText = "";
    /** height of the letters in percent of the picture */
    public int titleSize = 10;
    public String titleColor = "#ffffff";
    /** around the photo of the title slide */
    public TitleFrame titleFrame = TitleFrame.NONE;
    /** changed since it was saved */
    public boolean changed;

    @JsonIgnore
    public boolean hasTitle() {
        return titlePhoto != null && titleText != null && !titleText.isBlank();
    }

    /** A copy that later changes of this show do not reach. */
    public SlideshowModel copy() {
        SlideshowModel m = new SlideshowModel();
        m.name = name;
        m.event = event;
        m.library = library;
        m.eventTitle = eventTitle;
        m.order = new ArrayList<>(order);
        m.excluded = new HashSet<>(excluded);
        m.transition = transition;
        m.seconds = seconds;
        m.format = format;
        m.titlePhoto = titlePhoto;
        m.titleText = titleText;
        m.titleSize = titleSize;
        m.titleColor = titleColor;
        m.titleFrame = titleFrame;
        m.changed = changed;
        return m;
    }

    /**
     * The files of an event in the saved order: new ones at the end, files
     * that do not exist any more are left out.
     */
    public static List<String> merge(List<String> saved, List<String> files) {
        Set<String> existing = new HashSet<>(files);
        Set<String> result = new LinkedHashSet<>(saved);
        result.retainAll(existing);
        result.addAll(files);
        return new ArrayList<>(result);
    }
}
