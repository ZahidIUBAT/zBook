package com.zahidiubat.zbook.web;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A tiny network filter, driven by {@code assets/blocklist.txt}.
 *
 * <p>Only two rule shapes are supported, because that is all this app needs:
 *
 * <pre>
 *   ||host^        block the host and every subdomain of it
 *   ||host/path    block that path (and everything under it) on that host
 * </pre>
 *
 * <p>Nothing here tries to be uBlock Origin. Rules are matched literally against
 * the request host and path, a blocked request is answered with an empty body
 * locally (it never reaches the network stack), and the main frame is never
 * blocked so the app can always load the page itself.
 */
public final class Net {

    private static final String TAG = "zBook/Net";
    private static List<Rule> rules;
    private static boolean enabledInBuild = true;

    private static final class Rule {
        final String host;
        final String path; // null means "whole host"

        Rule(String host, String path) {
            this.host = host;
            this.path = path;
        }
    }

    private Net() {
    }

    public static void setEnabled(boolean enabled) {
        enabledInBuild = enabled;
    }

    /** How many rules the bundled list parsed into; shown in diagnostics. */
    public static int ruleCount() {
        List<Rule> current = rules;
        return current == null ? 0 : current.size();
    }

    public static boolean shouldBlock(Uri uri, boolean isMainFrame) {
        if (!enabledInBuild || isMainFrame || uri == null) return false;
        String host = uri.getHost();
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        String path = uri.getPath() == null ? "/" : uri.getPath();

        List<Rule> current = rules;
        if (current == null) return false;
        for (Rule rule : current) {
            if (!host.equals(rule.host) && !host.endsWith("." + rule.host)) continue;
            if (rule.path == null || path.startsWith(rule.path)) return true;
        }
        return false;
    }

    /** Called once, from {@code MainActivity.onCreate}. */
    public static void load(Context context) {
        List<Rule> parsed = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open("blocklist.txt")))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("!") || line.startsWith("#")) continue;
                if (!line.startsWith("||")) continue;
                line = line.substring(2);
                if (line.endsWith("^")) {
                    parsed.add(new Rule(line.substring(0, line.length() - 1).toLowerCase(Locale.ROOT), null));
                } else {
                    int slash = line.indexOf('/');
                    if (slash <= 0) continue;
                    parsed.add(new Rule(line.substring(0, slash).toLowerCase(Locale.ROOT),
                            line.substring(slash)));
                }
            }
        } catch (IOException error) {
            Log.w(TAG, "blocklist could not be read; the filter stays empty", error);
        }
        rules = parsed;
    }
}
