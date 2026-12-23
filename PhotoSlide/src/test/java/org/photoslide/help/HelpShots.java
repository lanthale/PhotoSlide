package org.photoslide.help;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import java.util.prefs.Preferences;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.beans.property.StringProperty;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.print.Printer;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import org.controlsfx.control.GridCell;
import org.controlsfx.control.GridView;
import org.librawjava.LibrawImage;
import org.photoslide.App;
import org.photoslide.I18n;
import org.photoslide.MainViewController;
import org.photoslide.Utility;
import org.photoslide.ViewModule;
import org.photoslide.browserlighttable.MediaGridCellFactory;
import org.photoslide.composition.CollageModel;
import org.photoslide.composition.CollagePattern;
import org.photoslide.datamodel.FaceRegion;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.editormedia.FaceOverlay;
import org.photoslide.editortools.ToolStackView;
import org.photoslide.editortools.ZoneMapperControl;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.mask.Contour;
import org.photoslide.map.GeoEvent;
import org.photoslide.map.GeoPhoto;
import org.photoslide.preferences.RawDecoderSettingsFx;
import org.photoslide.preferences.RawSettingsStore;
import org.photoslide.print.PrintDialog;
import org.photoslide.search.SearchToolsDialog;

/**
 * Takes the pictures of the help: starts PhotoSlide with sample photos in the
 * language of the JVM, opens the modules one after the other and saves each
 * with the marks of its legend. Run it for both languages with
 *
 * <pre>
 * mvn -Phelp-shots test-compile -Dhelp.photos=folder
 * </pre>
 *
 * The folder has one folder per event. PhotoSlide works on a copy of it with
 * its own settings and its own data folder; it does not start without them,
 * so that the settings and photos of the user stay as they are.
 */
public final class HelpShots {

    private static final double WIDTH = 1512;
    private static final double HEIGHT = 900;
    /** pixels per point: sharp text, 1600 pixels for the whole window */
    private static final double SCALE = 1600 / WIDTH;
    /** parts of the window and dialogs up to this width are shown larger */
    private static final double SMALL = 900;
    private static final double SMALL_SCALE = 1.5;
    private static final float QUALITY = 0.88f;
    private static final long TIMEOUT_MILLIS = 60_000;

    /** the sample events, in the order of the tree */
    private static final int DOLOMITES = 0;
    private static final int LISBON = 1;
    private static final int MUSEUM = 2;

    private static Path out;
    private static MainViewController main;
    private static Stage stage;
    private static Path rawSample;
    /** how the name of the temporary folder ends (long paths are shortened before it) */
    private static String folderName;
    private static boolean failed;

    private HelpShots() {
    }

    /** @param args folder with the sample photos, folder for the pictures, names of the shots to take (none = all) */
    public static void main(String[] args) throws Exception {
        String data = System.getProperty("photoslide.appdata");
        if (data == null || !MemoryPreferences.active() || !Path.of(Utility.getAppData()).equals(Path.of(data))) {
            throw new IllegalStateException("Needs its own settings and data folder, see the class comment");
        }
        out = Path.of(args[1], I18n.locale().getLanguage().equals("de") ? "de" : "en");
        Files.createDirectories(out);
        Path photos = temporaryFolder().resolve(I18n.locale().getLanguage().equals("de") ? "Fotos" : "Photos");
        folderName = photos.getParent().getFileName().toString();
        folderName = folderName.substring(folderName.length() - 5) + "/";
        copy(Path.of(args[0]), photos);
        // the folder "raw" has the sample of the RAW settings, it is not an event
        Path raw = photos.resolve("raw");
        if (Files.isDirectory(raw)) {
            Path samples = Files.move(raw, photos.resolveSibling("raw"));
            try (Stream<Path> files = Files.list(samples)) {
                rawSample = files.findFirst().orElseThrow();
            }
        }
        Preferences p = Preferences.userRoot().node("PhotoSlide");
        p.put("URL0", photos.toString());
        p.put("INDEX0", photos.toString());
        p.putBoolean("MAXIMIZED", false);
        p.putDouble("Window_Position_X", 60);
        p.putDouble("Window_Position_Y", 40);
        p.putDouble("Window_Width", WIDTH);
        p.putDouble("Window_Height", HEIGHT);
        List<String> wanted = List.of(args).subList(2, args.length);
        Thread t = new Thread(() -> {
            int status = 0;
            try {
                run(wanted);
                status = failed ? 1 : 0;
            } catch (Throwable ex) {
                ex.printStackTrace();
                status = 1;
            }
            // the copy of the photos is not needed any more
            deleteTree(photos.getParent());
            Runtime.getRuntime().halt(status);
        }, "helpShots");
        t.setDaemon(true);
        t.start();
        App.main(new String[0]);
    }

    /** A short path: the browser shows it above the events. */
    private static Path temporaryFolder() throws IOException {
        Path tmp = Path.of("/tmp");
        return Files.isDirectory(tmp) ? Files.createTempDirectory(tmp.toRealPath(), "ps")
                : Files.createTempDirectory("ps");
    }

    private interface Script {

        void run() throws Exception;
    }

    private record Shot(String name, Script script) {
    }

    private static void run(List<String> wanted) throws Exception {
        until("the main window", () -> {
            main = (MainViewController) staticField(App.class, "mainController");
            stage = (Stage) staticField(App.class, "primaryStage");
            return main != null && stage != null && stage.isShowing();
        });
        for (Shot s : List.of(
                new Shot("overview", HelpShots::overview),
                new Shot("lighttable", HelpShots::lighttable),
                new Shot("collections", HelpShots::collections),
                new Shot("metadata", HelpShots::metadata),
                new Shot("faces", HelpShots::faces),
                new Shot("editor", HelpShots::editor),
                new Shot("diagrams", HelpShots::diagrams),
                new Shot("tools", HelpShots::tools),
                new Shot("tool-zones", HelpShots::zones),
                new Shot("selection", HelpShots::selection),
                new Shot("tool-relight", HelpShots::toolRelight),
                new Shot("tool-spot", HelpShots::toolSpot),
                new Shot("tool-lens", HelpShots::toolLens),
                new Shot("crop", HelpShots::crop),
                new Shot("quick-develop", HelpShots::quickDevelop),
                new Shot("stack", HelpShots::stack),
                new Shot("bookmarks", HelpShots::bookmarks),
                new Shot("export", HelpShots::export),
                new Shot("print", HelpShots::print),
                new Shot("search", HelpShots::search),
                new Shot("raw-settings", HelpShots::rawSettings),
                new Shot("map-2d", HelpShots::map2d),
                new Shot("map-event", HelpShots::mapEvent),
                new Shot("collage", HelpShots::collage),
                new Shot("collage-layout", HelpShots::collageLayout),
                new Shot("slideshow", HelpShots::slideshow),
                new Shot("slideshow-title", HelpShots::slideshowTitle),
                new Shot("movie", HelpShots::movie))) {
            if (wanted.isEmpty() || wanted.contains(s.name())) {
                try {
                    s.script().run();
                    System.out.println("picture " + s.name());
                } catch (Exception ex) {
                    // the others are taken anyway
                    System.out.println("NO PICTURE " + s.name());
                    ex.printStackTrace();
                    failed = true;
                }
                fx(() -> {
                    popups().forEach(Window::hide);
                    return null;
                });
            }
        }
    }

    // ------------------------------------------------------------------
    // the pictures
    // ------------------------------------------------------------------
    private static void overview() throws Exception {
        openPhoto(DOLOMITES, 0);
        Object light = field(main, "lighttablePaneController");
        Marks m = new Marks();
        fx(() -> {
            m.add(1, field(main, "editButton"), 1, 1.15);
            m.add(2, field(main, "shareButton"), 0.5, 1.25);
            m.add(3, field(main, "searchButton"), 0.5, 1.25);
            m.add(4, field(main, "leftPane"), 0.5, 0.35);
            m.add(5, field(main, "rightPane"), 0.5, 0.35);
            return null;
        });
        save("overview", stage.getScene().getRoot(), m);
    }

    private static void collections() throws Exception {
        openPhoto(DOLOMITES, 0);
        Object c = field(main, "collectionsPaneController");
        Marks m = new Marks();
        fx(() -> {
            Accordion trees = field(c, "accordionPane");
            m.add(1, field(c, "plusButton"), -0.4, 0.5);
            m.add(2, field(c, "menuButton"), 0.5, -0.4);
            m.add(3, trees, 1, 0.018);
            m.add(4, tree(trees), 0.75, 0.06);
            return null;
        });
        save("collections", field(main, "leftPane"), m);
    }

    private static void metadata() throws Exception {
        openPhoto(DOLOMITES, 1);
        Object meta = field(main, "metadataPaneController");
        boolean de = I18n.locale().getLanguage().equals("de");
        fx(() -> {
            HelpShots.<TextField>field(meta, "captionTextField").setText(de ? "Langkofel vom Sellajoch" : "Sassolungo from Passo Sella");
            HelpShots.<TextField>field(meta, "creatorTextField").setText("Anna Berger");
            HelpShots.<TextField>field(meta, "copyrightTextField").setText("© 2023 Anna Berger");
            TextField add = field(meta, "addKeywordTextField");
            for (String word : de ? List.of("Berge", "Dolomiten", "Schnee") : List.of("Mountains", "Dolomites", "Snow")) {
                add.setText(word);
                add.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
                add.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, false, false, false, false));
            }
            return null;
        });
        settle();
        Marks m = new Marks();
        fx(() -> {
            m.add(1, field(meta, "captionTextField"), 0.95, 0.5);
            m.add(2, field(meta, "creatorTextField"), 0.95, 0.5);
            m.add(3, field(meta, "keywordText"), 0.95, 0.5);
            m.add(4, field(meta, "gpsPlace"), 0.95, 0.5);
            m.add(5, field(meta, "metadataPane"), 0.95, 0.5);
            return null;
        });
        save("metadata", field(main, "rightPane"), m);
    }

    private static void quickDevelop() throws Exception {
        openPhoto(DOLOMITES, 3);
        Object meta = field(main, "metadataPaneController");
        fx(() -> {
            HelpShots.<Accordion>field(meta, "accordionPane").setExpandedPane(field(meta, "quickDevPane"));
            return null;
        });
        settle();
        fx(() -> {
            HelpShots.<Slider>field(meta, "exposureSlider").setValue(0.5);
            HelpShots.<Slider>field(meta, "vibranceSlider").setValue(20);
            return null;
        });
        settle();
        save("quick-develop", field(main, "rightPane"), new Marks());
        fx(() -> {
            HelpShots.<Accordion>field(meta, "accordionPane").setExpandedPane(field(meta, "keywordsPane"));
            return null;
        });
        settle();
    }

    private static void faces() throws Exception {
        openPhoto(MUSEUM, 0);
        columns(0.1, 0.87);
        Object light = field(main, "lighttablePaneController");
        fx(() -> {
            ((ButtonBase) field(light, "facesButton")).fire();
            return null;
        });
        FaceOverlay overlay = field(light, "faceOverlay");
        until("a face", () -> !overlay.getFaces().isEmpty());
        settle();
        Marks m = new Marks();
        fx(() -> {
            FaceRegion face = overlay.getFaces().get(0);
            Node photo = field(light, "imageView");
            m.add(1, field(light, "facesButton"), 0.5, 1.1);
            m.add(2, photo, face.x() + face.w() * 1.25, face.y() + face.h() / 2);
            m.add(3, field(light, "faceBar"), 0, 0.5);
            return null;
        });
        save("faces", stage.getScene().getRoot(), m);
        fx(() -> {
            ((ButtonBase) field(light, "facesButton")).fire();
            return null;
        });
    }

    private static void stack() throws Exception {
        openPhoto(LISBON, 1);
        Object light = field(main, "lighttablePaneController");
        MediaGridCellFactory factory = field(light, "factory");
        Button stack = field(light, "stackButton");
        MediaFile top = fx(() -> {
            photos().subList(2, 4).forEach(c -> factory.getSelectionModel().add(c.getItem()));
            MediaFile first = factory.getSelectionModel().getSelection().iterator().next();
            stack.fire();
            return first;
        });
        until("the stack", () -> top.isStacked() && photos().stream().anyMatch(c -> c.getItem() == top));
        settle();
        fx(() -> {
            GridCell<MediaFile> cell = photos().stream().filter(c -> c.getItem() == top).findFirst().orElseThrow();
            factory.handleStackButtonAction(top.getStackName(), cell);
            return null;
        });
        Window popup = popup("the photos of the stack");
        settle();
        Marks m = new Marks();
        fx(() -> {
            List<GridCell<MediaFile>> cells = cells(popup.getScene().getRoot());
            m.add(1, cells.get(0), 0.12, 0.12);
            m.add(2, cells.get(1), 0.12, 0.12);
            return null;
        });
        save("stack", popup.getScene().getRoot(), m);
    }

    private static void editor() throws Exception {
        openEditor(DOLOMITES, 1);
        addTool("exposure");
        addTool("hueSaturation");
        select("histogram");
        settle();
        Marks m = new Marks();
        fx(() -> {
            m.add(1, field(main, "leftPane"), 0.9, 0.35);
            m.add(2, field(field(main, "editorMediaViewPaneController"), "editorToolBar"), 0.6, 0.9);
            m.add(3, field(main, "middlePane"), 0.5, 0.5);
            m.add(4, field(field(main, "editorToolsPaneController"), "diagramTabs"), 0.06, 0.8);
            m.add(5, field(field(main, "editorToolsPaneController"), "titlePaneBox"), 0.06, 0.75);
            return null;
        });
        save("editor", stage.getScene().getRoot(), m);
    }

    private static void diagrams() throws Exception {
        openEditor(DOLOMITES, 1);
        select("histogram");
        settle();
        save("diagrams", field(field(main, "editorToolsPaneController"), "diagramTabs"), new Marks());
    }

    private static void tools() throws Exception {
        openEditor(DOLOMITES, 4);
        ToolStackView stack = field(field(main, "editorToolsPaneController"), "toolStack");
        AbstractImageFilter tool = addTool("exposure");
        settle();
        Marks m = new Marks();
        fx(() -> {
            TitledPane pane = find(stack.node(), TitledPane.class);
            Parent header = (Parent) pane.getGraphic();
            m.add(1, stack.addButton(), 0, 0.5);
            m.add(2, header.getChildrenUnmodifiable().get(0), 0.5, 1.4);
            m.add(3, header.getChildrenUnmodifiable().get(5), 0.5, -0.3);
            m.add(4, find((Parent) pane.getContent(), Slider.class), 0.75, -0.4);
            m.add(5, find((Parent) pane.getContent(), ComboBox.class), 0, 0.5);
            return null;
        });
        save("tools", field(main, "rightPane"), m);
    }

    private static void selection() throws Exception {
        openEditor(DOLOMITES, 2);
        AbstractImageFilter tool = addTool("exposure");
        Object media = field(main, "editorMediaViewPaneController");
        fx(() -> invoke(field(media, "selectionTools"), "addBox", new Class<?>[]{double[].class, boolean.class},
                new double[]{250, 950, 1750, 1650}, true));
        settle();
        ToolStackView stack = field(field(main, "editorToolsPaneController"), "toolStack");
        Marks m = new Marks();
        fx(() -> {
            m.add(1, field(field(media, "selectionTools"), "selectButton"), 0.5, 1.1);
            m.add(2, field(media, "editorImageView"), 0.42, 0.59);
            String actsOn = I18n.t("tools.actsOn");
            Node label = stack.node().lookupAll(".label").stream()
                    .filter(n -> n instanceof Labeled l && l.getText() != null && l.getText().startsWith(actsOn)).findFirst().orElse(null);
            m.add(3, label != null ? label : stack.node(), 0, 0.5);
            return null;
        });
        save("selection", stage.getScene().getRoot(), m);
    }

    private static void toolRelight() throws Exception {
        openEditor(DOLOMITES, 6);
        addTool("relight");
        ToolStackView stack = field(field(main, "editorToolsPaneController"), "toolStack");
        fx(() -> {
            // the full effect is too strong for this photo: less opacity, the last slider
            stack.node().lookupAll(".slider").stream().reduce((a, b) -> b).map(Slider.class::cast).orElseThrow().setValue(45);
            return null;
        });
        settle();
        save("tool-relight", stage.getScene().getRoot(), new Marks());
    }

    private static void toolSpot() throws Exception {
        openEditor(LISBON, 6);
        AbstractImageFilter tool = addTool("spot");
        ToolStackView stack = field(field(main, "editorToolsPaneController"), "toolStack");
        fx(() -> {
            org.photoslide.imageops.mask.Region r = tool.getRegion();
            for (double[] c : new double[][]{{620, 260}, {1250, 420}, {1820, 230}}) {
                r = r.with(Contour.circle(c[0], c[1], 55, 33).withSource(c[0] + 140, c[1]));
            }
            stack.applyRegion(tool, r);
            return null;
        });
        settle();
        save("tool-spot", stage.getScene().getRoot(), new Marks());
    }

    private static void toolLens() throws Exception {
        openEditor(DOLOMITES, 7);
        addTool("lensCorrection");
        settle();
        save("tool-lens", field(main, "rightPane"), new Marks());
    }

    private static void crop() throws Exception {
        openEditor(DOLOMITES, 0);
        Object view = field(field(main, "editorMediaViewPaneController"), "viewTools");
        ToggleButton crop = field(view, "crop");
        fx(() -> {
            crop.fire();
            return null;
        });
        settle();
        fx(() -> {
            HelpShots.<ComboBox<String>>field(view, "aspect").getSelectionModel().select("16:9");
            return null;
        });
        settle();
        save("crop", field(main, "middlePane"), new Marks());
        fx(() -> {
            crop.fire();
            return null;
        });
        settle();
    }

    private static void bookmarks() throws Exception {
        openPhoto(DOLOMITES, 0);
        fx(() -> {
            photos().subList(0, 5).forEach(c -> main.bookmarkMediaFile(c.getItem()));
            ((ButtonBase) field(main, "bookmarksBoardButton")).fire();
            return null;
        });
        Window popup = popup("the bookmarks");
        settle();
        Marks m = new Marks();
        fx(() -> {
            Parent menu = field(field(main, "bookmarksController"), "menuBox");
            for (int i = 0; i < 4; i++) {
                m.add(i + 1, menu.getChildrenUnmodifiable().get(i), 0.5, 1.1);
            }
            return null;
        });
        save("bookmarks", popup.getScene().getRoot(), m);
    }

    private static void export() throws Exception {
        openPhoto(DOLOMITES, 0);
        Platform.runLater(() -> ((ButtonBase) field(main, "exportButton")).fire());
        Window dialog = popup("the export dialog");
        settle();
        DialogPane pane = (DialogPane) dialog.getScene().getRoot();
        Marks m = new Marks();
        fx(() -> {
            ((TextField) pane.lookup("#outputDirText")).setText("/Users/anna/" + (I18n.locale().getLanguage().equals("de") ? "Bilder" : "Pictures"));
            m.add(1, pane.lookup("#outputDirText"), 0.9, 0.5);
            m.add(2, pane.lookup("#qualitySlider"), 1.42, 0.5);
            m.add(3, pane.lookup("#exportSelectedBox"), 1.12, 0.5);
            m.add(4, pane.lookup("#replaceTitleBox"), -0.12, 0.5);
            return null;
        });
        save("export", pane, m);
    }

    private static void print() throws Exception {
        openPhoto(DOLOMITES, 0);
        Platform.runLater(() -> invoke(main, "printMediaAction", new Class<?>[]{ActionEvent.class}, (Object) null));
        Window dialog = popup("the print dialog");
        Object print = fx(() -> HelpShots.<PrintDialog>field(main, "printDialog").getController());
        settle();
        fx(() -> {
            // not the name of the printer of this computer
            HelpShots.<ComboBox<Printer>>field(print, "printerCombo").setButtonCell(new ListCell<>() {
                @Override
                protected void updateItem(Printer item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(I18n.locale().getLanguage().equals("de") ? "Fotodrucker" : "Photo printer");
                }
            });
            return null;
        });
        settle();
        Marks m = new Marks();
        fx(() -> {
            m.add(1, field(print, "printerCombo"), 1.08, 0.5);
            m.add(2, field(print, "fitPageButton"), 1.9, 0.5);
            m.add(3, field(print, "ppiLabel"), 1, 0.5);
            m.add(4, field(print, "clearProfileButton"), 1.9, 0.5);
            m.add(5, field(print, "previewPane"), 0.5, 0.5);
            return null;
        });
        save("print", dialog.getScene().getRoot(), m);
    }

    private static void search() throws Exception {
        openPhoto(DOLOMITES, 0);
        Platform.runLater(() -> ((ButtonBase) field(main, "searchButton")).fire());
        Window dialog = popup("the search");
        Object search = fx(() -> HelpShots.<SearchToolsDialog>field(main, "searchDialog").getController());
        fx(() -> {
            HelpShots.<TextField>field(search, "searchTextField").setText("DOL_");
            return null;
        });
        until("the results", () -> !((List<?>) field(search, "fullMediaList")).isEmpty()
                && HelpShots.<Node>field(search, "toolbar").isVisible());
        settle();
        fx(() -> {
            click(cells(field(search, "searchResultVBox")).get(1), 0.5, 0.5);
            return null;
        });
        settle();
        Marks m = new Marks();
        fx(() -> {
            m.add(1, field(search, "searchTextField"), 0.6, 0.5);
            m.add(2, field(search, "searchResultVBox"), 0.03, 0.2);
            m.add(3, HelpShots.<Parent>field(search, "toolbar").getChildrenUnmodifiable().get(2), 1.4, 0.5);
            return null;
        });
        save("search", dialog.getScene().getRoot(), m);
    }

    private static void rawSettings() throws Exception {
        FXMLLoader loader = new FXMLLoader(HelpShots.class.getResource("/org/photoslide/fxml/RawSettingsLab.fxml"), I18n.bundle());
        Window window = fx(() -> {
            Scene scene = new Scene(loader.load());
            for (String css : List.of("MainView", "RawSettingsLab")) {
                scene.getStylesheets().add(HelpShots.class.getResource("/org/photoslide/css/" + css + ".css").toExternalForm());
            }
            Stage s = new Stage();
            s.setScene(scene);
            s.show();
            return s;
        });
        Object lab = loader.getController();
        fx(() -> {
            HelpShots.<TreeView<String>>field(lab, "settingsTree").getSelectionModel().select(1);
            // as after the file dialog
            String camera = new LibrawImage(rawSample.toString(), new ConcurrentHashMap<>()).getCameraMaker();
            set(lab, "sampleFile", rawSample);
            HelpShots.<Label>field(lab, "fileLabel").setText(rawSample.getFileName().toString());
            HelpShots.<StringProperty>field(lab, "cameraKey").set(camera);
            HelpShots.<Label>field(lab, "cameraLabel").setText(camera);
            HelpShots.<Node>field(lab, "imageBox").setVisible(true);
            HelpShots.<Node>field(lab, "imageBox").setManaged(true);
            RawSettingsStore.saveProfile(camera, RawDecoderSettingsFx.defaults());
            invoke(lab, "selectAndApplyProfile", new Class<?>[]{String.class}, camera);
            invoke(lab, "decodeReference", new Class<?>[0]);
            invoke(lab, "decodePreview", new Class<?>[0]);
            return null;
        });
        until("the sample", () -> HelpShots.<ImageView>field(lab, "previewView").getImage() != null
                && HelpShots.<ImageView>field(lab, "referenceView").getImage() != null);
        settle();
        Marks m = new Marks();
        fx(() -> {
            m.add(1, window.getScene().getRoot().lookup("#openButton"), 0, 1);
            m.add(2, field(lab, "imageBox"), 0.5, 0.5);
            m.add(3, field(lab, "settingsBox"), 0.5, 0.05);
            m.add(4, field(lab, "profileList"), 0.8, 0.1);
            return null;
        });
        save("raw-settings", window.getScene().getRoot(), m);
    }

    private static Object openMap() throws Exception {
        fx(() -> {
            ((MenuItem) field(main, "mapMenuItem")).fire();
            return null;
        });
        until("the map module", () -> module("MapView.fxml") != null);
        Object map = module("MapView.fxml");
        // the index is filled in the background after the start
        long end = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (fx(() -> HelpShots.<List<GeoEvent>>field(map, "events").stream().mapToInt(e -> e.getPhotos().size()).sum()) < 16
                && System.currentTimeMillis() < end) {
            fx(() -> {
                ((ButtonBase) field(map, "refreshButton")).fire();
                return null;
            });
            Thread.sleep(1000);
        }
        return map;
    }

    private static GeoEvent dolomites(Object map) {
        return HelpShots.<List<GeoEvent>>field(map, "events").stream()
                .filter(e -> e.getName().contains("Dolomiti")).findFirst().orElseThrow();
    }

    private static Point2D onMap(Object map2D, double lat, double lon) {
        Node layer = field(map2D, "layer");
        return layer.localToScene((Point2D) invoke(layer, "getMapPoint", new Class<?>[]{double.class, double.class}, lat, lon));
    }

    private static void map2d() throws Exception {
        Object map = openMap();
        Object map2D = field(map, "map2D");
        fx(() -> {
            invoke(map2D, "fitEvent", new Class<?>[]{GeoEvent.class}, dolomites(map));
            return null;
        });
        settle();
        settle();                                         // the tiles come from the network
        Marks m = new Marks();
        fx(() -> {
            GeoEvent e = dolomites(map);
            Point2D flag = onMap(map2D, e.getFlagLat(), e.getFlagLon());
            GeoPhoto east = e.getPhotos().stream().max((a, b) -> Double.compare(a.lon(), b.lon())).orElseThrow();
            Point2D dot = onMap(map2D, east.lat(), east.lon());
            m.add(1, field(map, "view2DButton"), -0.1, 0.5);
            m.at(2, flag.getX() - 22, flag.getY() - 22);
            m.at(3, dot.getX() + 22, dot.getY());
            m.add(4, stage.getScene().getRoot().lookupAll(".button").stream()
                    .filter(n -> n instanceof Labeled l && I18n.t("mapView.fitAllShort").equals(l.getText())).findFirst().orElseThrow(), -0.15, 0.5);
            return null;
        });
        save("map-2d", stage.getScene().getRoot(), m);
    }

    private static void mapEvent() throws Exception {
        Object map = openMap();
        fx(() -> {
            GeoEvent e = dolomites(map);
            Node owner = field(map, "map2D");
            Point2D p = stage.getScene().getRoot().localToScreen(onMap(owner, e.getFlagLat(), e.getFlagLon()));
            invoke(map, "showEvent", new Class<?>[]{GeoEvent.class, Node.class, Point2D.class}, e, owner, p);
            return null;
        });
        Window popup = popup("the photos of the event");
        settle();
        Marks m = new Marks();
        fx(() -> {
            Parent box = (Parent) find(popup.getScene().getRoot(), GridView.class).getParent();
            m.add(1, box.getChildrenUnmodifiable().get(0), 1.04, 0.5);
            m.add(2, box.getChildrenUnmodifiable().get(2), 0.5, 0.5);
            m.add(3, find((Parent) box.getChildrenUnmodifiable().get(3), Button.class), 0, 0.5);
            return null;
        });
        save("map-event", popup.getScene().getRoot(), m);
    }

    private static Object openCollage() throws Exception {
        fx(() -> {
            ((MenuItem) field(main, "compositionMenuItem")).fire();
            return null;
        });
        until("the collage module", () -> module("CompositionView.fxml") != null);
        Object collage = module("CompositionView.fxml");
        Accordion trees = field(collage, "treeAccordion");
        until("the tree", () -> firstEvent(trees) != null);
        CollageModel model = fx(() -> (CollageModel) invoke(collage, "model", new Class<?>[0]));
        if (!model.items.isEmpty()) {
            return collage;
        }
        fx(() -> {
            tree(trees).getSelectionModel().select(firstEvent(trees));
            return null;
        });
        List<MediaFile> media = field(collage, "photos");
        until("the photos", () -> media.size() >= 6);
        fx(() -> {
            Node canvas = field(collage, "canvas");
            invoke(canvas, "addPhotos", new Class<?>[]{List.class, double.class, double.class},
                    media.subList(0, 6).stream().map(f -> f.getPathStorage().toString()).toList(), 0.5, 0.5);
            model.pattern = CollagePattern.GRID;
            model.template = null;
            invoke(collage, "arrange", new Class<?>[]{List.class}, new ArrayList<>(model.items));
            return null;
        });
        settle();
        return collage;
    }

    private static void collage() throws Exception {
        Object collage = openCollage();
        Marks m = new Marks();
        fx(() -> {
            invoke(field(collage, "canvas"), "clearSelection", new Class<?>[0]);
            invoke(field(collage, "canvas"), "refresh", new Class<?>[0]);
            m.add(1, field(collage, "treeAccordion"), 0.5, 0.35);
            m.add(2, field(collage, "photosPane"), 0.5, 0.3);
            m.add(3, field(collage, "gapSpinner"), 0.5, 1.45);
            m.add(4, field(collage, "canvasPane"), 0.5, 0.5);
            m.add(5, field(collage, "saveButton"), 1, 1.2);
            return null;
        });
        save("collage", stage.getScene().getRoot(), m);
    }

    private static void collageLayout() throws Exception {
        Object collage = openCollage();
        Platform.runLater(() -> ((ButtonBase) field(collage, "arrangeButton")).fire());
        Window dialog = popup("the layouts");
        settle();
        save("collage-layout", dialog.getScene().getRoot(), new Marks());
    }

    private static void slideshowTitle() throws Exception {
        Object show = openSlideshow();
        Platform.runLater(() -> ((ButtonBase) field(show, "titleButton")).fire());
        Window dialog = popup("the title");
        settle();
        save("slideshow-title", dialog.getScene().getRoot(), new Marks());
    }

    private static void movie() throws Exception {
        Object show = openSlideshow();
        Platform.runLater(() -> ((ViewModule) show).export());
        Window dialog = popup("the movie dialog");
        settle();
        save("movie", dialog.getScene().getRoot(), new Marks());
    }

    private static void lighttable() throws Exception {
        openPhoto(DOLOMITES, 0);
        columns(0.1, 0.87);                               // the whole toolbar
        settle();
        Object light = field(main, "lighttablePaneController");
        Marks m = new Marks();
        fx(() -> {
            m.add(1, field(light, "stackPane"), 0.5, 0.12);
            m.add(2, field(light, "detailToolbar"), 0.5, 0.5);
            m.add(3, field(light, "imageGridPane"), 0.5, 0.3);
            m.add(4, field(light, "sortOrderComboBox"), 1, 0.5);
            return null;
        });
        save("lighttable", stage.getScene().getRoot(), m);
    }

    private static void zones() throws Exception {
        openEditor(DOLOMITES, 5);
        Object tools = field(main, "editorToolsPaneController");
        Object stack = field(tools, "toolStack");
        fx(() -> {
            String zones = I18n.t("tool.zones");
            MenuItem add = ((org.photoslide.editortools.ToolStackView) stack).addButton().getItems().stream()
                    .filter(i -> i.getText().equals(zones)).findFirst().orElseThrow();
            add.fire();
            TabPane tabs = field(tools, "diagramTabs");
            tabs.getSelectionModel().select(HelpShots.<Tab>field(tools, "zoneFinderTab"));
            return null;
        });
        settle();
        ZoneMapperControl mapper = fx(() -> find(stage.getScene().getRoot(), ZoneMapperControl.class));
        fx(() -> {
            // the shadows brighter, the bright zones held
            drag(mapper, 4.5 / 16, 0.62);
            drag(mapper, 11.5 / 16, 0.27);
            return null;
        });
        settle();
        Marks m = new Marks();
        fx(() -> {
            m.add(1, mapper, 0.72, 0.8);
            m.add(2, mapper, 4.5 / 16, 0.38);
            m.add(3, field(tools, "diagramTabs"), 0.85, 0.12);
            return null;
        });
        save("tool-zones", stage.getScene().getRoot(), m);
    }

    private static Object openSlideshow() throws Exception {
        fx(() -> {
            ((MenuItem) field(main, "slideshowMenuItem")).fire();
            return null;
        });
        until("the slideshow module", () -> module("SlideshowView.fxml") != null);
        Object show = module("SlideshowView.fxml");
        Accordion trees = field(show, "treeAccordion");
        until("the tree", () -> firstEvent(trees) != null);
        if (!((List<?>) field(show, "media")).isEmpty()) {
            return show;
        }
        fx(() -> {
            tree(trees).getSelectionModel().select(firstEvent(trees));
            return null;
        });
        until("the slides", () -> !((List<?>) field(show, "media")).isEmpty());
        settle();
        return show;
    }

    private static void slideshow() throws Exception {
        Object show = openSlideshow();
        Accordion trees = field(show, "treeAccordion");
        Marks m = new Marks();
        fx(() -> {
            m.add(1, trees, 0.5, 0.35);
            m.add(2, field(show, "showsButton"), 0.5, 1.2);
            m.add(3, field(show, "secondsSpinner"), 0.5, 1.45);
            m.add(4, field(show, "gridPane"), 0.5, 0.45);
            m.add(5, field(show, "previewButton"), 1, 1.2);
            return null;
        });
        save("slideshow", stage.getScene().getRoot(), m);
    }

    // ------------------------------------------------------------------
    // steps
    // ------------------------------------------------------------------
    /** Shows an event in the browser and selects one of its photos. */
    private static void openPhoto(int event, int photo) throws Exception {
        fx(() -> {
            ((ButtonBase) field(main, "browseButton")).fire();
            return null;
        });
        Accordion trees = field(field(main, "collectionsPaneController"), "accordionPane");
        // the pane of the collection opens after its tree is filled
        until("the collection", () -> firstEvent(trees) != null && isShown(tree(trees)));
        String folder = fx(() -> {
            TreeItem<Object> item = tree(trees).getRoot().getChildren().get(event);
            tree(trees).getSelectionModel().select(item);
            click(tree(trees), 0.3, 0.05);
            return item.getValue().toString();
        });
        columns();
        until("the thumbnails", () -> photos().size() > photo
                && photos().get(photo).getItem().getPathStorage().getParent().endsWith(folder));
        settle();
        fx(() -> {
            click(photos().get(photo), 0.5, 0.5);
            return null;
        });
        settle();
    }

    private static void columns() throws Exception {
        columns(0.15, 0.81);
    }

    private static void columns(double left, double right) throws Exception {
        fx(() -> {
            HelpShots.<SplitPane>field(main, "splitPane").setDividerPositions(left, right);
            return null;
        });
    }

    private static void openEditor(int event, int photo) throws Exception {
        openPhoto(event, photo);
        MediaFile file = fx(() -> {
            MediaFile f = photos().get(photo).getItem();
            ((ButtonBase) field(main, "editButton")).fire();
            return f;
        });
        columns();
        until("the photo in the editor", () -> field(main, "editorToolsPaneController") != null
                && field(field(main, "editorToolsPaneController"), "selectedMediaFile") == file);
        select("histogram");
        settle();
    }

    /** @param name its key in messages.properties after "tool." */
    private static AbstractImageFilter addTool(String name) throws Exception {
        Object tools = field(main, "editorToolsPaneController");
        ToolStackView stack = field(tools, "toolStack");
        MediaFile file = field(tools, "selectedMediaFile");
        until("the tools", () -> !stack.addButton().isDisabled());
        AbstractImageFilter tool = fx(() -> {
            stack.addButton().getItems().stream().filter(i -> I18n.t("tool." + name).equals(i.getText()))
                    .findFirst().orElseThrow().fire();
            return (AbstractImageFilter) file.getFilterList().get(file.getFilterList().size() - 1);
        });
        settle();
        return tool;
    }

    /** Shows one of the diagrams above the tools. */
    private static void select(String diagram) throws Exception {
        fx(() -> {
            TabPane tabs = field(field(main, "editorToolsPaneController"), "diagramTabs");
            tabs.getSelectionModel().select(diagram.equals("histogram") ? 0 : 3);
            return null;
        });
    }

    private static List<GridCell<MediaFile>> photos() {
        return cells(field(field(main, "lighttablePaneController"), "imageGridPane"));
    }

    /** The cells of a grid with a photo, in their order. */
    @SuppressWarnings("unchecked")
    private static List<GridCell<MediaFile>> cells(Parent grid) {
        // the grid keeps cells that it does not show: each photo once
        Map<MediaFile, GridCell<MediaFile>> cells = new LinkedHashMap<>();
        grid.lookupAll(".grid-cell").stream()
                .filter(n -> n instanceof GridCell<?> c && c.getItem() instanceof MediaFile && isShown(c)
                        && c.isVisible() && c.getParent().isVisible())
                .map(n -> (GridCell<MediaFile>) n).sorted(Comparator.comparingInt(GridCell::getIndex))
                .forEach(c -> cells.putIfAbsent(c.getItem(), c));
        return List.copyOf(cells.values());
    }

    /** The windows beside the main window. */
    private static List<Window> popups() {
        return Window.getWindows().stream().filter(w -> w != stage && w.isShowing() && !(w instanceof Tooltip)).toList();
    }

    private static Window popup(String what) throws Exception {
        until(what, () -> !popups().isEmpty());
        return fx(() -> popups().get(0));
    }

    @SuppressWarnings("unchecked")
    private static TreeView<Object> tree(Accordion a) {
        for (TitledPane p : a.getPanes()) {
            if (p.getContent() instanceof TreeView<?> t) {
                return (TreeView<Object>) t;
            }
            if (p.getContent() instanceof Parent c && find(c, TreeView.class) != null) {
                return find(c, TreeView.class);
            }
        }
        return null;
    }

    private static TreeItem<Object> firstEvent(Accordion a) {
        TreeView<Object> t = tree(a);
        return t == null || t.getRoot() == null || t.getRoot().getChildren().isEmpty() ? null : t.getRoot().getChildren().get(0);
    }

    private static Object module(String fxml) {
        return ((java.util.Map<?, ?>) field(main, "moduleControllers")).get(fxml);
    }

    private static boolean isShown(Node n) {
        return n != null && n.getScene() != null && n.getBoundsInLocal().getWidth() > 0;
    }

    private static void click(Node n, double x, double y) {
        fire(n, MouseEvent.MOUSE_PRESSED, x, y);
        fire(n, MouseEvent.MOUSE_RELEASED, x, y);
        fire(n, MouseEvent.MOUSE_CLICKED, x, y);
    }

    /** Drags the zone at x (0..1) to the height y (0..1, from the top). */
    private static void drag(ZoneMapperControl mapper, double x, double y) {
        Node canvas = mapper.getChildrenUnmodifiable().get(0);
        fire(canvas, MouseEvent.MOUSE_PRESSED, x, y);
        fire(canvas, MouseEvent.MOUSE_RELEASED, x, y);
    }

    private static void fire(Node n, javafx.event.EventType<MouseEvent> type, double x, double y) {
        Bounds b = n.getBoundsInLocal();
        // an event gets the place in the window; it is converted for the node it is fired at
        javafx.geometry.Point2D at = n.localToScene(b.getMinX() + x * b.getWidth(), b.getMinY() + y * b.getHeight());
        javafx.geometry.Point2D s = n.getScene().getRoot().localToScreen(at);
        Event.fireEvent(n, new MouseEvent(type, at.getX(), at.getY(), s.getX(), s.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, true, null));
    }

    // ------------------------------------------------------------------
    // tools
    // ------------------------------------------------------------------
    /** Numbers and their places in the window. */
    private static final class Marks {

        private record Mark(int n, double x, double y) {
        }

        private final List<Mark> marks = new ArrayList<>();

        /** @param x place in the node, 0..1; more than 1 is beside it */
        void add(int n, Node node, double x, double y) {
            Bounds b = node.localToScene(node.getBoundsInLocal());
            at(n, b.getMinX() + x * b.getWidth(), b.getMinY() + y * b.getHeight());
        }

        /** at a place of the window */
        void at(int n, double x, double y) {
            marks.add(new Mark(n, x, y));
        }
    }

    private static void save(String name, Node node, Marks marks) throws Exception {
        Bounds[] area = new Bounds[1];
        BufferedImage shot = fx(() -> {
            hideFolder(node.getScene().getRoot());
            node.getScene().getRoot().applyCss();
            node.getScene().getRoot().layout();
            area[0] = node.localToScene(node.getBoundsInLocal());
            SnapshotParameters sp = new SnapshotParameters();
            double scale = area[0].getWidth() < SMALL ? SMALL_SCALE : SCALE;
            sp.setTransform(Transform.scale(scale, scale));
            // a popover has no background around its frame
            sp.setFill(node.getScene().getWindow() instanceof PopupWindow ? Color.rgb(60, 60, 60) : node.getScene().getFill());
            return SwingFXUtils.fromFXImage(node.snapshot(sp, null), null);
        });
        BufferedImage rgb = new BufferedImage(shot.getWidth(), shot.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(shot, 0, 0, null);
        g.dispose();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (OutputStream file = Files.newOutputStream(out.resolve(name + ".jpg"));
                ImageOutputStream ios = ImageIO.createImageOutputStream(file)) {
            ImageWriteParam wp = writer.getDefaultWriteParam();
            wp.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            wp.setCompressionQuality(QUALITY);
            writer.setOutput(ios);
            writer.write(null, new IIOImage(rgb, null, null), wp);
        } finally {
            writer.dispose();
        }
        ObjectMapper json = new ObjectMapper();
        ArrayNode list = json.createArrayNode();
        for (Marks.Mark m : marks.marks) {
            list.addObject().put("n", m.n()).put("x", round((m.x() - area[0].getMinX()) / area[0].getWidth()))
                    .put("y", round((m.y() - area[0].getMinY()) / area[0].getHeight()));
        }
        Files.writeString(out.resolve(name + ".json"), json.writeValueAsString(list) + "\n");
    }

    /** The photos are in a temporary folder with a long name: shows the folder of a user instead. */
    private static void hideFolder(Node n) {
        String home = "/Users/anna/";
        if (n instanceof Labeled l && l.getText() != null && l.getText().contains(folderName)) {
            l.textProperty().unbind();
            l.setText(l.getText().replaceAll("[^ ]*" + Pattern.quote(folderName), home));
        }
        if (n instanceof TitledPane t && t.getGraphic() != null) {
            hideFolder(t.getGraphic());
        }
        if (n instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(HelpShots::hideFolder);
        }
    }

    private static double round(double v) {
        return Double.parseDouble(String.format(Locale.ROOT, "%.4f", Math.clamp(v, 0, 1)));
    }

    /** Runs it on the JavaFX thread and waits for the result. */
    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get();
    }

    private static void until(String what, BooleanSupplier ready) throws Exception {
        long end = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (true) {
            boolean ok;
            try {
                ok = fx(ready::getAsBoolean);
            } catch (IllegalStateException ex) {
                ok = false;                               // JavaFX is not started yet
            }
            if (ok) {
                return;
            }
            if (System.currentTimeMillis() > end) {
                throw new IllegalStateException("Waited in vain for " + what);
            }
            Thread.sleep(100);
        }
    }

    /** Until thumbnails, previews and fades are done: no task of the program runs any more, then a moment. */
    private static void settle() throws Exception {
        Thread.sleep(700);
        until("the end of the background work", () -> main.getTaskProgressView().getTasks().isEmpty());
        Thread.sleep(2500);
    }

    private static <T extends Node> T find(Parent parent, Class<T> type) {
        for (Node n : parent.getChildrenUnmodifiable()) {
            if (type.isInstance(n)) {
                return type.cast(n);
            }
            if (n instanceof Parent p) {
                T found = find(p, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** The controls are private fields of the controllers (their id in the FXML is often another one). */
    @SuppressWarnings("unchecked")
    private static <T> T field(Object owner, String name) {
        try {
            Field f = owner.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return (T) f.get(owner);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalArgumentException(owner.getClass().getSimpleName() + "." + name, ex);
        }
    }

    private static void set(Object owner, String name, Object value) {
        try {
            Field f = owner.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(owner, value);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalArgumentException(owner.getClass().getSimpleName() + "." + name, ex);
        }
    }

    /** Calls a method that is not public, of the class or of a class above it. */
    private static Object invoke(Object owner, String name, Class<?>[] types, Object... args) {
        for (Class<?> c = owner.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, types);
                m.setAccessible(true);
                return m.invoke(owner, args);
            } catch (NoSuchMethodException ex) {
                // in a class above
            } catch (ReflectiveOperationException ex) {
                throw new IllegalArgumentException(owner.getClass().getSimpleName() + "." + name, ex);
            }
        }
        throw new IllegalArgumentException(owner.getClass().getSimpleName() + "." + name);
    }

    private static Object staticField(Class<?> type, String name) {
        try {
            Field f = type.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalArgumentException(type.getSimpleName() + "." + name, ex);
        }
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path f : files.toList()) {
                Path target = to.resolve(from.relativize(f).toString());
                if (Files.isDirectory(f)) {
                    Files.createDirectories(target);
                } else if (!f.getFileName().toString().startsWith(".")) {
                    Files.copy(f, target);
                }
            }
        }
    }

    private static void deleteTree(Path dir) {
        try (Stream<Path> files = Files.walk(dir)) {
            files.sorted(java.util.Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
        } catch (IOException ex) {
            System.err.println("Cannot delete " + dir + ": " + ex);
        }
    }
}
