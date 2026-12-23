package org.photoslide.slideshow;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.help.HelpButton;
import org.photoslide.help.HelpTopics;
import org.photoslide.editortools.ToolDialogs;
import org.photoslide.movie.MovieCodec;

/** Asks for the format, the size and the file of the movie of a slideshow. */
final class MovieDialog {

    private static final String FOLDER = "movieFolder";

    private MovieDialog() {
    }

    /** @param seconds the length of the show, negative: not known yet */
    static Optional<MovieSettings> show(Node owner, SlideshowModel show, String name, int slides, double seconds) {
        Dialog<ButtonType> d = new Dialog<>();
        ToolDialogs.style(d, owner);
        d.setTitle(I18n.t("slideshowView.movie"));
        d.setHeaderText(null);
        d.setGraphic(new FontIcon("ti-video-clapper:30"));
        ComboBox<MovieCodec> codec = new ComboBox<>();
        codec.setPrefWidth(230);
        ComboBox<MovieSettings.Size> size = new ComboBox<>(FXCollections.observableArrayList(MovieSettings.Size.values()));
        size.setPrefWidth(230);
        size.setValue(MovieSettings.Size.FULL_HD);
        Label pixels = new Label();
        Label bytes = new Label();
        Label hint = new Label(I18n.t("slideshowView.movieChecking"));
        hint.setWrapText(true);
        hint.setPrefWidth(380);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        GridPane g = new GridPane(16, 10);
        g.addRow(0, new Label(I18n.t("slideshowView.movieCodec")), codec);
        g.addRow(1, new Label(I18n.t("slideshowView.movieSize")), size);
        g.addRow(2, new Label(I18n.t("slideshowView.moviePixels")), pixels);
        g.addRow(3, new Label(I18n.t("slideshowView.slides")), new Label(Integer.toString(slides)));
        g.addRow(4, new Label(I18n.t("slideshowView.total")),
                new Label(seconds < 0 ? I18n.t("slideshowView.calculating") : SlideshowTiming.format(seconds)));
        g.addRow(5, new Label(I18n.t("slideshowView.movieBytes")), bytes);
        g.add(hint, 0, 6, 2, 1);
        d.getDialogPane().setContent(g);
        ButtonType export = new ButtonType(I18n.t("slideshowView.movieExport"), ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(export, ButtonType.CANCEL);
        HelpButton.addTo(d.getDialogPane(), HelpTopics.MOVIE);
        Node exportButton = d.getDialogPane().lookupButton(export);
        exportButton.disableProperty().bind(codec.valueProperty().isNull());

        Runnable update = () -> {
            int[] s = size.getValue().of(show.format);
            pixels.setText(s[0] + " × " + s[1] + ", " + MovieSettings.FPS + " fps");
            if (codec.getValue() == null || seconds < 0) {
                bytes.setText("–");
            } else {
                double mb = codec.getValue().bitRate(s[0], s[1], MovieSettings.FPS) / 8.0 * seconds / 1e6;
                bytes.setText(I18n.t("slideshowView.movieAtMost", mb >= 1000
                        ? String.format(I18n.locale(), "%.1f GB", mb / 1000) : String.format(I18n.locale(), "%.0f MB", Math.max(1, mb))));
            }
        };
        codec.valueProperty().addListener(o -> update.run());
        size.valueProperty().addListener(o -> update.run());
        update.run();
        // the encoders of this computer are tried once, that takes a moment
        Thread.ofPlatform().daemon().name("movieCodecs").start(() -> {
            List<MovieCodec> found = MovieCodec.available();
            Platform.runLater(() -> {
                if (!d.isShowing()) {
                    return;                               // closed meanwhile
                }
                codec.getItems().setAll(found);
                codec.setValue(found.isEmpty() ? null : found.getFirst());
                hint.setText(I18n.t(found.isEmpty() ? "slideshowView.movieNoCodec"
                        : found.contains(MovieCodec.AV1) ? "slideshowView.movieHintAv1" : "slideshowView.movieHint"));
                d.getDialogPane().getScene().getWindow().sizeToScene();   // the text is longer now
            });
        });
        if (d.showAndWait().orElse(ButtonType.CANCEL) != export) {
            return Optional.empty();
        }
        Preferences prefs = Preferences.userRoot().node("org/photoslide/slideshow");
        FileChooser fc = new FileChooser();
        fc.setTitle(I18n.t("slideshowView.movie"));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("MP4", "*.mp4"));
        fc.setInitialFileName(SlideshowStore.folderName(name) + ".mp4");
        File folder = new File(prefs.get(FOLDER, System.getProperty("user.home")));
        if (folder.isDirectory()) {
            fc.setInitialDirectory(folder);
        }
        File file = fc.showSaveDialog(owner.getScene().getWindow());
        if (file == null) {
            return Optional.empty();
        }
        Path path = file.toPath();
        if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".mp4")) {
            path = path.resolveSibling(file.getName() + ".mp4");
            if (path.toFile().exists() && !ToolDialogs.confirm(owner, I18n.t("slideshowView.movieReplace", path.getFileName()))) {
                return Optional.empty();
            }
        }
        prefs.put(FOLDER, path.toAbsolutePath().getParent().toString());
        int[] s = size.getValue().of(show.format);
        return Optional.of(new MovieSettings(codec.getValue(), s[0], s[1], path));
    }
}
