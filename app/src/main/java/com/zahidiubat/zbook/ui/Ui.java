package com.zahidiubat.zbook.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.zahidiubat.zbook.data.Prefs;

/**
 * Hand-built widgets.
 *
 * <p>There is no Material Components dependency on purpose: a settings screen
 * is a column of rows with a title, a sentence and a switch, which is thirty
 * lines here and a theming fight with any design library.
 */
public final class Ui {

    /**
     * Chosen once per screen by {@link #applyTheme(Context)}. Deliberately not
     * {@code final}: a compile-time constant would be inlined into every widget at
     * build time, and the AMOLED switch could never change anything.
     */
    public static int BG = Palette.background(false);
    public static int SURFACE = Palette.surface(false);
    public static int STROKE = Palette.stroke(false);

    public static final int TEXT = 0xFFE8EEF5;
    public static final int TEXT_DIM = 0xFF9AA7B4;
    public static final int ACCENT = 0xFF3DDC97;
    public static final int DANGER = 0xFFFF6B6B;

    private Ui() {
    }

    /** Reads the chosen palette. Call from {@code onCreate}, before building views. */
    public static void applyTheme(Context context) {
        boolean amoled = new Prefs(context).amoled();
        BG = Palette.background(amoled);
        SURFACE = Palette.surface(amoled);
        STROKE = Palette.stroke(amoled);
    }

    /** Same, and repaints the window behind the views (status and navigation bars). */
    public static void applyTheme(Activity activity) {
        applyTheme((Context) activity);
        if (activity.getWindow() == null) return;
        activity.getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        activity.getWindow().setStatusBarColor(BG);
        activity.getWindow().setNavigationBarColor(BG);
    }

    /**
     * Pads a root view for the status bar, the cutout and the keyboard.
     *
     * <p>The feed and the Messages layer have done this since v0.11.0; Settings,
     * Diagnostics and the sheet still used fixed padding, which is why the bottom
     * of the sheet could sit under the gesture bar and the top of Diagnostics under
     * the status bar. One helper, applied at the root of every surface.
     */
    public static void inset(final View root, final float baseLeft, final float baseTop,
                             final float baseRight, final float baseBottom) {
        if (root == null) return;
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars()
                            | android.view.WindowInsets.Type.displayCutout());
            android.graphics.Insets ime = insets.getInsets(android.view.WindowInsets.Type.ime());
            Context context = view.getContext();
            int left = dp(context, baseLeft) + bars.left;
            int top = dp(context, baseTop) + bars.top;
            int right = dp(context, baseRight) + bars.right;
            int bottom = dp(context, baseBottom) + Math.max(bars.bottom, ime.bottom);
            view.setPadding(left, top, right, bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Context context, CharSequence value, float sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setLineSpacing(dp(context, 2), 1f);
        return view;
    }

    public static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public static View divider(Context context) {
        View line = new View(context);
        line.setBackgroundColor(STROKE);
        line.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 0.6f))));
        return line;
    }

    public static GradientDrawable rounded(Context context, int color, float radiusDp, boolean stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (stroke) drawable.setStroke(Math.max(1, dp(context, 1)), STROKE);
        return drawable;
    }

    public static View header(Context context, String title) {
        TextView view = text(context, title, 12, ACCENT, true);
        view.setLetterSpacing(0.12f);
        view.setAllCaps(true);
        view.setPadding(0, dp(context, 22), 0, dp(context, 8));
        return view;
    }

    /** A settings row: title and one-line explanation on the left, switch right. */
    public static View toggleRow(Context context, String title, String description,
                                 boolean checked, CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(context, 10), 0, dp(context, 10));

        LinearLayout labels = column(context);
        labels.addView(text(context, title, 15.5f, TEXT, false));
        if (description != null && !description.isEmpty()) {
            TextView detail = text(context, description, 12.5f, TEXT_DIM, false);
            detail.setPadding(0, dp(context, 3), dp(context, 12), 0);
            labels.addView(detail);
        }
        row.addView(labels, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch toggle = new Switch(context);
        toggle.setChecked(checked);
        toggle.setShowText(false);
        toggle.setOnCheckedChangeListener(listener);
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchParams.leftMargin = dp(context, 12);
        row.addView(toggle, switchParams);
        return row;
    }

    public static View button(Context context, String label, int textColor, Runnable action) {
        TextView view = text(context, label, 15, textColor, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(context, 18), dp(context, 13), dp(context, 18), dp(context, 13));
        view.setBackground(rounded(context, SURFACE, 14, true));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    /**
     * A settings line that does something: icon, title, explanation, chevron.
     *
     * <p>The floating button this app used to carry hid four actions behind a
     * glyph with no label. This is the replacement: the same actions, named, on
     * the screen that already exists to hold them.
     */
    public static View actionRow(Context context, int icon, String title, String description,
                                 Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(context, 12), 0, dp(context, 12));
        row.setBackground(rounded(context, SURFACE, 14, true));

        ImageView image = new ImageView(context);
        image.setImageResource(icon);
        image.setColorFilter(ACCENT);
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(
                dp(context, 22), dp(context, 22));
        imageParams.leftMargin = dp(context, 14);
        imageParams.rightMargin = dp(context, 14);
        row.addView(image, imageParams);

        LinearLayout labels = column(context);
        labels.addView(text(context, title, 15.5f, TEXT, false));
        if (description != null && !description.isEmpty()) {
            TextView detail = text(context, description, 12.5f, TEXT_DIM, false);
            detail.setPadding(0, dp(context, 3), dp(context, 10), 0);
            labels.addView(detail);
        }
        row.addView(labels, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = text(context, "\u203A", 22, TEXT_DIM, false);
        chevron.setPadding(0, 0, dp(context, 14), 0);
        row.addView(chevron);

        row.setOnClickListener(v -> {
            // A press that ends where it started, without a ripple: the sheet and
            // the feed use the same gesture language.
            row.animate().alpha(0.6f).setDuration(70)
                    .withEndAction(() -> row.animate().alpha(1f).setDuration(110).start())
                    .start();
            action.run();
        });
        return row;
    }

    public static TextView floatingButton(Context context, String glyph) {
        TextView view = text(context, glyph, 20, TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(context, SURFACE, 24, true));
        return view;
    }
}
