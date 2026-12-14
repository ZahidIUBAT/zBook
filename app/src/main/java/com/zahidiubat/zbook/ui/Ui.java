package com.zahidiubat.zbook.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Hand-built widgets.
 *
 * <p>There is no Material Components dependency on purpose: a settings screen
 * is a column of rows with a title, a sentence and a switch, which is thirty
 * lines here and a theming fight with any design library.
 */
public final class Ui {

    public static final int BG = 0xFF0B0F14;
    public static final int SURFACE = 0xFF141A21;
    public static final int STROKE = 0xFF253040;
    public static final int TEXT = 0xFFE8EEF5;
    public static final int TEXT_DIM = 0xFF9AA7B4;
    public static final int ACCENT = 0xFF3DDC97;
    public static final int DANGER = 0xFFFF6B6B;

    private Ui() {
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

    public static TextView floatingButton(Context context, String glyph) {
        TextView view = text(context, glyph, 20, TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(context, 0xE6141A21, 24, true));
        return view;
    }
}
