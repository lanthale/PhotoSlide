package org.photoslide.slideshow;

import javafx.scene.Node;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.media.MediaView;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

/**
 * A photo or video, wholly visible on black; the title slide also with its
 * text and frame. Used by the show, the title dialog and the movie.
 */
class SlideView extends Pane {

    private final Node content;
    private final boolean turned;
    /** the show with the title, null: not the title slide */
    private final SlideshowModel title;
    private final Text text;
    private Node frame;

    SlideView(Node content, double rotation, SlideshowModel title) {
        this.content = content;
        this.title = title;
        this.turned = Math.round(rotation / 90) % 2 != 0;
        content.setRotate(rotation);
        if (content instanceof ImageView v) {
            v.setPreserveRatio(true);
            v.setSmooth(true);
        } else if (content instanceof MediaView v) {
            v.setPreserveRatio(true);
            v.setSmooth(true);
        }
        setStyle("-fx-background-color: black;");
        getChildren().add(content);
        text = title == null ? null : new Text();
        if (text != null) {
            text.setTextAlignment(TextAlignment.CENTER);
            getChildren().add(text);
        }
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double h = getHeight();
        double unit = Math.min(w, h);
        TitleFrame f = title == null || title.titleFrame == null ? TitleFrame.NONE : title.titleFrame;
        double around = 2 * (f.width(unit) + f.margin(unit));
        double availableW = Math.max(1, w - around);
        double availableH = Math.max(1, h - around);
        double fw = turned ? availableH : availableW;
        double fh = turned ? availableW : availableH;
        if (content instanceof ImageView v) {
            v.setFitWidth(fw);
            v.setFitHeight(fh);
        } else if (content instanceof MediaView v) {
            v.setFitWidth(fw);
            v.setFitHeight(fh);
        }
        center(content, w, h);
        if (title == null) {
            return;
        }
        var b = content.getLayoutBounds();
        double pw = turned ? b.getHeight() : b.getWidth();
        double ph = turned ? b.getWidth() : b.getHeight();
        getChildren().remove(frame);
        frame = pw <= 0 || ph <= 0 ? null : f.build(pw + 2 * f.width(unit), ph + 2 * f.width(unit), unit);
        if (frame != null) {
            frame.setManaged(false);
            frame.relocate(0, 0);
            frame.setLayoutX((w - pw) / 2 - f.width(unit));
            frame.setLayoutY((h - ph) / 2 - f.width(unit));
            getChildren().add(1, frame);
        }
        text.setText(title.titleText);
        text.setFill(Color.web(title.titleColor));
        DropShadow shadow = new DropShadow(Math.max(1, h * 0.012), 0, h * 0.002, Color.rgb(0, 0, 0, 0.75));
        shadow.setSpread(0.25);
        text.setEffect(shadow);
        // inside the photo if it has a frame
        double lineWidth = f == TitleFrame.NONE || pw <= 0 ? w * 0.9 : Math.max(1, pw - unit * 0.14);
        text.setWrappingWidth(lineWidth);
        // smaller if a word would not fit into a line: it would be broken anywhere
        double size = h * title.titleSize / 100;
        double longest = 0;
        for (String word : title.titleText.split("\\s+")) {
            Text t = new Text(word);
            t.setFont(font(size));
            longest = Math.max(longest, t.getLayoutBounds().getWidth());
        }
        text.setFont(font(longest > lineWidth ? size * lineWidth / longest * 0.98 : size));
        center(text, w, h);
    }

    private static Font font(double size) {
        return Font.font(Font.getDefault().getFamily(), FontWeight.BOLD, Math.max(1, size));
    }

    private static void center(Node n, double w, double h) {
        var b = n.getLayoutBounds();
        n.relocate((w - b.getWidth()) / 2, (h - b.getHeight()) / 2);
    }
}
