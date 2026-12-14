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
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.zahidiubat.zbook.R;
import com.zahidiubat.zbook.Shell;
import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.notify.Poll;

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

    private View topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6));

        TextView back = Ui.text(this, "‹", 30, Ui.TEXT, false);
        back.setPadding(0, 0, Ui.dp(this, 14), Ui.dp(this, 4));
        back.setOnClickListener(v -> finish());
        bar.addView(back);

        TextView title = Ui.text(this, getString(R.string.settings), 24, Ui.TEXT, true);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return bar;
    }

    private View featureRow(Feature feature) {
        return Ui.toggleRow(this, feature.title, feature.description, prefs.feature(feature),
                (CompoundButton button, boolean checked) -> {
                    prefs.setFeature(feature, checked);
                    changed = true;
                });
    }

    /**
     * Enabling this has two side effects the generic row cannot express: the job
     * has to be scheduled, and Android 13+ needs the notification permission.
     */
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
