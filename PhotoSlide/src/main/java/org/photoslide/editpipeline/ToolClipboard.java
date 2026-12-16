package org.photoslide.editpipeline;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.geometry.Point2D;
import org.photoslide.I18n;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.ImageFilter;
import org.photoslide.imageops.mask.Contour;
import org.photoslide.imageops.mask.Region;

/**
 * LightZone's "Copy Tools" / "Paste Tools": the tools of one photo, pasted
 * on top of the tools of other photos. Crop and rotation are not copied.
 * Areas are drawn in pixels of the original: on a photo of another size
 * they are scaled to the same relative place. JavaFX thread.
 */
public final class ToolClipboard {

    private static final List<AbstractImageFilter> TOOLS = new ArrayList<>();
    private static Point2D sourceSize;
    private static final ReadOnlyBooleanWrapper FILLED = new ReadOnlyBooleanWrapper(false);

    private ToolClipboard() {
    }

    /** true when tools were copied (for the paste buttons). */
    public static ReadOnlyBooleanProperty filledProperty() {
        return FILLED.getReadOnlyProperty();
    }

    /** Copies the tools (in their order) of the photo. */
    public static void copy(MediaFile from, List<AbstractImageFilter> tools) {
        TOOLS.clear();
        for (AbstractImageFilter t : tools) {
            AbstractImageFilter c = copyOf(t);
            if (c != null) {
                TOOLS.add(c);
            }
        }
        sourceSize = from == null ? null : from.getOrignalImageSize();
        FILLED.set(!TOOLS.isEmpty());
    }

    /** Pastes the copied tools on top of the tools of every photo; one history step each. */
    public static void pasteInto(Collection<MediaFile> files) {
        for (MediaFile f : files) {
            pasteInto(f);
        }
    }

    /** Pastes the copied tools on top of the tools of the photo; one history step. */
    public static void pasteInto(MediaFile file) {
        if (file == null || TOOLS.isEmpty()) {
            return;
        }
        Point2D target = file.getOrignalImageSize();
        double sx = 1;
        double sy = 1;
        if (sourceSize != null && target != null && sourceSize.getX() > 0 && sourceSize.getY() > 0) {
            sx = target.getX() / sourceSize.getX();
            sy = target.getY() / sourceSize.getY();
        }
        addOnTop(file, TOOLS, sx, sy);
        EditPipeline.filtersChanged(file, I18n.t("history.pasteTools"));
    }

    /**
     * Adds copies of the tools above the tools of the file (no history
     * step, no save: the caller calls filtersChanged).
     *
     * @param sx,sy scale of the areas (target size / source size)
     */
    public static void addOnTop(MediaFile file, List<? extends AbstractImageFilter> tools, double sx, double sy) {
        int position = 0;
        for (ImageFilter f : file.getFilterList()) {
            position = Math.max(position, f.getPosition() + 1);
        }
        for (AbstractImageFilter t : tools) {
            AbstractImageFilter c = copyOf(t);
            if (c == null) {
                continue;
            }
            if ((sx != 1 || sy != 1) && !c.getRegion().isEmpty()) {
                c.setRegion(scaled(c.getRegion(), sx, sy));
            }
            c.setPosition(position++);
            file.getFilterList().add(c);
        }
    }

    /** @return an independent copy, or null */
    public static AbstractImageFilter copyOf(AbstractImageFilter t) {
        try {
            return (AbstractImageFilter) t.clone();
        } catch (CloneNotSupportedException ex) {
            return null;
        }
    }

    private static Region scaled(Region r, double sx, double sy) {
        double sf = (sx + sy) / 2;
        List<Contour> contours = new ArrayList<>();
        for (Contour c : r.contours()) {
            List<Contour.Point> pts = new ArrayList<>();
            for (Contour.Point p : c.points()) {
                pts.add(new Contour.Point(p.x() * sx, p.y() * sy));
            }
            contours.add(new Contour(pts, (float) (c.feather() * sf), c.smooth(),
                    Double.isNaN(c.sourceX()) ? c.sourceX() : c.sourceX() * sx,
                    Double.isNaN(c.sourceY()) ? c.sourceY() : c.sourceY() * sy));
        }
        return r.withContours(contours);
    }
}
