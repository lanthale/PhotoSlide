package org.photoslide.editortools;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.imageops.lens.LensDatabase;
import org.photoslide.imageops.lens.LensExif;
import org.photoslide.imageops.lens.LensProfile;

/**
 * Lens profile part of the lens correction tool: finds camera and lens from
 * the EXIF data in the lensfun database ("Automatic", also once when the
 * tool is added), or lets the user choose the lens; three switches for
 * distortion, colour fringes and vignetting.
 */
final class LensProfileControl extends VBox {

    private final float[] block;
    private final Consumer<float[]> onChange;
    private final Path photo;

    private final Label info = new Label(I18n.t("lens.searching"));
    private final ComboBox<LensDatabase.Lens> lensBox = new ComboBox<>();
    private final CheckBox use = new CheckBox(I18n.t("lens.use"));
    private final CheckBox dist = new CheckBox(I18n.t("lens.distortion"));
    private final CheckBox tca = new CheckBox(I18n.t("lens.tca"));
    private final CheckBox vig = new CheckBox(I18n.t("lens.vignetting"));
    private final Button auto = new Button(I18n.t("lens.auto"), new FontIcon("fa-magic"));

    private LensDatabase db;
    private LensExif exif = LensExif.NONE;
    private LensDatabase.Camera camera;
    private boolean updating;
    private final boolean autoSearch;

    /**
     * @param values the block of values (LensProfile layout)
     * @param photo the original photo (EXIF data)
     * @param autoSearch search the lens at once (a newly added tool; older
     * photos are not changed just by showing the tool)
     * @param onChange receives the new block
     */
    LensProfileControl(float[] values, Path photo, boolean autoSearch, Consumer<float[]> onChange) {
        super(4);
        this.autoSearch = autoSearch;
        this.block = values.clone();
        this.photo = photo;
        this.onChange = onChange;
        info.setWrapText(true);
        info.setTextFill(Color.web("#9f9f9f"));
        lensBox.setMaxWidth(Double.MAX_VALUE);
        lensBox.setVisibleRowCount(16);
        lensBox.setPromptText(I18n.t("lens.choose"));
        lensBox.setCellFactory(l -> new LensCell());
        lensBox.setButtonCell(new LensCell());
        HBox.setHgrow(lensBox, Priority.ALWAYS);
        auto.setTooltip(new Tooltip(I18n.t("lens.autoTip")));
        HBox row = new HBox(5, lensBox, auto);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox switches = new HBox(10, dist, tca, vig);
        use.setSelected(values[LensProfile.ON] != 0);
        dist.setSelected(values[LensProfile.USE_DIST] != 0);
        tca.setSelected(values[LensProfile.USE_TCA] != 0);
        vig.setSelected(values[LensProfile.USE_VIG] != 0);
        getChildren().addAll(new Label(I18n.t("tool.param.lensProfile")), info, row, use, switches);
        setDisable(true);

        use.selectedProperty().addListener((o, a, b) -> set(LensProfile.ON, b));
        dist.selectedProperty().addListener((o, a, b) -> set(LensProfile.USE_DIST, b));
        tca.selectedProperty().addListener((o, a, b) -> set(LensProfile.USE_TCA, b));
        vig.selectedProperty().addListener((o, a, b) -> set(LensProfile.USE_VIG, b));
        lensBox.valueProperty().addListener((o, a, lens) -> {
            if (!updating && lens != null) {
                choose(lens);
            }
        });
        auto.setOnAction(e -> automatic(true));
        load();
    }

    /** Reads the EXIF data and the database in the background. */
    private void load() {
        Thread t = new Thread(() -> {
            LensExif e = LensExif.read(photo);
            LensDatabase d = LensDatabase.get();
            LensDatabase.Camera c = d.findCamera(e.make(), e.model());
            List<LensDatabase.Lens> choices = d.choices(c);
            Platform.runLater(() -> {
                db = d;
                exif = e;
                camera = c;
                updating = true;
                lensBox.getItems().setAll(choices);
                LensDatabase.Lens current = block[LensProfile.ON] != 0 || block[LensProfile.SEARCHED] != 0
                        ? d.byHash(LensProfile.hash(block, 0)) : null;
                lensBox.setValue(current);
                updating = false;
                setDisable(false);
                if (block[LensProfile.SEARCHED] == 0 && autoSearch) {
                    automatic(false);
                } else {
                    showInfo(current, block[LensProfile.ON] != 0);
                }
            });
        }, "lens-profile");
        t.setDaemon(true);
        t.start();
    }

    /** Finds the lens of the photo; asked = the user pressed the button. */
    private void automatic(boolean asked) {
        LensDatabase.Lens lens = db.findLens(camera, exif.lensMake(), exif.lensModel());
        if (lens == null) {
            block[LensProfile.SEARCHED] = 1;
            if (asked) {
                block[LensProfile.ON] = 0;
                updating = true;
                use.setSelected(false);
                lensBox.setValue(null);
                updating = false;
            }
            onChange.accept(block.clone());
            showInfo(null, false);
            return;
        }
        updating = true;
        lensBox.setValue(lens);
        updating = false;
        choose(lens);
    }

    private void choose(LensDatabase.Lens lens) {
        LensProfile p = db.resolve(lens, exif.focal(), exif.aperture(), camera == null ? 0 : camera.crop());
        p.toValues(block, 0);
        updating = true;
        use.setSelected(true);
        updating = false;
        onChange.accept(block.clone());
        showInfo(lens, true);
    }

    private void set(int index, boolean on) {
        if (updating) {
            return;
        }
        if (index == LensProfile.ON && on && block[LensProfile.REAL_FOCAL] <= 0) {
            // nothing chosen yet: search first
            automatic(true);
            return;
        }
        block[index] = on ? 1 : 0;
        onChange.accept(block.clone());
    }

    private void showInfo(LensDatabase.Lens lens, boolean on) {
        StringBuilder sb = new StringBuilder();
        sb.append(I18n.t("lens.camera")).append(": ");
        if (exif.model() != null) {
            sb.append(camera != null ? camera.maker() + " " + camera.model() : exif.model());
        } else {
            sb.append("–");
        }
        sb.append('\n').append(I18n.t("lens.lens")).append(": ")
                .append(exif.lensModel() != null ? exif.lensModel() : "–");
        if (exif.focal() > 0) {
            sb.append(String.format(" · %.0f mm", exif.focal()));
        }
        if (exif.aperture() > 0) {
            sb.append(String.format(" · f/%.1f", exif.aperture()));
        }
        if (lens == null && block[LensProfile.SEARCHED] == 0) {
            sb.append('\n').append(I18n.t("lens.pressAuto"));
        } else if (lens == null) {
            sb.append('\n').append(I18n.t("lens.notFound"));
        } else {
            sb.append('\n').append(I18n.t("lens.profile")).append(": ").append(lens.displayName());
            if (exif.focal() <= 0) {
                sb.append('\n').append(I18n.t("lens.noFocal"));
            }
        }
        info.setText(sb.toString());
        dist.setDisable(lens != null && lens.distortion().isEmpty());
        tca.setDisable(lens != null && lens.tca().isEmpty());
        vig.setDisable(lens != null && lens.vignetting().isEmpty());
    }

    private final class LensCell extends ListCell<LensDatabase.Lens> {

        @Override
        protected void updateItem(LensDatabase.Lens l, boolean empty) {
            super.updateItem(l, empty);
            if (empty || l == null) {
                setText(null);
                setOpacity(1);
            } else {
                setText(l.displayName());
                // lenses for another mount in grey
                setOpacity(db == null || db.fits(l, camera) ? 1 : 0.55);
            }
        }
    }
}
