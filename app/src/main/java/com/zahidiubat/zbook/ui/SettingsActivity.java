package com.zahidiubat.zbook.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.zahidiubat.zbook.R;
import com.zahidiubat.zbook.Shell;
import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.notify.Alerts;
import com.zahidiubat.zbook.notify.Poll;
import com.zahidiubat.zbook.update.Updater;

/**
 * Settings, built from {@link Feature} so the screen cannot fall out of step
 * with what the injected script and the network filter actually do.
 *
 * <p>{@link #changed} is read by {@code MainActivity.onResume()}, which reloads
 * the page when something that only takes effect on a fresh document (the
 * script flags, the layout) moved.
 */
public final class SettingsActivity extends Activity {

    /** Set by this screen, consumed by MainActivity. */
    public static volatile boolean changed;

    private Prefs prefs;

    /** The block that shows what the updater is doing; rebuilt on every change. */
    private LinearLayout updateCard;

    /** Registered while the screen is visible, so Updater never calls into a dead one. */
    private final Runnable updateWatcher = this::renderUpdate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.applyTheme(this);
        prefs = new Prefs(this);
        // Only a fresh visit clears the flag: this screen recreates itself to apply
        // a colour change, and that must not throw away the notification that
        // something changed.
        if (savedInstanceState == null) changed = false;

        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(Ui.BG);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 24));

        page.addView(topBar());
        page.addView(Ui.text(this, getString(R.string.settings_subtitle), 12.5f, Ui.TEXT_DIM, false));

        // The four things the floating ⋯ used to hide, named, with icons, on the
        // screen that exists to hold them.
        page.addView(Ui.header(this, getString(R.string.settings_section_app)));
        page.addView(action(R.drawable.ic_reload, R.string.action_reload, R.string.action_reload_desc,
                () -> {
                    Shell.request(Shell.RELOAD);
                    finish();
                }));
        page.addView(action(R.drawable.ic_copy, R.string.action_copy_link, R.string.action_copy_link_desc,
                () -> {
                    Shell.request(Shell.COPY_LINK);
                    finish();
                }));
        page.addView(action(R.drawable.ic_diagnostics, R.string.action_diagnostics,
                R.string.action_diagnostics_desc,
                () -> {
                    startActivity(new Intent(this, DiagnosticsActivity.class));
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                }));

        page.addView(Ui.header(this, "Updates"));
        updateCard = Ui.column(this);
        page.addView(updateCard);
        page.addView(Ui.divider(this));

        // The pages the user silenced by long-press. Nothing else in this app is
        // allowed to forget a decision the person made, so here is the undo.
        final int silenced = prefs.hiddenProfiles().size();
        if (silenced > 0) {
            page.addView(Ui.actionRow(this, R.drawable.ic_reload,
                    getResources().getQuantityString(R.plurals.restore_pages, silenced, silenced),
                    getString(R.string.restore_pages_desc), () -> {
                        prefs.clearHiddenProfiles();
                        changed = true;
                        Toast.makeText(this, R.string.restore_pages_done, Toast.LENGTH_SHORT).show();
                        recreate();
                    }));
        }

        Feature.Section current = null;
        for (Feature feature : Feature.values()) {
            if (feature.section != current) {
                current = feature.section;
                page.addView(Ui.header(this, current.title));
            }
            page.addView(featureRow(feature));
            page.addView(Ui.divider(this));
        }

        page.addView(Ui.header(this, getString(R.string.settings_section_layout)));
        page.addView(toggle(Prefs.DESKTOP_MODE, getString(R.string.desktop_mode),
                "Loads www.facebook.com instead of the mobile site. Required for Messages and calls.",
                false));
        page.addView(Ui.divider(this));
        page.addView(toggle(Prefs.PINCH_ZOOM, getString(R.string.settings_pinch_zoom),
                "Allows zooming pages with two fingers.", false));
        page.addView(Ui.divider(this));


        page.addView(Ui.header(this, "Look"));
        page.addView(Ui.toggleRow(this, getString(R.string.settings_amoled),
                getString(R.string.settings_amoled_desc), prefs.amoled(),
                (CompoundButton button, boolean checked) -> {
                    prefs.set(Prefs.AMOLED, checked);
                    changed = true;
                    Ui.applyTheme(this);
                    recreate();
                }));
        page.addView(Ui.divider(this));

        page.addView(Ui.header(this, "Playback"));
        page.addView(toggle(Prefs.PIP, getString(R.string.settings_pip),
                getString(R.string.settings_pip_desc), true));
        page.addView(Ui.divider(this));
        page.addView(toggle(Prefs.BACKGROUND_AUDIO, getString(R.string.settings_background_audio),
                getString(R.string.settings_background_audio_desc), false));
        page.addView(Ui.divider(this));

        page.addView(Ui.header(this, "Notifications"));
        page.addView(notificationRow());
        page.addView(notifFastRow());
        page.addView(notifPanel());
        page.addView(Ui.divider(this));

        page.addView(Ui.header(this, getString(R.string.settings_section_calls)));
        page.addView(toggle(Prefs.KEEP_SCREEN_ON_CALLS, getString(R.string.settings_keep_screen),
                "Keeps the screen awake while a call window is open.", true));

        page.addView(Ui.header(this, "Statistics"));
        page.addView(Ui.text(this, prefs.hiddenTotal() + " items hidden so far, on this phone only",
                13, Ui.TEXT_DIM, false));

        TextView reset = (TextView) Ui.button(this, getString(R.string.settings_reset), Ui.DANGER, () -> {
            prefs.reset();
            changed = true;
            Toast.makeText(this, R.string.settings_reset_done, Toast.LENGTH_SHORT).show();
            recreate();
        });
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetParams.topMargin = Ui.dp(this, 28);
        page.addView(reset, resetParams);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        // The status bar, the cutout and the keyboard, at the one root there is.
        Ui.inset(scroll, 0, 0, 0, 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Updater.watch(updateWatcher);
        renderUpdate();
        // Slow connection or not, this is a few kilobytes of JSON at most, and never
        // more often than every six hours. The download itself is always a deliberate
        // tap.
        Updater.checkIfStale(this);
    }

    @Override
    protected void onPause() {
        Updater.forget(updateWatcher);
        super.onPause();
    }

    /**
     * What the updater is doing, in one block: the version installed, the sentence
     * that explains the current state, a progress line while bytes are moving, and
     * one button that is the next thing to do.
     */
    private void renderUpdate() {
        if (updateCard == null) return;
        updateCard.removeAllViews();
        Updater.State state = Updater.state();
        String installed = Updater.installedVersion(this);

        LinearLayout block = Ui.column(this);
        block.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 12));
        block.addView(Ui.text(this, getString(R.string.app_name) + " " + installed,
                15.5f, Ui.TEXT, false));

        TextView detail = Ui.text(this, describe(state, installed), 12.5f, Ui.TEXT_DIM, false);
        detail.setPadding(0, Ui.dp(this, 4), 0, 0);
        block.addView(detail);

        if (state.kind == Updater.Kind.DOWNLOADING || state.kind == Updater.Kind.INSTALLING) {
            ProgressBar bar = new ProgressBar(this, null,
                    android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setProgress(state.percent());
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 5));
            barParams.topMargin = Ui.dp(this, 10);
            block.addView(bar, barParams);
        }

        // Three test buttons, because "does it work on my phone" has three answers to
        // check separately: a count, a message with a reply box, and a call that may
        // cover the lock screen. Each posts through the same code a real one uses.
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = Ui.dp(this, 8);
        half.topMargin = Ui.dp(this, 12);
        buttons.addView(Ui.button(this, getString(R.string.settings_notif_test_message),
                Ui.ACCENT, () -> {
                    Poll.testMessage(this);
                    Toast.makeText(this, R.string.settings_notif_test_message_desc,
                            Toast.LENGTH_LONG).show();
                }), half);
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        second.topMargin = Ui.dp(this, 12);
        buttons.addView(Ui.button(this, getString(R.string.settings_notif_test_call),
                Ui.TEXT, () -> {
                    Poll.testCall(this);
                    Toast.makeText(this, R.string.settings_notif_test_call_desc,
                            Toast.LENGTH_LONG).show();
                }), second);
        box.addView(buttons);

        LinearLayout more = new LinearLayout(this);
        more.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams third = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        third.rightMargin = Ui.dp(this, 8);
        third.topMargin = Ui.dp(this, 8);
        more.addView(Ui.button(this, "Test notification", Ui.TEXT_DIM, () -> {
            Poll.testAlert(this);
            Toast.makeText(this, "Posted through the same channel a real alert uses. "
                    + "Nothing appeared means the permission or the channel, not the page.",
                    Toast.LENGTH_LONG).show();
        }), third);
        LinearLayout.LayoutParams fourth = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fourth.topMargin = Ui.dp(this, 8);
        more.addView(Ui.button(this, "Check now", Ui.TEXT, this::checkNow), fourth);
        box.addView(more);

        TextView limits = Ui.text(this, getString(R.string.settings_notif_limits),
                12.5f, Ui.TEXT_DIM, false);
        limits.setPadding(0, Ui.dp(this, 14), 0, 0);
        box.addView(limits);
        return box;
    }

    /** Runs one real poll and reports what it saw, without waiting for the scheduler. */
    private void checkNow() {
        Toast.makeText(this, "Checking…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String summary = Poll.check(this, false).summary();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this, summary, Toast.LENGTH_LONG).show();
                recreate();
            });
        }, "zbook-check").start();
    }

    /** The four states, in one short paragraph. */
    private String notifState() {
        StringBuilder state = new StringBuilder();
        boolean permitted = checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        state.append("Permission: ").append(permitted ? "granted" : "NOT granted");
        state.append(" · channels: ").append(Alerts.channelState(this))
                .append(", ").append(Alerts.state(this, Alerts.CHANNEL_MESSAGES))
                .append(", ").append(Alerts.state(this, Alerts.CHANNEL_CALLS));
        state.append("\nScheduled: job ").append(Poll.jobScheduled(this) ? "on" : "off")
                .append(", backup alarm ").append(Poll.alarmScheduled(this) ? "on" : "off");
        long last = prefs.lastPoll();
        state.append("\nLast check: ");
        if (last == 0) {
            state.append("never");
        } else {
            long minutes = Math.max(0, (System.currentTimeMillis() - last) / 60000L);
            state.append(minutes < 1 ? "just now" : minutes + " min ago");
        }
        state.append(". Checks never run while the app is open — the counts are on screen.");
        return state.toString();
    }

    /**
     * Enabling this has two side effects the generic row cannot express: the job
     * has to be scheduled, and Android 13+ needs the notification permission.
     */
    /**
     * Five minutes or fifteen.
     *
     * <p>The one setting that decides whether a message notification feels like a
     * notification at all, stated with its cost instead of hidden behind "instant".
     */
    private View notifFastRow() {
        return Ui.toggleRow(this,
                getString(R.string.settings_notif_fast),
                getString(R.string.settings_notif_fast_desc),
                prefs.get(Prefs.NOTIF_FAST, true),
                (CompoundButton button, boolean checked) -> {
                    prefs.set(Prefs.NOTIF_FAST, checked);
                    Poll.schedule(this, prefs.get(Prefs.NOTIF_POLL, true));
                    changed = true;
                });
    }

    private View notificationRow() {
        return Ui.toggleRow(this,
                getString(R.string.settings_notifications),
                getString(R.string.settings_notifications_desc),
                prefs.get(Prefs.NOTIF_POLL, true),
                (CompoundButton button, boolean checked) -> {
                    prefs.set(Prefs.NOTIF_POLL, checked);
                    Poll.schedule(this, checked);
                    if (checked && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(
                                new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4200);
                    }
                    changed = true;
                });
    }

    private View action(int icon, int title, int description, Runnable run) {
        LinearLayout row = (LinearLayout) Ui.actionRow(this, icon, getString(title),
                getString(description), run);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(this, 8);
        row.setLayoutParams(params);
        return row;
    }

    private View toggle(String key, String title, String description, boolean fallback) {
        return Ui.toggleRow(this, title, description, prefs.get(key, fallback),
                (CompoundButton button, boolean checked) -> {
                    prefs.set(key, checked);
                    changed = true;
                });
    }
}
