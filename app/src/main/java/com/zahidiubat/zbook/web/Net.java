package com.zahidiubat.zbook.web;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * The network filter, driven by {@code assets/blocklist.txt}.
 *
 * <p>This class is the Android half — reading the asset, remembering whether the
 * switch is on, answering the WebView. The decisions live in {@link BlockRules},
 * which is plain Java and covered by unit tests.
 *
 * <p>Nothing here tries to be uBlock Origin. A blocked request is answered with
 * an empty body locally, so it never reaches the network stack; the main frame is
 * never blocked, so the app can always load the page; and no request that writes
 * is blocked at all, so the composer and uploads keep working.
 */
public final class Net {

    private static final String TAG = "zBook/Net";
    private static volatile List<BlockRules.Rule> rules = new ArrayList<>();
    private static volatile boolean enabledInBuild = true;

    private Net() {
    }

    public static void setEnabled(boolean enabled) {
        enabledInBuild = enabled;
    }

    /** How many rules the bundled list parsed into; shown in diagnostics. */
    public static int ruleCount() {
        return rules.size();
    }

    public static boolean shouldBlock(Uri uri, boolean isMainFrame, String method) {
        if (!enabledInBuild || isMainFrame || uri == null) return false;
        return BlockRules.blocks(rules, uri.getHost(), uri.getPath(), isMainFrame, method);
    }

    /** Called once, from {@code MainActivity.onCreate}. */
    public static void load(Context context) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open("blocklist.txt")))) {
            String line;
            while ((line = reader.readLine()) != null) lines.add(line);
        } catch (IOException error) {
            Log.w(TAG, "blocklist could not be read; the filter stays empty", error);
        }
        rules = BlockRules.parse(lines);
    }
}
