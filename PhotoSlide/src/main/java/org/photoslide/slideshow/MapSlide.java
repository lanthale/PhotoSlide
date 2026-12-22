package org.photoslide.slideshow;

import java.nio.file.Path;
import org.photoslide.datamodel.MediaFile;

/**
 * The map of the event as a slide: a picture in the folder of the slideshow.
 * In the show it is called {@link #ID}, because that folder is renamed with
 * the show.
 */
final class MapSlide extends MediaFile {

    static final String ID = "photoslide:map";

    MapSlide(Path file, String title) {
        setName(file.getFileName().toString());
        setPathStorage(file);
        setMediaType(MediaTypes.IMAGE);
        setLibraryName(title);                            // the tooltip in the grid
    }
}
