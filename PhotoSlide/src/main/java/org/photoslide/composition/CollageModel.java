package org.photoslide.composition;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A collage as it is saved (JSON). Positions and sizes are fractions of the
 * paper (0..1), so a change of the size or orientation keeps the layout.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CollageModel {

    public String id = UUID.randomUUID().toString();
    /** null until it is saved the first time */
    public String name;
    public long modified;
    public CollageFormat format = CollageFormat.DEFAULT;
    public boolean landscape = true;
    public CollagePattern pattern = CollagePattern.GRID;
    /** id of the layout template used by "Arrange" (null: the pattern) */
    public String template;
    /** distance between the photos and to the edge */
    public double gapMm = 3;
    public CollageFrame frame = CollageFrame.NONE;
    public CollageOverlay overlay = CollageOverlay.NONE;
    /** the photos were placed by "Arrange": a change of size, gap or frame arranges again */
    public boolean arranged;
    /** for the random turns of the polaroid pattern, the same on each load */
    public long seed = System.nanoTime();
    public List<Item> items = new ArrayList<>();
    public List<Title> titles = new ArrayList<>();

    public double widthCm() {
        return format.widthCm(landscape);
    }

    public double heightCm() {
        return format.heightCm(landscape);
    }

    /** width / height of the paper */
    public double aspect() {
        return widthCm() / heightCm();
    }

    /** A photo: its box on the paper; the photo fills the box (centre crop). A null path is an empty field of a template. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Item {

        public String path;
        public double x;
        public double y;
        public double w;
        public double h;
        /** degrees, clockwise */
        public double rotation;
        /** white print border with a shadow */
        public boolean polaroid;
        /** the shown part of a photo that does not have the shape of its box: 0 = left/top, 0.5 = middle, 1 = right/bottom */
        public double cropX = 0.5;
        public double cropY = 0.5;
        /** dropped, the box gets the shape of the photo once it is loaded */
        @JsonIgnore
        public transient boolean fitOnLoad;

        public Item() {
        }

        public Item(String path, double x, double y, double w, double h) {
            this.path = path;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    /** A line of text; x/y is its centre. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Title {

        public String text = "";
        public double x = 0.5;
        public double y = 0.12;
        /** font size as a fraction of the short side of the paper (the same in portrait and landscape) */
        public double size = 0.08;
        public String color = "#ffffff";
        public String fontFamily = "Georgia";
        public boolean bold = true;
        public boolean shadow = true;
        /** the letters one below the other */
        public boolean vertical;
        /** the text field of a template (fractions of the paper, 0 = none): the text is made smaller to fit */
        public double boxW;
        public double boxH;
        /** index of the text field of the template it was placed in, -1 if placed by hand */
        public int slot = -1;
    }
}
