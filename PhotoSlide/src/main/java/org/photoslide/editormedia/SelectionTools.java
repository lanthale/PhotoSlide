package org.photoslide.editormedia;


import org.photoslide.I18n;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import org.controlsfx.control.PopOver;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.imageops.mask.ColorSelection;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.mask.Contour;
import org.photoslide.imageops.mask.Region;

/**
 * The selection tools of the editor toolbar: lasso, Bézier, rectangle,
 * ellipse, colour pick, invert, soft edge and clear. As in LightZone they
 * draw into the area of the active tool (the tool clicked or opened in the
 * tool list); a new tool starts with the area of the active one. Without an
 * active tool they draw a selection (yellow) that the next new tool takes.
 */
final class SelectionTools {

    private final RegionOverlay overlay;
    private final Function<Contour.Point, double[]> colorAt;
    private Region region = Region.EMPTY;
    private ColorSelection colors = ColorSelection.NONE;
    private float feather = 40;
    /** the active tool: the selection tools edit its area (null = the yellow selection) */
    private AbstractImageFilter target;
    /** sets the area of a tool (tool, outlines, colours): into the tool, render, history */
    private TriConsumer apply;

    /** Hands a changed area to the tool. */
    interface TriConsumer {

        void accept(AbstractImageFilter tool, Region region, ColorSelection colors);
    }

    private final ToggleButton invert = new ToggleButton(I18n.t("sel.invert"));
    private final Button clear;
    private final Rectangle swatch = new Rectangle(12, 12);
    private final Label info = new Label();
    private Button selectButton;
    private final PopOver menu = new PopOver();
    private static final int TOOL_ICON = 18;

    /**
     * @param colorAt colour of the edited image at a point (pixels of the
     * original, linear working space), null if not available
     */
    SelectionTools(ToolBar bar, RegionOverlay overlay, Function<Contour.Point, double[]> colorAt) {
        this.overlay = overlay;
        this.colorAt = colorAt;
        // outlines moved or resized on the image
        overlay.setOnSelectionEdited(r -> {
            if (target == null) {
                region = r;
                changed();
            }
        });

        Button lasso = tool(I18n.t("sel.lasso"), "fa-pencil",
                I18n.t("sel.lassoTip"));
        lasso.setOnAction(e -> overlay.requestOutline(pts -> add(new Contour(pts, feather, true, Double.NaN, Double.NaN))));
        Button bezier = tool(I18n.t("sel.bezier"), "fa-pencil-square-o", I18n.t("sel.bezierTip"));
        bezier.setOnAction(e -> overlay.requestBezier((pts, handles)
                -> add(new Contour(pts, feather, false, Double.NaN, Double.NaN, handles))));
        Button rect = tool(I18n.t("sel.rectangle"), "fa-square-o", I18n.t("sel.rectangleTip"));
        rect.setOnAction(e -> overlay.requestBox(false, box -> addBox(box, false)));
        Button ellipse = tool(I18n.t("sel.ellipse"), "fa-circle-thin", I18n.t("sel.ellipseTip"));
        ellipse.setOnAction(e -> overlay.requestBox(true, box -> addBox(box, true)));
        Button pick = tool(I18n.t("sel.color"), "fa-eyedropper", I18n.t("sel.colorTip"));
        pick.setOnAction(e -> overlay.requestPoint(p -> {
            double[] rgb = colorAt.apply(p);
            if (rgb != null) {
                colors = ColorSelection.around(rgb);
                changed();
            }
        }));
        invert.setId("toolbutton");
        invert.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
        invert.setGraphic(new FontIcon("fa-adjust"));
        invert.setFont(new Font(11));
        invert.setTooltip(new Tooltip(I18n.t("sel.invertTip")));
        invert.setOnAction(e -> {
            region = region.withInverted(invert.isSelected());
            colors = new ColorSelection(colors.hueEnabled(), colors.hueCenter(), colors.hueRange(), colors.hueFeather(),
                    colors.lumEnabled(), colors.lumLower(), colors.lumUpper(), colors.lumFeather(), invert.isSelected());
            changed();
        });
        clear = tool(I18n.t("sel.clear"), "fa-times", I18n.t("sel.clearTip"));
        clear.setOnAction(e -> clearArea());

        Slider soft = new Slider(0, 300, feather);
        soft.setPrefWidth(90);
        Label softLabel = new Label(featherText());
        softLabel.setFont(new Font(11));
        soft.valueProperty().addListener(o -> {
            feather = (float) soft.getValue();
            softLabel.setText(featherText());
            List<Contour> l = new ArrayList<>();
            for (Contour c : region.contours()) {
                l.add(c.withFeather(feather));
            }
            if (!l.isEmpty()) {
                region = region.withContours(l);
                changed();
            }
        });
        soft.setTooltip(new Tooltip(I18n.t("sel.softTip")));
        VBox softBox = new VBox(0, soft, softLabel);
        softBox.setAlignment(Pos.CENTER);

        info.setFont(new Font(11));
        info.setTextFill(Color.web("#9f9f9f"));
        swatch.setVisible(false);
        // all selection tools in one button that opens a vertical tool bar
        for (Button b : new Button[]{lasso, bezier, rect, ellipse, pick, clear}) {
            b.addEventHandler(ActionEvent.ACTION, e -> menu.hide());
        }
        invert.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
        invert.setMaxWidth(Double.MAX_VALUE);
        invert.setAlignment(Pos.CENTER_LEFT);
        ((FontIcon) invert.getGraphic()).setIconSize(TOOL_ICON);
        invert.setFont(new Font(13));
        VBox tools = new VBox(2, lasso, bezier, rect, ellipse, pick, new Separator(), invert, softBox, new Separator(), clear);
        tools.setPadding(new Insets(6));
        tools.setFillWidth(true);
        tools.setStyle("-fx-background-color: #3a3a3a;");
        menu.setContentNode(tools);
        menu.setArrowLocation(PopOver.ArrowLocation.TOP_LEFT);
        menu.setDetachable(false);
        menu.setAutoHide(true);
        menu.setHideOnEscape(true);
        menu.setAnimated(false);
        FontIcon icon = new FontIcon("fa-object-group");
        icon.setIconSize(ViewTools.ICON_SIZE);
        Button select = new Button(null, icon);
        selectButton = select;
        select.setId("toolbutton");
        select.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        select.setTooltip(new Tooltip(I18n.t("sel.selectTip")));
        select.setFocusTraversable(false);
        select.setOnAction(e -> {
            if (menu.isShowing()) {
                menu.hide();
            } else {
                menu.show(select);
            }
        });
        // show/hide the outlines to judge the result (LightZone's show/hide regions)
        FontIcon eyeIcon = new FontIcon("fa-eye");
        eyeIcon.setIconSize(ViewTools.ICON_SIZE);
        ToggleButton eye = new ToggleButton(null, eyeIcon);
        eye.setId("toolbutton");
        eye.setFocusTraversable(false);
        eye.setTooltip(new Tooltip(I18n.t("sel.showAreasTip")));
        eye.selectedProperty().bindBidirectional(overlay.areasVisibleProperty());
        eye.selectedProperty().addListener((o, was, on) -> eyeIcon.setIconLiteral(on ? "fa-eye" : "fa-eye-slash"));
        bar.getItems().addAll(new Separator(), select, eye, swatch, info);
        changed();
    }

    /** One entry of the vertical tool bar: icon and text side by side. */
    private static Button tool(String text, String icon, String tip) {
        FontIcon graphic = new FontIcon(icon);
        graphic.setIconSize(TOOL_ICON);
        Button b = new Button(text, graphic);
        b.setId("toolbutton");
        b.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setGraphicTextGap(8);
        b.setFont(new Font(13));
        b.setTooltip(new Tooltip(tip));
        return b;
    }

    private String featherText() {
        return I18n.t("sel.softEdgePx", feather);
    }

    /** Adds a dragged rectangle or ellipse ({x0, y0, x1, y1}, pixels of the original). */
    private void addBox(double[] box, boolean ellipse) {
        double x0 = box[0], y0 = box[1], x1 = box[2], y1 = box[3];
        List<Contour.Point> pts = new ArrayList<>();
        if (ellipse) {
            double cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, rx = (x1 - x0) / 2, ry = (y1 - y0) / 2;
            for (int i = 0; i < 32; i++) {
                double t = 2 * Math.PI * i / 32;
                pts.add(new Contour.Point(cx + rx * Math.cos(t), cy + ry * Math.sin(t)));
            }
        } else {
            pts.add(new Contour.Point(x0, y0));
            pts.add(new Contour.Point(x1, y0));
            pts.add(new Contour.Point(x1, y1));
            pts.add(new Contour.Point(x0, y1));
        }
        add(new Contour(pts, feather, ellipse, Double.NaN, Double.NaN));
    }

    private void add(Contour c) {
        region = region.with(c);
        changed();
    }

    /** "Clear": the active tool acts on the whole image again; else no yellow selection. */
    private void clearArea() {
        overlay.cancel();
        region = Region.EMPTY;
        colors = ColorSelection.NONE;
        invert.setSelected(false);
        changed();
    }

    /** No selection, no active tool (another image). */
    void clear() {
        target = null;
        clearArea();
    }

    /** Called by the editor with the tool that sets the area of the active tool. */
    void setApply(TriConsumer apply) {
        this.apply = apply;
    }

    /**
     * The active tool of the tool list (null = none): from now on the
     * selection tools edit its area. Tools that place their areas themselves
     * (clone, spot) are not drawn into.
     */
    void setTarget(AbstractImageFilter tool) {
        AbstractImageFilter next = tool != null && tool.regionIsMask() && !tool.isLocked() ? tool : null;
        if (next != null && target == null && (!region.isEmpty() || colors.isActive())) {
            // a yellow selection drawn before is not lost: a tool took it when it was added
            overlay.setSelection(Region.EMPTY);
        }
        boolean hadTarget = target != null;
        target = next;
        if (target != null) {
            region = target.getRegion();
            colors = target.getColorSelection();
        } else if (tool != null || hadTarget) {
            region = Region.EMPTY;          // clone/spot, or no tool active any more: no selection
            colors = ColorSelection.NONE;
        }
        // clone and spot place their areas themselves; a locked tool keeps its area
        selectButton.setDisable(tool != null && (!tool.regionIsMask() || tool.isLocked()));
        invert.setSelected(region.inverted() || colors.inverted());
        changed(false);
    }

    /** The yellow selection for the next new tool (empty while a tool is active). */
    Region region() {
        return target == null ? region : Region.EMPTY;
    }

    ColorSelection colors() {
        return target == null ? colors : ColorSelection.NONE;
    }

    private void changed() {
        changed(true);
    }

    /**
     * @param edited true = the user changed the area: into the active tool
     */
    private void changed(boolean edited) {
        if (target != null) {
            overlay.setSelection(Region.EMPTY);   // the tool's area is shown in orange
            if (edited && apply != null) {
                apply.accept(target, region, colors);
            }
        } else {
            overlay.setSelection(region);
        }
        boolean any = !region.isEmpty() || colors.isActive();
        clear.setDisable(!any);
        swatch.setVisible(colors.isActive());
        if (colors.isActive()) {
            swatch.setFill(Color.hsb(colors.hueCenter() * 360, 0.8, 0.9));
        }
        StringBuilder sb = new StringBuilder();
        if (target != null) {
            sb.append(target.title()).append(": ");
        }
        if (!any) {
            sb.append(I18n.t(target != null ? "tools.wholeImageLower" : "sel.none"));
        } else {
            if (!region.isEmpty()) {
                sb.append(region.contours().size()).append(I18n.t("tools.areas"));
            }
            if (colors.isActive()) {
                sb.append(sb.length() > 0 ? " + " : "").append(I18n.t("tools.color"));
            }
            if (invert.isSelected()) {
                sb.append(I18n.t("tools.inverted"));
            }
        }
        info.setText(sb.toString());
    }
}
