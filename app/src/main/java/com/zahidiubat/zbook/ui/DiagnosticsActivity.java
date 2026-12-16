package com.zahidiubat.zbook.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.WebViewFeature;

import com.zahidiubat.zbook.BuildConfig;
import com.zahidiubat.zbook.R;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.diagnostics.SelfTest;
import com.zahidiubat.zbook.notify.Alerts;
import com.zahidiubat.zbook.notify.Poll;
import com.zahidiubat.zbook.web.Net;
import com.zahidiubat.zbook.web.PageHealth;
import com.zahidiubat.zbook.web.PageProbe;

import java.util.List;

/**
 * The screen that answers "is it still working?".
 *
 * <p>One row per blocker, checked against a fixture of Facebook's markup, plus
 * what the environment actually is: which WebView the phone has, whether that
 * WebView supports document-start injection (the difference between blocked
 * before paint and blocked a moment later), and how many network rules loaded.
 *
 * <p>The rows that matter most are the red ones: each is a selector in
 * {@code block.js} that no longer matches, which on a real phone looks like one
 * specific kind of clutter coming back.
 */
public final class DiagnosticsActivity extends Activity {

    private LinearLayout resultsBox;
    private TextView notifStatus;
    private TextView probeBox;
    private Prefs prefs;
    private String lastReport = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.applyTheme(this);
        prefs = new Prefs(this);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        View root = build();
        setContentView(root);
        Ui.inset(root, 0, 0, 0, 0);
        runSelfTest();
    }

    private View build() {
        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(Ui.BG);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 24));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6));
        TextView back = Ui.text(this, "‹", 30, Ui.TEXT, false);
        back.setPadding(0, 0, Ui.dp(this, 14), Ui.dp(this, 4));
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        bar.addView(Ui.text(this, "Diagnostics", 24, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        page.addView(bar);

        page.addView(Ui.header(this, "Blocking self-test"));
        page.addView(Ui.text(this,
                "Runs every blocker against a copy of Facebook's markup held inside the app. "
                        + "If a row is red, a selector in block.js no longer matches the real site — "
                        + "that is the row that explains a kind of clutter coming back.",
                12.5f, Ui.TEXT_DIM, false));

        resultsBox = Ui.column(this);
        resultsBox.setPadding(0, Ui.dp(this, 10), 0, 0);
        page.addView(resultsBox);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, Ui.dp(this, 18), 0, 0);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = Ui.dp(this, 8);
        actions.addView(Ui.button(this, "Run again", Ui.ACCENT, this::runSelfTest), half);
        actions.addView(Ui.button(this, "Copy report", Ui.TEXT, this::copyReport), half);
        page.addView(actions);

        page.addView(Ui.header(this, "Notifications"));
        page.addView(Ui.text(this,
                "Notification polling reads the unread counts out of the mobile site's tab bar with "
                        + "the login's own cookies. Checking here changes nothing: no counters are "
                        + "stored and no alerts are posted.",
                12.5f, Ui.TEXT_DIM, false));
        notifStatus = Ui.text(this, "Not checked yet.", 13.5f, Ui.TEXT, false);
        notifStatus.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        page.addView(notifStatus);
        page.addView(Ui.button(this, "Check notifications now", Ui.ACCENT, this::checkNotifications));
        page.addView(Ui.button(this, "Post a test notification", Ui.TEXT, () -> {
            Poll.testAlert(this);
            Toast.makeText(this, "Posted. Nothing on screen means the permission or the channel.",
                    Toast.LENGTH_LONG).show();
        }));
        // The message and the call, through exactly the code a real one uses. Two more
        // buttons because they are two more things that can fail on their own: a
        // message can arrive without a name, and a call can arrive without the right
        // to cover the lock screen.
        page.addView(Ui.button(this, getString(R.string.settings_notif_test_message), Ui.ACCENT,
                () -> {
                    Poll.testMessage(this);
                    Toast.makeText(this, channelTruth(), Toast.LENGTH_LONG).show();
                }));
        page.addView(Ui.button(this, getString(R.string.settings_notif_test_call), Ui.TEXT,
                () -> {
                    Poll.testCall(this);
                    Toast.makeText(this, channelTruth(), Toast.LENGTH_LONG).show();
                }));
        // The scheduling facts, not the counters: when the job is missing or the
        // last check is hours old, that is the answer to "why was I not told?".
        page.addView(Ui.text(this, pollingState(), 12.5f, Ui.TEXT_DIM, false));

        page.addView(Ui.header(this, "The live page"));
        page.addView(Ui.text(this,
                "The self-test above proves the rules match a copy of Facebook\u2019s markup. "
                        + "This asks the page on the screen right now: how many posts it has, whether "
                        + "the script is running in it, and the HTML of anything that looks like an ad "
                        + "label. The answer is copied to the clipboard.",
                12.5f, Ui.TEXT_DIM, false));
        probeBox = Ui.text(this, "Not asked yet.", 12, Ui.TEXT, false);
        probeBox.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        page.addView(probeBox);
        page.addView(Ui.button(this, "Inspect the live page", Ui.ACCENT, this::probePage));

        // What the last long press actually found. A save that offers nothing is
        // either a press that found no media or a menu that dropped it, and this is
        // the only thing that tells those two apart without guessing.
        page.addView(Ui.header(this, "The last long press"));
        page.addView(Ui.text(this,
                "Everything the page reported under the finger: the files, the sizes it "
                        + "claimed, the stream address when there is no file, and the post. "
                        + "This is what the save sheet was built from.",
                12.5f, Ui.TEXT_DIM, false));
        final TextView pressBox = Ui.text(this,
                com.zahidiubat.zbook.web.Bridge.lastPress().isEmpty()
                        ? "No long press since the app started."
                        : com.zahidiubat.zbook.web.Bridge.lastPress(),
                11.5f, Ui.TEXT, false);
        pressBox.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        page.addView(pressBox);
        // The other half of a video press: what this phone has already downloaded.
        // A DOM with no file is normal; a DOM with no file *and* no captured request
        // is a page that has not played anything yet, and those two need different
        // words in the next report.
        page.addView(Ui.text(this, "Video requests seen: "
                + com.zahidiubat.zbook.media.VideoTraffic.evidence(),
                12, Ui.TEXT_DIM, false));
        page.addView(Ui.button(this, "Copy the last long press", Ui.TEXT, () -> {
            String json = com.zahidiubat.zbook.web.Bridge.lastPress();
            if (json.isEmpty()) return;
            android.content.ClipboardManager manager =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager != null) {
                manager.setPrimaryClip(android.content.ClipData.newPlainText("zBook", json));
            }
        }));

        page.addView(Ui.header(this, "Page health"));
        page.addView(Ui.text(this,
                "A page that never arrived and a page whose process was killed both look like a "
                        + "black screen; they need different answers. The shell counts them, so a "
                        + "screenshot can be explained instead of guessed at.",
                12.5f, Ui.TEXT_DIM, false));

        int crashes = PageHealth.crashes();
        page.addView(row("Renderer crashes", String.valueOf(crashes),
                crashes == 0
                        ? "None since the app started."
                        : "Last one " + ago(PageHealth.lastCrashAt())
                        + (crashes > 1 ? "; the page is rebuilt once, then Retry is offered."
                        : "; the page was rebuilt automatically."),
                crashes == 0));
        page.addView(Ui.divider(this));

        String error = PageHealth.lastError();
        page.addView(row("Last page error", error.isEmpty() ? "none" : "recorded",
                error.isEmpty()
                        ? "No main-frame load has failed since the app started."
                        : error,
                error.isEmpty()));

        page.addView(Ui.header(this, "Environment"));
        page.addView(environment());

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        scroll.addView(page);
        return scroll;
    }

    /** Asks the feed's WebView what it is made of, and copies the answer. */
    private void probePage() {
        probeBox.setText("Asking the page…");
        PageProbe.run(this, (ok, report) -> {
            if (isFinishing() || isDestroyed()) return;
            if (!ok) {
                probeBox.setText("No live page: open the feed first, then come back. "
                        + "(The copy is on the clipboard, too.)");
                return;
            }
            probeBox.setText(report.isEmpty() ? "The page did not answer." : report);
            Toast.makeText(this, "Copied to the clipboard", Toast.LENGTH_SHORT).show();
        });
    }

    private void runSelfTest() {
        resultsBox.removeAllViews();
        resultsBox.addView(Ui.text(this, "Checking…", 14, Ui.TEXT_DIM, false));
        SelfTest.run(this, results -> {
            if (isFinishing() || isDestroyed()) return;
            resultsBox.removeAllViews();
            StringBuilder report = new StringBuilder("zBook " + BuildConfig.VERSION_NAME
                    + " self-test\n");
            for (SelfTest.Result result : results) {
                resultsBox.addView(row(result.title, result.pass ? "pass" : "FAIL",
                        result.detail, result.pass));
                resultsBox.addView(Ui.divider(this));
                report.append(result.pass ? "PASS " : "FAIL ").append(result.title)
                        .append(" — ").append(result.detail).append('\n');
            }
            lastReport = report.toString();
        });
    }

    /**
     * Which channels the test just went through, and whether the system blocks them.
     *
     * <p>A test that says "posted" while the channel is muted is worse than no test:
     * this says the state of all three instead.
     */
    private String channelTruth() {
        return "Quiet: " + Alerts.channelState(this)
                + " · messages: " + Alerts.state(this, Alerts.CHANNEL_MESSAGES)
                + " · calls: " + Alerts.state(this, Alerts.CHANNEL_CALLS);
    }

    /** "4 min ago", "2 h ago" — enough for a person reading a screenshot. */
    private static String ago(long when) {
        if (when <= 0) return "never";
        long seconds = (System.currentTimeMillis() - when) / 1000L;
        if (seconds < 90) return seconds + " s ago";
        long minutes = seconds / 60;
        if (minutes < 90) return minutes + " min ago";
        return (minutes / 60) + " h ago";
    }

    private View row(String title, String status, String detail, boolean ok) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.VERTICAL);
        line.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, title, 14.5f, Ui.TEXT, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(Ui.text(this, status, 12.5f, ok ? Ui.ACCENT : Ui.DANGER, true));
        line.addView(top);

        TextView sub = Ui.text(this, detail, 12, Ui.TEXT_DIM, false);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        line.addView(sub);
        return line;
    }

    private View environment() {
        LinearLayout box = Ui.column(this);

        PackageInfo info = null;
        try {
            info = getPackageManager().getPackageInfo(getPackageName(), 0);
        } catch (Exception ignored) {
            // The version rows below are informational only.
        }
        add(box, "App", BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")"
                + (info == null ? "" : ", target " + info.applicationInfo.targetSdkVersion));

        android.content.pm.PackageInfo webViewPackage = WebView.getCurrentWebViewPackage();
        add(box, "WebView provider", webViewPackage == null
                ? "unknown"
                : webViewPackage.packageName + " " + webViewPackage.versionName);

        String agent;
        try {
            agent = WebSettings.getDefaultUserAgent(this);
        } catch (RuntimeException error) {
            agent = "unavailable: " + error.getClass().getSimpleName();
        }
        add(box, "WebView user agent", agent);

        boolean documentStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
        add(box, "Blocking before first paint", documentStart
                ? "yes — document-start injection is supported"
                : "no — the script is injected as soon as the page paints");

        add(box, "Network filter", Net.ruleCount() + " rules loaded");
        add(box, "Items hidden so far", String.valueOf(prefs.hiddenTotal()));
        return box;
    }

    private void add(LinearLayout box, String label, String value) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.VERTICAL);
        line.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        line.addView(Ui.text(this, label, 13, Ui.TEXT_DIM, false));
        line.addView(Ui.text(this, value, 13.5f, Ui.TEXT, false));
        box.addView(line);
        box.addView(Ui.divider(this));
    }

    /** What the system and the last poll actually did. */
    private String pollingState() {
        Prefs prefs = new Prefs(this);
        StringBuilder state = new StringBuilder();
        state.append("Polling job: ")
                .append(Poll.jobScheduled(this) ? "scheduled" : "not scheduled")
                .append(" \u00b7 backup alarm: ")
                .append(Poll.alarmScheduled(this) ? "set" : "not set")
                .append(" \u00b7 channel: ")
                .append(com.zahidiubat.zbook.notify.Alerts.channelState(this));
        long last = prefs.lastPoll();
        if (last == 0) {
            state.append("\nLast check: never");
        } else {
            long minutes = Math.max(0, (System.currentTimeMillis() - last) / 60000L);
            state.append("\nLast check: ").append(minutes).append(" min ago");
        }
        state.append("\nWebView user agent remembered: ")
                .append(prefs.userAgent() == null ? "not yet" : "yes");
        state.append("\nNotification permission: ")
                .append(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED
                        ? "granted" : "not granted");
        // On HyperOS the job also needs Autostart and "No restrictions", which the
        // app cannot read; saying so here beats leaving it to guesswork.
        state.append("\nIf checks stop happening, set Autostart on and battery saver "
                + "to \"No restrictions\" for zBook.");
        return state.toString();
    }

    private void checkNotifications() {
        notifStatus.setText("Checking…");
        new Thread(() -> {
            Poll.Report report = Poll.check(this, false);
            String text = report.summary();
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) notifStatus.setText(text);
            });
        }, "zbook-diagnose").start();
    }

    private void copyReport() {
        StringBuilder report = new StringBuilder(lastReport);
        report.append('\n').append(environmentText());
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(ClipData.newPlainText("zBook diagnostics", report.toString()));
        Toast.makeText(this, "Diagnostics copied", Toast.LENGTH_SHORT).show();
    }

    private String environmentText() {
        List<SelfTest.Result> results = SelfTest.lastResults();
        return "app " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\n"
                + "webview " + describeWebView() + "\n"
                + "network rules " + Net.ruleCount() + "\n"
                + "results " + (results == null ? "none" : results.size());
    }

    private String describeWebView() {
        android.content.pm.PackageInfo info = WebView.getCurrentWebViewPackage();
        return info == null ? "unknown" : info.packageName + " " + info.versionName;
    }
}
