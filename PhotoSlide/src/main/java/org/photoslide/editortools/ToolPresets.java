package org.photoslide.editortools;

import java.util.StringJoiner;
import java.util.prefs.Preferences;
import org.photoslide.imageops.AbstractImageFilter;
import org.photoslide.imageops.BlendMode;

/**
 * One remembered setting per kind of tool (LightZone's "Remember preset" /
 * "Apply preset" of the tool title menu): values, opacity and layer mode.
 * The area is not part of it. Kept in the user preferences.
 */
final class ToolPresets {

    private static final Preferences PREFS = Preferences.userRoot().node("org/photoslide/toolpresets");

    private ToolPresets() {
    }

    static void remember(AbstractImageFilter f) {
        StringJoiner values = new StringJoiner(";");
        for (float v : f.getValues()) {
            values.add(Float.toString(v));
        }
        PREFS.put(f.getName() + ".values", values.toString());
        PREFS.putFloat(f.getName() + ".opacity", f.getOpacity());
        PREFS.put(f.getName() + ".mode", f.getBlendMode().name());
    }

    static boolean has(AbstractImageFilter f) {
        return PREFS.get(f.getName() + ".values", null) != null;
    }

    /** @return true if a preset was there and is applied */
    static boolean apply(AbstractImageFilter f) {
        String s = PREFS.get(f.getName() + ".values", null);
        if (s == null) {
            return false;
        }
        try {
            String[] parts = s.isEmpty() ? new String[0] : s.split(";");
            float[] v = new float[parts.length];
            for (int i = 0; i < v.length; i++) {
                v[i] = Float.parseFloat(parts[i]);
            }
            f.setValues(v);
            f.setOpacity(PREFS.getFloat(f.getName() + ".opacity", f.getOpacity()));
            f.setBlendMode(BlendMode.valueOf(PREFS.get(f.getName() + ".mode", f.getBlendMode().name())));
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
