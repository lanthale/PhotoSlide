/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package org.photoslide.print;


import org.photoslide.I18n;
import java.net.URL;
import java.util.ArrayList;
import javafx.concurrent.Task;
import java.util.List;
import java.util.HashSet;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.ObservableSet;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.print.PrinterAttributes;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Pagination;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Border;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.photoslide.editpipeline.EditPipeline;
import org.photoslide.ThreadFactoryBuilder;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.editpipeline.ColorProof;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.prefs.Preferences;
import javafx.embed.swing.SwingFXUtils;
import javafx.print.PrintColor;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;

/**
 *
 * @author selfemp
 */
public class PrintController implements Initializable {

    private ExecutorService executor;
    private ExecutorService executorParallel;
    private DialogPane dialogPane;
    @FXML
    private ComboBox<Printer> printerCombo;
    @FXML
    private ComboBox<Paper> paperSizeCombo;
    @FXML
    private TextField copyQTY;
    @FXML
    private CheckBox greyscaleChoice;
    @FXML
    private RadioButton allPagesRadio;
    @FXML
    private RadioButton rangeRadio;
    @FXML
    private TextField pageFromText;
    @FXML
    private TextField pageToText;
    @FXML
    private ComboBox<Integer> copyiesPerPageCombo;
    @FXML
    private ToggleButton portraitButton;
    @FXML
    private ToggleButton landscapeButton;
    @FXML
    private Pagination paganinationControl;
    @FXML
    private GridPane previewPane;
    private ToggleGroup tGroup;
    private double prefHeight;
    private double prefWidth;
    private Set<MediaFile> allPrintItems;
    @FXML
    private CheckBox borderLessBox;
    private Stage stage;
    private double paperRatio;
    private Printer selectedPrinter;
    private PageLayout pageLayout;
    @FXML
    private HBox pageBox;
    @FXML
    private HBox sizeBox;
    @FXML
    private HBox positionBox;
    @FXML
    private TextField printWidthText;
    @FXML
    private TextField printHeightText;
    @FXML
    private ComboBox<String> unitCombo;
    @FXML
    private Button fitPageButton;
    @FXML
    private CheckBox centerBox;
    @FXML
    private TextField posXText;
    @FXML
    private TextField posYText;
    @FXML
    private Label ppiLabel;
    @FXML
    private Button profileButton;
    @FXML
    private Button clearProfileButton;
    @FXML
    private ComboBox<String> intentCombo;
    @FXML
    private Label profileHint;

    // ---- layout of one photo per page (LightZone's print layout), all in points (1/72 inch)
    private static final Preferences PREFS = Preferences.userRoot().node("org/photoslide/print");
    private static final double POINTS_PER_CM = 72 / 2.54;
    /** below this the print shows pixels (LightZone warns as well) */
    private static final int MIN_PPI = 200;
    /** more does not show on paper */
    private static final int MAX_PPI = 300;
    private double aspect;              // width / height of the (first) photo, 0 = unknown
    private int[] fullPixels;           // its size at full resolution
    private double sizeW, sizeH;        // size on paper
    private double posX, posY;          // top left corner, from the paper edge
    private boolean syncing;
    private Pane layoutPane;
    private ImageView layoutView;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        executor = Executors.newSingleThreadExecutor(new ThreadFactoryBuilder().setNamePrefix("SearchToolExecutor").build());
        executorParallel = Executors.newCachedThreadPool(new ThreadFactoryBuilder().setNamePrefix("SearchToolExecutor").build());
        tGroup = new ToggleGroup();
        prefHeight = -1;
        prefWidth = -1;
        allPrintItems = new HashSet<>();
        portraitButton.setToggleGroup(tGroup);
        landscapeButton.setToggleGroup(tGroup);
        landscapeButton.selectedProperty().addListener((o) -> {
            if (isLayoutMode()) {
                updatePageLayout();
                return;
            }
            if (previewPane.getChildren().isEmpty() == false) {
                ObservableList<Node> children = previewPane.getChildren();
                for (Node node : children) {
                    node.setRotate(90);
                }
            }
        });
        portraitButton.selectedProperty().addListener((o) -> {
            if (isLayoutMode()) {
                updatePageLayout();
                return;
            }
            if (previewPane.getChildren().isEmpty() == false) {
                ObservableList<Node> children = previewPane.getChildren();
                for (Node node : children) {
                    node.setRotate(0);
                }
            }
        });
        copyiesPerPageCombo.setItems(FXCollections.observableArrayList(1, 2, 3, 4, 5, 6));
        copyiesPerPageCombo.getSelectionModel().selectFirst();
        paperSizeCombo.setConverter(new StringConverter<Paper>() {
            @Override
            public String toString(Paper item) {
                if (item == null) {
                    return null;
                } else {
                    // points -> mm, e.g. "A4 (210 × 297 mm)"
                    return String.format("%s (%.0f × %.0f mm)", item.getName(),
                            item.getWidth() / 72 * 25.4, item.getHeight() / 72 * 25.4);
                }
            }

            @Override
            public Paper fromString(String string) {
                PrinterAttributes printerAttributes = printerCombo.getSelectionModel().getSelectedItem().getPrinterAttributes();
                Set<Paper> supportedPapers = printerAttributes.getSupportedPapers();
                for (Paper supportedPaper : supportedPapers) {
                    if (string.contains(supportedPaper.getName())) {
                        return supportedPaper;
                    }
                }
                return null;
            }
        });
        printerCombo.getSelectionModel().selectedItemProperty().addListener((sPrinter) -> {
            PrinterAttributes printerAttributes = printerCombo.getSelectionModel().getSelectedItem().getPrinterAttributes();
            Set<Paper> supportedPapers = printerAttributes.getSupportedPapers();
            paperSizeCombo.setItems(FXCollections.observableArrayList(new ArrayList<>(supportedPapers)));
            Platform.runLater(() -> {
                PageLayout defaultPageLayout = printerCombo.getSelectionModel().getSelectedItem().getDefaultPageLayout();
                paperSizeCombo.getSelectionModel().select(defaultPageLayout.getPaper());
            });
        });
        paperSizeCombo.getSelectionModel().selectedItemProperty().addListener((o) -> updatePageLayout());
        executorParallel.submit(() -> {
            ObservableSet<Printer> printers = Printer.getAllPrinters();
            printerCombo.setItems(FXCollections.observableArrayList(new ArrayList<>(printers)));
            Printer defaultprinter = Printer.getDefaultPrinter();
            Platform.runLater(() -> {
                printerCombo.getSelectionModel().select(defaultprinter);
            });
        });
        borderLessBox.selectedProperty().addListener((o) -> updatePageLayout());
        copyiesPerPageCombo.getSelectionModel().selectedItemProperty().addListener((ov, t, t1) -> {
            if (t.intValue() != t1.intValue()) {
                updatePageLayout();
            }
        });
        initLayoutControls();
        initProfileControls();
    }

    /** Page size and margins of the chosen printer/paper/orientation; scales the preview page. */
    private void updatePageLayout() {
        Paper selPaper = paperSizeCombo.getSelectionModel().getSelectedItem();
        Printer printer = printerCombo.getSelectionModel().getSelectedItem();
        if (selPaper == null || printer == null) {
            return;
        }
        PageOrientation pgOrient = portraitButton.isSelected() ? PageOrientation.PORTRAIT : PageOrientation.LANDSCAPE;
        if (prefHeight == -1) {
            prefHeight = previewPane.getPrefHeight();
        }
        if (prefWidth == -1) {
            prefWidth = previewPane.getPrefWidth();
        }
        selectedPrinter = printer;
        pageLayout = selectedPrinter.createPageLayout(selPaper, pgOrient,
                borderLessBox.isSelected() ? Printer.MarginType.HARDWARE_MINIMUM : Printer.MarginType.DEFAULT);
        boolean layout = isLayoutMode();
        double pageW = layout ? pageWidth(pageLayout) : selPaper.getWidth();
        double pageH = layout ? pageHeight(pageLayout) : selPaper.getHeight();
        paperRatio = pageH / pageW;
        // as large as the space left of the settings allows (landscape pages are wider than high)
        double maxW = Math.max(prefWidth * 1.6, pageBox.getParent() instanceof javafx.scene.layout.Region r
                && r.getWidth() > 0 ? r.getWidth() - 20 : 0);
        double boxH = prefHeight;
        double boxW = boxH / paperRatio;
        if (boxW > maxW) {
            boxW = maxW;
            boxH = boxW * paperRatio;
        }
        double k = boxW / pageW;
        HBox.setMargin(previewPane, new Insets(pageLayout.getTopMargin() * k, pageLayout.getRightMargin() * k,
                pageLayout.getBottomMargin() * k, pageLayout.getLeftMargin() * k));
        pageBox.setMaxSize(boxW, boxH);
        pageBox.setPrefSize(boxW, boxH);
        sizeBox.setDisable(!layout);
        positionBox.setDisable(!layout);
        if (layout && aspect > 0) {
            if (sizeW <= 0 || sizeW > pageLayout.getPrintableWidth() + 0.5
                    || sizeH > pageLayout.getPrintableHeight() + 0.5) {
                fitToPage();
            } else {
                placeAndShow();
            }
        }
        if (Platform.isFxApplicationThread()) {
            showPreview();
        } else {
            Platform.runLater(this::showPreview);
        }
    }

    private static double pageWidth(PageLayout pl) {
        return pl.getPrintableWidth() + pl.getLeftMargin() + pl.getRightMargin();
    }

    private static double pageHeight(PageLayout pl) {
        return pl.getPrintableHeight() + pl.getTopMargin() + pl.getBottomMargin();
    }

    /** One photo per page: size and position can be set. */
    private boolean isLayoutMode() {
        Integer q = copyiesPerPageCombo.getSelectionModel().getSelectedItem();
        return q == null || q == 1;
    }

    // ------------------------------------------------------------------
    // size, position, resolution
    // ------------------------------------------------------------------
    private void initLayoutControls() {
        unitCombo.getItems().addAll("cm", "in");
        unitCombo.getSelectionModel().select(PREFS.get("unit", Locale.getDefault().getCountry().equals("US") ? "in" : "cm"));
        unitCombo.valueProperty().addListener((o, a, b) -> {
            PREFS.put("unit", b);
            placeAndShow();
        });
        fitPageButton.setTooltip(new Tooltip(I18n.t("printDialog.fitPage")));
        fitPageButton.setOnAction(e -> toggleFit());
        commitOn(printWidthText, () -> {
            double v = parse(printWidthText) * unit();
            if (v > 0 && aspect > 0) {
                sizeW = v;
                sizeH = v / aspect;
                placeAndShow();
            } else {
                placeAndShow();
            }
        });
        commitOn(printHeightText, () -> {
            double v = parse(printHeightText) * unit();
            if (v > 0 && aspect > 0) {
                sizeH = v;
                sizeW = v * aspect;
            }
            placeAndShow();
        });
        commitOn(posXText, () -> {
            double v = parse(posXText) * unit();
            if (v >= 0) {
                posX = v;
                centerBox.setSelected(false);
            }
            placeAndShow();
        });
        commitOn(posYText, () -> {
            double v = parse(posYText) * unit();
            if (v >= 0) {
                posY = v;
                centerBox.setSelected(false);
            }
            placeAndShow();
        });
        centerBox.selectedProperty().addListener((o, a, b) -> {
            posXText.setDisable(b);
            posYText.setDisable(b);
            placeAndShow();
        });
        posXText.setDisable(true);
        posYText.setDisable(true);
    }

    /** Runs the action on Enter and when the field loses the focus. */
    private void commitOn(TextField field, Runnable action) {
        field.setOnAction(e -> {
            if (!syncing) {
                action.run();
            }
        });
        field.focusedProperty().addListener((o, was, is) -> {
            if (!is && !syncing) {
                action.run();
            }
        });
    }

    private double unit() {
        return "in".equals(unitCombo.getValue()) ? 72 : POINTS_PER_CM;
    }

    private static double parse(TextField f) {
        try {
            return Double.parseDouble(f.getText().trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private String format(double points) {
        return String.format(Locale.getDefault(), "%.1f", points / unit());
    }

    /** size and position before the fit button filled the page: {w, h, x, y, centred} */
    private double[] beforeFit;

    /**
     * Fit button: fills the page; pressed again it goes back to the size
     * and position from before.
     */
    private void toggleFit() {
        if (beforeFit != null && isFitted()) {
            sizeW = beforeFit[0];
            sizeH = beforeFit[1];
            posX = beforeFit[2];
            posY = beforeFit[3];
            beforeFit = null;
            centerBox.setSelected(restoreCentred);
            placeAndShow();
        } else {
            beforeFit = new double[]{sizeW, sizeH, posX, posY};
            restoreCentred = centerBox.isSelected();
            fitToPage();
        }
        updateFitIcon();
    }

    private boolean restoreCentred;

    /** true if the photo fills the printable area (as the fit button leaves it). */
    private boolean isFitted() {
        if (pageLayout == null || sizeW <= 0) {
            return false;
        }
        return centerBox.isSelected() && (Math.abs(sizeW - pageLayout.getPrintableWidth()) < 0.5
                || Math.abs(sizeH - pageLayout.getPrintableHeight()) < 0.5);
    }

    private void updateFitIcon() {
        boolean back = beforeFit != null && isFitted();
        fitPageButton.setGraphic(new org.kordamp.ikonli.javafx.FontIcon(back ? "fa-compress" : "fa-expand"));
        fitPageButton.getTooltip().setText(I18n.t(back ? "printDialog.fitBack" : "printDialog.fitPage"));
    }

    /** long edge of a new layout: a usual photo print (18 cm, 7 in) */
    private static final double DEFAULT_LONG_EDGE = 7 * 72;

    /** Start size: a usual photo print, centred (smaller if the page is smaller). */
    private void defaultSize() {
        if (aspect <= 0) {
            return;
        }
        beforeFit = null;
        if (aspect >= 1) {
            sizeW = DEFAULT_LONG_EDGE;
            sizeH = sizeW / aspect;
        } else {
            sizeH = DEFAULT_LONG_EDGE;
            sizeW = sizeH * aspect;
        }
        if (pageLayout != null && (sizeW > pageLayout.getPrintableWidth() || sizeH > pageLayout.getPrintableHeight())) {
            fitToPage();
            return;
        }
        centerBox.setSelected(true);
        placeAndShow();
    }

    /** As large as the printable area allows, centred. */
    private void fitToPage() {
        if (pageLayout == null || aspect <= 0) {
            return;
        }
        double pw = pageLayout.getPrintableWidth();
        double ph = pageLayout.getPrintableHeight();
        if (pw / ph > aspect) {
            sizeH = ph;
            sizeW = ph * aspect;
        } else {
            sizeW = pw;
            sizeH = pw / aspect;
        }
        centerBox.setSelected(true);
        placeAndShow();
    }

    /** Position (centred or kept on the page), the fields and the preview. */
    private void placeAndShow() {
        if (pageLayout != null) {
            double left = pageLayout.getLeftMargin();
            double top = pageLayout.getTopMargin();
            double pw = pageLayout.getPrintableWidth();
            double ph = pageLayout.getPrintableHeight();
            if (centerBox.isSelected()) {
                posX = left + (pw - sizeW) / 2;
                posY = top + (ph - sizeH) / 2;
            } else {
                posX = Math.max(left, Math.min(posX, left + pw - sizeW));
                posY = Math.max(top, Math.min(posY, top + ph - sizeH));
            }
        }
        syncing = true;
        printWidthText.setText(sizeW > 0 ? format(sizeW) : "");
        printHeightText.setText(sizeH > 0 ? format(sizeH) : "");
        posXText.setText(sizeW > 0 ? format(posX) : "");
        posYText.setText(sizeH > 0 ? format(posY) : "");
        syncing = false;
        if (fullPixels != null && sizeW > 0) {
            int ppi = (int) Math.round(fullPixels[0] / (sizeW / 72));
            if (ppi < MIN_PPI) {
                ppiLabel.setText(I18n.t("printDialog.ppiLow", ppi, MIN_PPI));
                ppiLabel.setTextFill(Color.web("#ff6b6b"));
            } else {
                ppiLabel.setText(I18n.t("printDialog.ppi", ppi));
                ppiLabel.setTextFill(Color.web("#9f9f9f"));
            }
        } else {
            ppiLabel.setText("–");
        }
        relayoutPreview();
        if (beforeFit != null && !isFitted()) {
            beforeFit = null;               // changed by hand: the next press fills the page again
        }
        updateFitIcon();
    }

    private void relayoutPreview() {
        if (layoutPane == null || layoutView == null || pageLayout == null || layoutPane.getWidth() <= 0) {
            return;
        }
        double k = layoutPane.getWidth() / pageLayout.getPrintableWidth();
        layoutView.setFitWidth(sizeW * k);
        layoutView.setFitHeight(sizeH * k);
        layoutView.relocate((posX - pageLayout.getLeftMargin()) * k, (posY - pageLayout.getTopMargin()) * k);
    }

    /** Preview page of one photo per page: the first photo at its size and position. */
    private void showLayoutPreview() {
        previewPane.getChildren().clear();
        previewPane.getRowConstraints().clear();
        previewPane.getColumnConstraints().clear();
        RowConstraints rc = new RowConstraints();
        rc.setVgrow(Priority.ALWAYS);
        rc.setMinHeight(0);
        ColumnConstraints cc = new ColumnConstraints();
        cc.setHgrow(Priority.ALWAYS);
        cc.setMinWidth(0);
        previewPane.getRowConstraints().add(rc);
        previewPane.getColumnConstraints().add(cc);
        layoutPane = new Pane();
        layoutPane.setMinSize(0, 0);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(layoutPane.widthProperty());
        clip.heightProperty().bind(layoutPane.heightProperty());
        layoutPane.setClip(clip);
        layoutPane.widthProperty().addListener(o -> relayoutPreview());
        layoutPane.heightProperty().addListener(o -> relayoutPreview());
        previewPane.add(layoutPane, 0, 0);
        layoutView = new ImageView();
        layoutView.setManaged(false);
        layoutView.setSmooth(true);
        ProgressIndicator prg = new ProgressIndicator();
        prg.setMaxSize(40, 40);
        previewPane.add(prg, 0, 0);
        GridPane.setHalignment(prg, HPos.CENTER);
        layoutPane.getChildren().add(layoutView);
        if (allPrintItems == null || allPrintItems.isEmpty()) {
            previewPane.getChildren().remove(prg);
            return;
        }
        MediaFile first = allPrintItems.iterator().next();
        ColorProof proof = ColorProof.current();
        Task<Image> task = new Task<>() {
            @Override
            protected Image call() throws Exception {
                fullPixelsLoaded = EditPipeline.finalSize(first);
                Image img = EditPipeline.renderFinal(first, PREVIEW_SIZE);
                return proof == null ? img : proofed(img, proof);
            }
        };
        task.setOnSucceeded(e -> {
            previewPane.getChildren().remove(prg);
            Image img = task.getValue();
            double a = img.getWidth() / img.getHeight();
            boolean changed = Math.abs(a - aspect) > 1e-3;
            aspect = a;
            fullPixels = fullPixelsLoaded;
            layoutView.setImage(img);
            if (changed || sizeW <= 0) {
                defaultSize();
            } else {
                placeAndShow();
            }
        });
        task.setOnFailed(e -> {
            previewPane.getChildren().remove(prg);
            Logger.getLogger(PrintController.class.getName()).log(Level.SEVERE, "Cannot render for printing", task.getException());
        });
        executorParallel.submit(task);
    }

    private volatile int[] fullPixelsLoaded;
    private static final int PREVIEW_SIZE = 1200;

    /** The image as the printer profile prints it (soft proof). */
    private static Image proofed(Image img, ColorProof proof) {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        int[] px = new int[w * h];
        img.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), px, 0, w);
        proof.proof(px);
        WritableImage out = new WritableImage(w, h);
        out.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), px, 0, w);
        return out;
    }

    // ------------------------------------------------------------------
    // printer profile
    // ------------------------------------------------------------------
    private void initProfileControls() {
        intentCombo.getItems().addAll(I18n.t("printDialog.intentPerceptual"), I18n.t("printDialog.intentRelative"));
        ColorProof cur = ColorProof.current();
        intentCombo.getSelectionModel().select(cur != null && cur.intent() == ColorProof.Intent.RELATIVE ? 1 : 0);
        intentCombo.valueProperty().addListener((o, a, b) -> {
            ColorProof p = ColorProof.current();
            if (p != null) {
                chooseProfile(p.file());
            }
        });
        clearProfileButton.setTooltip(new Tooltip(I18n.t("printDialog.noProfile")));
        clearProfileButton.setOnAction(e -> chooseProfile(null));
        profileButton.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle(I18n.t("printDialog.chooseProfile"));
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("ICC", "*.icc", "*.icm", "*.ICC", "*.ICM"));
            ColorProof p = ColorProof.current();
            fc.setInitialDirectory(p != null && p.file().getParentFile() != null && p.file().getParentFile().isDirectory()
                    ? p.file().getParentFile() : ColorProof.profileFolder());
            File f = fc.showOpenDialog(profileButton.getScene().getWindow());
            if (f != null) {
                chooseProfile(f);
            }
        });
        updateProfileUi(null);
    }

    private void chooseProfile(File file) {
        ColorProof.Intent intent = intentCombo.getSelectionModel().getSelectedIndex() == 1
                ? ColorProof.Intent.RELATIVE : ColorProof.Intent.PERCEPTUAL;
        try {
            ColorProof.choose(file, intent);
            updateProfileUi(null);
        } catch (IOException ex) {
            updateProfileUi(I18n.t("printDialog.profileError", file.getName(), ex.getMessage()));
        }
        if (isLayoutMode()) {
            showPreview();
        }
    }

    private void updateProfileUi(String error) {
        ColorProof p = ColorProof.current();
        profileButton.setText(p == null ? I18n.t("printDialog.chooseProfile") : p.name());
        profileButton.setTooltip(p == null ? null : new Tooltip(p.file().getAbsolutePath()));
        clearProfileButton.setDisable(p == null);
        intentCombo.setDisable(p == null);
        if (error != null) {
            profileHint.setText(error);
            profileHint.setTextFill(Color.web("#ff6b6b"));
        } else {
            profileHint.setText(p != null && !p.isRgb() ? I18n.t("printDialog.profileCmyk") : I18n.t("printDialog.profileHint"));
            profileHint.setTextFill(Color.web("#9f9f9f"));
        }
    }

    public void shutdown() {
        executor.shutdown();
        executorParallel.shutdown();
    }

    public void setDialogPane(DialogPane pane) {
        this.dialogPane = pane;
    }

    @FXML
    private void allPagesRadioAction(ActionEvent event) {
    }

    @FXML
    private void rangeRadioAction(ActionEvent event) {
    }

    @FXML
    private void pageFormTextAction(ActionEvent event) {
    }

    @FXML
    private void pageToTextAction(ActionEvent event) {
    }

    public void print(Label jobStatus, Set<MediaFile> allPrintItems) {
        if (isLayoutMode()) {
            printLayout(jobStatus, allPrintItems);
            return;
        }

        jobStatus.textProperty().unbind();
        jobStatus.setText(I18n.t("print.creating"));

        // Create a printer job for the default printer
        PrinterJob job = PrinterJob.createPrinterJob(selectedPrinter);

        if (job != null) {
            // Show the printer job status
            jobStatus.textProperty().bind(job.jobStatusProperty().asString());
            job.getJobSettings().setPageLayout(pageLayout);

            boolean openPrintDialog = job.showPrintDialog(stage);

            previewPane.setEffect(null);
            previewPane.getStyleClass().clear();
            previewPane.setStyle("-fx-background-color:white");

            final double scaleX = pageLayout.getPrintableWidth() / pageBox.getWidth();
            final double scaleY = pageLayout.getPrintableHeight() / pageBox.getHeight();
            final double scale = Math.min(scaleX, scaleY);
            previewPane.getTransforms().add(new Scale(scale, scale));
            boolean printing = false;
            printing = job.printPage(previewPane);
            if (printing) {
                job.endJob();
                jobStatus.textProperty().unbind();
                jobStatus.setText(I18n.t("print.finished"));
            } else {

            }
        } else {
            // Write Error Message
            jobStatus.setText(I18n.t("print.failed"));
        }
    }

    /**
     * One photo per page: every photo on its own page at the chosen size and
     * position, rendered for the paper (at most 300 PPI) and converted into
     * the printer profile.
     */
    private void printLayout(Label jobStatus, Set<MediaFile> items) {
        jobStatus.textProperty().unbind();
        PrinterJob job = PrinterJob.createPrinterJob(selectedPrinter);
        if (job == null || pageLayout == null) {
            jobStatus.setText(I18n.t("print.failed"));
            return;
        }
        job.getJobSettings().setPageLayout(pageLayout);
        if (greyscaleChoice.isSelected()) {
            job.getJobSettings().setPrintColor(PrintColor.MONOCHROME);
        }
        try {
            int copies = Integer.parseInt(copyQTY.getText().trim());
            if (copies > 1) {
                job.getJobSettings().setCopies(copies);
            }
        } catch (NumberFormatException ex) {
            // one copy
        }
        if (!job.showPrintDialog(stage)) {
            job.cancelJob();
            jobStatus.setText("");
            return;
        }
        final PageLayout pl = job.getJobSettings().getPageLayout();
        final double boxW = sizeW, boxH = sizeH, x0 = posX, y0 = posY;
        final boolean centered = centerBox.isSelected();
        final ColorProof proof = ColorProof.current();
        final List<MediaFile> files = new ArrayList<>(items);
        jobStatus.setText(I18n.t("print.creating"));
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                for (MediaFile f : files) {
                    int[] full = EditPipeline.finalSize(f);
                    double a = (double) full[0] / full[1];
                    // the photo inside the chosen box (photos of another shape fit into it)
                    double w = boxW, h = boxW / a;
                    if (h > boxH) {
                        h = boxH;
                        w = boxH * a;
                    }
                    double x = centered ? pl.getLeftMargin() + (pl.getPrintableWidth() - w) / 2 : x0 + (boxW - w) / 2;
                    double y = centered ? pl.getTopMargin() + (pl.getPrintableHeight() - h) / 2 : y0 + (boxH - h) / 2;
                    int pixels = (int) Math.ceil(Math.max(w, h) / 72 * MAX_PPI);
                    Image img = EditPipeline.renderFinal(f, Math.min(pixels, Math.max(full[0], full[1])));
                    if (proof != null && proof.isRgb()) {
                        img = SwingFXUtils.toFXImage(proof.toPrinter(SwingFXUtils.fromFXImage(img, null)), null);
                    }
                    ImageView v = new ImageView(img);
                    v.setSmooth(true);
                    v.setFitWidth(w);
                    v.setFitHeight(h);
                    v.relocate(x - pl.getLeftMargin(), y - pl.getTopMargin());
                    Pane page = new Pane(v);
                    page.setPrefSize(pl.getPrintableWidth(), pl.getPrintableHeight());
                    if (!job.printPage(pl, page)) {
                        return false;
                    }
                }
                return job.endJob();
            }
        };
        task.setOnSucceeded(e -> jobStatus.setText(task.getValue() ? I18n.t("print.finished") : I18n.t("print.failed")));
        task.setOnFailed(e -> {
            job.cancelJob();
            jobStatus.setText(I18n.t("print.failed"));
            Logger.getLogger(PrintController.class.getName()).log(Level.SEVERE, "Cannot print", task.getException());
        });
        executor.submit(task);
    }

    public void showPreview() {
        if (isLayoutMode()) {
            showLayoutPreview();
            return;
        }
        int correctVal = 0;
        if (borderLessBox.isSelected()) {
            correctVal = 5;
        }
        previewPane.getChildren().clear();
        while (previewPane.getRowConstraints().size() > 0) {
            previewPane.getRowConstraints().remove(0);
        }

        while (previewPane.getColumnConstraints().size() > 0) {
            previewPane.getColumnConstraints().remove(0);
        }
        int i = 0;
        // the finished photos (edits, RAW look, crop, rotation), rendered in the background
        List<Task<Image>> pageList = new ArrayList<>();
        for (MediaFile next : allPrintItems) {
            pageList.add(new Task<>() {
                @Override
                protected Image call() throws Exception {
                    return EditPipeline.renderFinal(next, PRINT_SIZE);
                }
            });
        }
        Integer qtyPerPage = copyiesPerPageCombo.getSelectionModel().getSelectedItem();
        int row = 0;
        int col = 0;
        for (Task<Image> task : pageList) {
            ProgressIndicator prg = new ProgressIndicator();
            ImageView view = new ImageView();
            view.setPreserveRatio(true);
            final int cVal = correctVal;
            final int colImg = col;
            final int rowImg = row;
            task.setOnFailed(e -> {
                previewPane.getChildren().remove(prg);
                Logger.getLogger(PrintController.class.getName()).log(Level.SEVERE, "Cannot render for printing", task.getException());
            });
            task.setOnSucceeded(e -> {
                Image image = task.getValue();
                view.setImage(image);
                previewPane.getChildren().remove(prg);
                previewPane.add(view, colImg, rowImg);
                if (qtyPerPage == 1 || qtyPerPage == 2) {
                    view.setFitHeight((previewPane.getHeight()));
                    view.setFitWidth((previewPane.getWidth()));
                } else {
                    if (image.getWidth() < image.getHeight()) {
                        view.setFitHeight((previewPane.getHeight()) / 3);
                        view.setFitWidth((previewPane.getWidth()) / 3);
                    } else {
                        view.setFitHeight((previewPane.getHeight()) / 2);
                        view.setFitWidth((previewPane.getWidth()) / 2);
                    }

                }
            });
            if (previewPane.getRowConstraints().size() != (row + 1)) {
                previewPane.getRowConstraints().add(row, new RowConstraints());
                previewPane.getRowConstraints().get(row).setFillHeight(true);
                previewPane.getRowConstraints().get(row).setVgrow(Priority.ALWAYS);
                previewPane.getRowConstraints().get(row).setValignment(VPos.CENTER);
                previewPane.getRowConstraints().get(row).setMinHeight(0);
            }
            if (previewPane.getColumnConstraints().size() != (col + 1)) {
                previewPane.getColumnConstraints().add(col, new ColumnConstraints());
                previewPane.getColumnConstraints().get(col).setFillWidth(true);
                previewPane.getColumnConstraints().get(col).setHgrow(Priority.ALWAYS);
                previewPane.getColumnConstraints().get(col).setHalignment(HPos.CENTER);
                previewPane.getColumnConstraints().get(col).setMinWidth(0);
            }
            view.setFitHeight(50);
            view.setFitWidth(50);
            previewPane.add(prg, col, row);
            executorParallel.submit(task);

            switch (pageList.indexOf(task) + 1) {
                case 1:
                    row++;
                    break;
                case 2:
                    col++;
                    row = 0;
                    break;
                case 3:
                    row++;
                    break;
                case 4:
                    col = 0;
                    row++;
                    break;
                case 5:
                    col++;
                    break;
                case 6:
                    row++;
                    col = 0;
                    break;
            }
            if (qtyPerPage == pageList.indexOf(task) + 1) {
                return;
            }
        }
    }

    /** Long side of the photos for printing (A4 at about 250 dpi). */
    private static final int PRINT_SIZE = 3000;

    public void setAllPrintItems(Set<MediaFile> allPrintItems) {
        this.allPrintItems = allPrintItems;
    }

    public void setStage(Stage stage) {
        this.stage = stage;
    }

}
