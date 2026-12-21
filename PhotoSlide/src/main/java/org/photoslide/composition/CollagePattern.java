package org.photoslide.composition;

import org.photoslide.I18n;

/** How "Arrange" places the photos. */
public enum CollagePattern {
    /** equal cells, the photos are cropped to fill them */
    GRID,
    /** rows of equal height, the photos keep their shape */
    MOSAIC,
    /** prints with a white border, slightly turned and scattered */
    POLAROID;

    @Override
    public String toString() {
        return I18n.t("compositionView.pattern." + name().toLowerCase());
    }
}
