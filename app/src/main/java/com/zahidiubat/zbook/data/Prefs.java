package com.zahidiubat.zbook.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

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
    /**
     * Retired: a non-Facebook link always opens in the browser now (see
     * ZWebViewClient.route). Kept so an old install's stored value is not
     * reinterpreted as some other switch.
     */
    public static final String OPEN_EXTERNAL = "layout_open_external";
    public static final String HIDDEN_TOTAL = "stats_hidden";
    public static final String HIDDEN_PROFILES = "hidden_profiles";
    public static final String NOTIF_POLL = "notif_poll";
    /** Check every five minutes instead of fifteen, for messages that feel instant. */
    public static final String NOTIF_FAST = "notif_fast";
    public static final String AMOLED = "theme_amoled";
    public static final String USER_AGENT = "webview_user_agent";
    public static final String LAST_POLL = "notif_last_poll";
    public static final String PIP = "playback_pip";
    public static final String BACKGROUND_AUDIO = "playback_background_audio";
    public static final String LAST_UPDATE_CHECK = "update_last_check";
    public static final String LATEST_VERSION = "update_latest_version";
    public static final String LATEST_SIZE = "update_latest_size";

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

    /** Batched: the script reports in blocks, not one write per hidden post. */
    public void bumpHidden(int count) {
        if (count <= 0) return;
        prefs.edit().putInt(HIDDEN_TOTAL, prefs.getInt(HIDDEN_TOTAL, 0) + count).apply();
    }

    /**
     * The WebView's own user agent, remembered so the polling job never has to
     * touch a WebView off the main thread to ask for it.
     */
    public void rememberUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isEmpty()) return;
        if (userAgent.equals(prefs.getString(USER_AGENT, null))) return;
        prefs.edit().putString(USER_AGENT, userAgent).apply();
    }

    public String userAgent() {
        return prefs.getString(USER_AGENT, null);
    }

    /** When the last successful check happened, for catch-up and diagnostics. */
    public long lastPoll() {
        return prefs.getLong(LAST_POLL, 0L);
    }

    public void setLastPoll(long when) {
        prefs.edit().putLong(LAST_POLL, when).apply();
    }

    /**
     * When the app last asked GitHub whether there is a newer build.
     *
     * <p>Six hours is the floor between automatic checks: the API allows sixty an
     * hour per address, and a phone that asks on every visit to Settings is a phone
     * that gets its address refused for an hour.
     */
    public long lastUpdateCheck() {
        return prefs.getLong(LAST_UPDATE_CHECK, 0L);
    }

    public void setLastUpdateCheck(long when) {
        prefs.edit().putLong(LAST_UPDATE_CHECK, when).apply();
    }

    /**
     * The newest release the last successful check saw.
     *
     * <p>Kept so a failed check is not a blank screen: a phone that already knows
     * "0.22.0 exists" can still offer it after the network refused to answer again.
     */
    public String latestVersion() {
        return prefs.getString(LATEST_VERSION, null);
    }

    public long latestSize() {
        return prefs.getLong(LATEST_SIZE, 0L);
    }

    public void setLatest(String version, long size) {
        if (version == null) return;
        prefs.edit().putString(LATEST_VERSION, version).putLong(LATEST_SIZE, size).apply();
    }

    /**
     * Profiles whose posts the user asked not to see again.
     *
     * <p>Stored as newline-separated paths ("/liberate.labs"): a set of a few
     * dozen strings, read on every page load, written when a long-press asks for
     * it. This is the one hiding rule in the app that is not a guess about
     * Facebook's markup — it is what the person looking at the screen said.
     */
    public void addHiddenProfile(String path) {
        if (path == null) return;
        String clean = path.trim();
        // A newline would smuggle a second entry into a newline-separated store, and
        // anything that is not a plain path neither matches a link nor belongs here.
        if (!clean.matches("/[A-Za-z0-9._/-]{1,100}") || clean.contains("..") || clean.contains("//")) {
            return;
        }
        Set<String> all = hiddenProfiles();
        if (!all.add(clean)) return;
        prefs.edit().putString(HIDDEN_PROFILES, join(all)).apply();
    }

    public Set<String> hiddenProfiles() {
        Set<String> out = new LinkedHashSet<>();
        String raw = prefs.getString(HIDDEN_PROFILES, "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            if (!line.trim().isEmpty()) out.add(line.trim());
        }
        return out;
    }

    public void clearHiddenProfiles() {
        prefs.edit().remove(HIDDEN_PROFILES).apply();
    }

    private static String join(Set<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append('\n');
            out.append(value);
        }
        return out.toString();
    }

    public int hiddenTotal() {
        return prefs.getInt(HIDDEN_TOTAL, 0);
    }

    public void reset() {
        prefs.edit().clear().apply();
    }
}
