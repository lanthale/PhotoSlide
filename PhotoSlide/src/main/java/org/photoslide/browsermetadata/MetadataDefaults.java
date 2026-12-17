package org.photoslide.browsermetadata;

import java.util.prefs.Preferences;

/**
 * Default author and copyright notice (LightZone's copyright defaults): set
 * once with "Set as default", used for photos without their own values when
 * they are exported.
 */
public final class MetadataDefaults {

    private static final Preferences PREFS = Preferences.userRoot().node("org/photoslide/metadata");

    private MetadataDefaults() {
    }

    public static String creator() {
        return PREFS.get("creator", "");
    }

    public static String copyright() {
        return PREFS.get("copyright", "");
    }

    public static void setCreator(String value) {
        PREFS.put("creator", value == null ? "" : value.trim());
    }

    public static void setCopyright(String value) {
        PREFS.put("copyright", value == null ? "" : value.trim());
    }

    /** The value of the photo, otherwise the default (empty if none). */
    public static String orDefault(String value, String def) {
        return value != null && !value.isBlank() ? value.trim() : def;
    }
}
