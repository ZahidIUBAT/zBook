package com.zahidiubat.zbook.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Settings storage. SharedPreferences is boring and cannot fail the way a
 * database or a DataStore initialiser can, which matters for an app whose
 * previous version crashed from the first frame.
 */
public final class Prefs {

    private static final String FILE = "zbook_prefs";

    /** Layout and call behaviour, kept apart from the {@link Feature} list. */
    public static final String DESKTOP_MODE = "layout_desktop";
    public static final String KEEP_SCREEN_ON_CALLS = "call_keep_screen_on";
    public static final String PINCH_ZOOM = "layout_pinch_zoom";
    public static final String OPEN_EXTERNAL = "layout_open_external";
    public static final String HIDDEN_TOTAL = "stats_hidden";
    public static final String NOTIF_POLL = "notif_poll";
    public static final String AMOLED = "theme_amoled";

    private final SharedPreferences prefs;

    public Prefs(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public boolean feature(Feature feature) {
        return prefs.getBoolean(feature.key, feature.defaultOn);
    }

    public void setFeature(Feature feature, boolean value) {
        prefs.edit().putBoolean(feature.key, value).apply();
    }

    public Map<String, Boolean> allFeatures() {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (Feature feature : Feature.values()) {
            out.put(feature.key, feature(feature));
        }
        return out;
    }

    /** True black chrome, for OLED panels. */
    public boolean amoled() {
        return prefs.getBoolean(AMOLED, false);
    }

    public boolean get(String key, boolean fallback) {
        return prefs.getBoolean(key, fallback);
    }

    public void set(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    public void bumpHidden() {
        prefs.edit().putInt(HIDDEN_TOTAL, prefs.getInt(HIDDEN_TOTAL, 0) + 1).apply();
    }

    public int hiddenTotal() {
        return prefs.getInt(HIDDEN_TOTAL, 0);
    }

    public void reset() {
        prefs.edit().clear().apply();
    }
}
