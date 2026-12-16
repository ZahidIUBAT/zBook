package com.zahidiubat.zbook.web;

import android.content.Context;
import android.util.Log;
import android.webkit.WebView;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import com.zahidiubat.zbook.data.Prefs;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * Runs the blocking script inside Facebook's pages.
 *
 * <p>Document-start injection (if the installed WebView supports it) is what
 * separates "no ads" from "ads that vanish a moment later": the script is
 * registered before the document is parsed, so the first frame already has the
 * ad containers hidden. On a WebView without the feature the script is injected
 * at {@code onPageCommitVisible} and again at {@code onPageFinished}, which
 * still gets there before most of the feed has painted.
 */
public final class Injector {

    private static final String TAG = "zBook/Inject";

    /**
     * Where the blocker may run, as document-start origins.
     *
     * <p>It was {@code "*"} — every page, including whatever a link dragged into
     * this WebView. Facebook and Messenger only; anything else is opened outside.
     */
    private static final java.util.Set<String> SCRIPTS_INTO =
            java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(java.util.Arrays.asList(
                    "https://facebook.com",
                    "https://*.facebook.com",
                    "https://messenger.com",
                    "https://*.messenger.com")));
    /**
     * The object the script reads its settings from.
     *
     * <p>It is filled in place — {@code window.zbook = window.zbook || {}} and then one
     * assignment per setting — rather than replaced. Replacing it on every injection
     * (this runs each time a page becomes visible) threw away everything the script had
     * put there, {@code stats} first: the Diagnostics report of 16 December said
     * {@code stats: null} on a page whose script had demonstrably hidden posts.
     */
    private static final String PREFIX =
            "window.zbook=window.zbook||{};window.zbook.flags=";
    private static String script;

    private Injector() {
    }

    /**
     * Reads {@code block.js} on a background thread before it is needed.
     *
     * <p>It is a 20 KB asset read on the first page load otherwise — small, but it
     * sits between the user's tap and the first frame, which is the one moment
     * they would notice.
     */
    public static void preload(Context context) {
        final Context app = context.getApplicationContext();
        new Thread(() -> script(app), "zbook-preload").start();
    }

    private static synchronized String script(Context context) {
        if (script != null) return script;
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open("block.js")))) {
            char[] buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) > 0) body.append(buffer, 0, read);
        } catch (IOException error) {
            Log.e(TAG, "block.js missing from the APK", error);
        }
        script = body.toString();
        return script;
    }

    /** Registers the script for every document loaded in this WebView. */
    public static void install(WebView web, Prefs prefs) {
        installFor(web, prefs.allFeatures(), prefs.hiddenTotal(), prefs.amoled(),
                prefs.hiddenProfiles());
    }

    /** The self-test path: every flag, no AMOLED, no stored count, no profiles. */
    public static void installFor(WebView web, Map<String, Boolean> flags, int hiddenAtStart) {
        installFor(web, flags, hiddenAtStart, false, Collections.<String>emptySet());
    }

    /**
     * Registers the script with an explicit flag set. The self-test uses this to
     * run every blocker as if the user had switched it on, regardless of what
     * they actually chose.
     */
    public static void installFor(WebView web, Map<String, Boolean> flags, int hiddenAtStart,
                                  boolean amoled, Set<String> profiles) {
        String source = source(web.getContext(), flags, hiddenAtStart, amoled, profiles);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(web, source, SCRIPTS_INTO);
                return;
            } catch (RuntimeException error) {
                Log.w(TAG, "document-start registration refused, falling back", error);
            }
        }
        // No document-start support: the client calls injectNow() as soon as the
        // page becomes visible. block.js guards against running twice.
    }

    /** Used by the fallback path, and after a settings change reload. */
    public static void injectNow(WebView web, Prefs prefs) {
        injectNowFor(web, prefs.allFeatures(), prefs.hiddenTotal(), prefs.amoled(),
                prefs.hiddenProfiles());
    }

    public static void injectNowFor(WebView web, Map<String, Boolean> flags, int hiddenAtStart) {
        injectNowFor(web, flags, hiddenAtStart, false, Collections.<String>emptySet());
    }

    public static void injectNowFor(WebView web, Map<String, Boolean> flags, int hiddenAtStart,
                                    boolean amoled, Set<String> profiles) {
        try {
            web.evaluateJavascript(source(web.getContext(), flags, hiddenAtStart, amoled, profiles),
                    null);
        } catch (RuntimeException error) {
            Log.w(TAG, "injection failed", error);
        }
    }

    private static String source(Context context, Map<String, Boolean> flags, int hiddenAtStart,
                                 boolean amoled, Set<String> profiles) {
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Boolean> entry : flags.entrySet()) {
            if (!first) json.append(',');
            first = false;
            json.append('"').append(entry.getKey()).append("\":").append(entry.getValue());
        }
        json.append('}');

        StringBuilder list = new StringBuilder("[");
        boolean firstProfile = true;
        if (profiles != null) {
            for (String profile : profiles) {
                if (profile == null || profile.isEmpty()) continue;
                if (!firstProfile) list.append(',');
                firstProfile = false;
                list.append(quote(profile));
            }
        }
        list.append(']');

        return PREFIX + json + ";window.zbook.hiddenAtStart=" + hiddenAtStart
                + ";window.zbook.amoled=" + amoled + ";window.zbook.profiles=" + list
                + ";\n" + script(context);
    }

    /** JSON string quoting for the one value that comes from the user. */
    /**
     * A JSON string literal, produced by a JSON encoder.
     *
     * <p>This used to be hand-written, which meant it dropped a line feed instead of
     * escaping it and knew nothing about U+2028/U+2029 — the two characters that end
     * a JavaScript string but not a JSON one. Profile paths reach this function, and
     * profile paths come from a page.
     */
    private static String quote(String value) {
        if (value == null) return "\"\"";
        return org.json.JSONObject.quote(value);
    }
}
