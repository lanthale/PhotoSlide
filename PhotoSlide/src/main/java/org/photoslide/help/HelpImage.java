package org.photoslide.help;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.geometry.Orientation;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;

/**
 * A screenshot of the help with numbered marks on it. It is as wide as there
 * is room, but not wider than its pixels. The marks are in a JSON file next to
 * the picture: a list of {"n": number, "x": 0..1, "y": 0..1}.
 */
final class HelpImage extends Region {

    private static final Logger LOG = Logger.getLogger(HelpImage.class.getName());

    private record Mark(Label label, double x, double y) {
    }

    private final Image image;
    private final ImageView view;
    private final List<Mark> marks = new ArrayList<>();

    private HelpImage(Image image, JsonNode markList) {
        this.image = image;
        view = new ImageView(image);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        getChildren().add(view);
        for (JsonNode m : markList) {
            Label l = new Label(m.path("n").asText());
            l.getStyleClass().add("help-mark");
            l.setMouseTransparent(true);
            marks.add(new Mark(l, m.path("x").asDouble(), m.path("y").asDouble()));
            getChildren().add(l);
        }
        getStyleClass().add("help-image");
    }

    static String resource(String language, String name) {
        return HelpContent.ROOT + "img/" + language + "/" + name;
    }

    /** @return the picture, or null if there is none with this name */
    static HelpImage load(String language, String name) {
        URL url = HelpImage.class.getResource(resource(language, name + ".jpg"));
        if (url == null) {
            LOG.log(Level.FINE, "No help picture {0}", name);
            return null;
        }
        ObjectMapper json = new ObjectMapper();
        JsonNode marks = json.createArrayNode();
        try (InputStream in = HelpImage.class.getResourceAsStream(resource(language, name + ".json"))) {
            if (in != null) {
                marks = json.readTree(in);
            }
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Marks of the help picture " + name, ex);
        }
        return new HelpImage(new Image(url.toExternalForm()), marks);
    }

    boolean hasMarks() {
        return !marks.isEmpty();
    }

    void setOnOpen(Runnable open) {
        setCursor(Cursor.HAND);
        setOnMouseClicked(e -> open.run());
    }

    double pixelWidth() {
        return image.getWidth();
    }

    double pixelHeight() {
        return image.getHeight();
    }

    private double shownWidth(double width) {
        return width < 0 ? image.getWidth() : Math.min(width, image.getWidth());
    }

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computeMinWidth(double height) {
        return 50;
    }

    @Override
    protected double computePrefWidth(double height) {
        return image.getWidth();
    }

    @Override
    protected double computePrefHeight(double width) {
        return shownWidth(width) * image.getHeight() / Math.max(1, image.getWidth());
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected void layoutChildren() {
        double w = shownWidth(getWidth());
        double h = computePrefHeight(w);
        view.setFitWidth(w);
        view.relocate(0, 0);
        for (Mark m : marks) {
            double lw = Math.max(m.label().minWidth(-1), m.label().prefWidth(-1));
            double lh = Math.max(m.label().minHeight(-1), m.label().prefHeight(-1));
            m.label().resizeRelocate(Math.clamp(m.x() * w - lw / 2, 0, Math.max(0, w - lw)),
                    Math.clamp(m.y() * h - lh / 2, 0, Math.max(0, h - lh)), lw, lh);
        }
    }
}
