package org.photoslide.imageops.lens;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Directory;
import com.drew.metadata.Metadata;
import com.drew.metadata.Tag;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Camera and lens of a photo from its EXIF data (also maker notes for
 * cameras that write the lens name only there).
 *
 * @param make camera maker (null if unknown)
 * @param model camera model
 * @param lensMake lens maker (often null)
 * @param lensModel lens name
 * @param focal focal length in mm (0 = unknown)
 * @param aperture f-number (0 = unknown)
 */
public record LensExif(String make, String model, String lensMake, String lensModel, float focal, float aperture) {

    private static final Logger LOG = Logger.getLogger(LensExif.class.getName());

    public static final LensExif NONE = new LensExif(null, null, null, null, 0, 0);

    public static LensExif read(Path file) {
        if (file == null) {
            return NONE;
        }
        try {
            Metadata md = ImageMetadataReader.readMetadata(file.toFile());
            String make = null, model = null, lensMake = null, lensModel = null;
            float focal = 0, aperture = 0;
            for (ExifIFD0Directory d : md.getDirectoriesOfType(ExifIFD0Directory.class)) {
                make = first(make, d.getString(ExifIFD0Directory.TAG_MAKE));
                model = first(model, d.getString(ExifIFD0Directory.TAG_MODEL));
            }
            for (ExifSubIFDDirectory d : md.getDirectoriesOfType(ExifSubIFDDirectory.class)) {
                lensMake = first(lensMake, d.getString(ExifSubIFDDirectory.TAG_LENS_MAKE));
                lensModel = first(lensModel, d.getString(ExifSubIFDDirectory.TAG_LENS_MODEL));
                if (focal == 0 && d.containsTag(ExifSubIFDDirectory.TAG_FOCAL_LENGTH)) {
                    focal = (float) d.getDoubleObject(ExifSubIFDDirectory.TAG_FOCAL_LENGTH).doubleValue();
                }
                if (aperture == 0 && d.containsTag(ExifSubIFDDirectory.TAG_FNUMBER)) {
                    aperture = (float) d.getDoubleObject(ExifSubIFDDirectory.TAG_FNUMBER).doubleValue();
                }
            }
            if (lensModel == null || lensModel.isBlank() || lensModel.matches("[-0-9. ]*")) {
                // older cameras: the lens name only in the maker notes
                for (Directory d : md.getDirectories()) {
                    for (Tag t : d.getTags()) {
                        String n = t.getTagName();
                        if (n.equalsIgnoreCase("Lens Model") || n.equalsIgnoreCase("Lens Type")
                                || n.equalsIgnoreCase("Lens")) {
                            String desc = t.getDescription();
                            if (desc != null && desc.matches(".*[A-Za-z].*") && desc.contains("mm")) {
                                lensModel = desc.trim();
                            }
                        }
                    }
                }
            }
            return new LensExif(trim(make), trim(model), trim(lensMake), trim(lensModel), focal, aperture);
        } catch (Exception ex) {
            LOG.log(Level.FINE, "No lens EXIF data in " + file, ex);
            return NONE;
        }
    }

    private static String first(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
