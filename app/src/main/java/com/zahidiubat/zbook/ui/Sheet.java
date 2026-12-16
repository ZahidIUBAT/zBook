package com.zahidiubat.zbook.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * A bottom sheet built out of a {@link Dialog} and a column of rows.
 *
 * <p>Not mentioned in the same breath as Material's bottom sheet on purpose: this
 * app carries no design library, and a sheet is a rounded box with tappable
 * lines. What it does share with the real thing is the behaviour people expect —
 * rises from the bottom, dims the page behind, closes on back or on a tap
 * outside.
 */
public final class Sheet {

    /** One tappable line. The action runs after the sheet has closed. */
    public static final class Row {
        final String label;
        final Runnable action;

        public Row(String label, Runnable action) {
            this.label = label;
            this.action = action;
        }
    }

    private Sheet() {
    }

    public static void show(Activity activity, String title, List<Row> rows) {
        if (activity == null || activity.isFinishing() || rows == null || rows.isEmpty()) return;

        final Dialog dialog = new Dialog(activity);
        LinearLayout box = Ui.column(activity);
        box.setBackground(topRounded(activity, Ui.SURFACE, 22));
        // Bottom padding arrives from the window insets instead (see below): a fixed
        // 24 dp sat under the gesture bar and behind the keyboard.
        Ui.inset(box, 0, 8, 0, 24);

        if (title != null && !title.isEmpty()) {
            TextView header = Ui.text(activity, title, 12, Ui.TEXT_DIM, true);
            header.setLetterSpacing(0.1f);
            header.setAllCaps(true);
            header.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 10),
                    Ui.dp(activity, 20), Ui.dp(activity, 6));
            box.addView(header);
        }

        for (Row row : rows) box.addView(rowView(activity, dialog, row));

        dialog.setContentView(box);
        dialog.show();
        // A sheet that appears is a dialog; one that rises is a sheet.
        box.setTranslationY(Ui.dp(activity, 48));
        box.animate().translationY(0f).setDuration(170).start();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
            }
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.55f);
        }
    }

    private static TextView rowView(Activity activity, Dialog dialog, Row row) {
        TextView view = Ui.text(activity, row.label, 16, Ui.TEXT, false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 16),
                Ui.dp(activity, 20), Ui.dp(activity, 16));
        view.setBackground(pressable());
        view.setOnClickListener(v -> {
            dialog.dismiss();
            if (row.action != null) row.action.run();
        });
        return view;
    }

    private static Drawable pressable() {
        StateListDrawable states = new StateListDrawable();
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(0x1FFFFFFF);
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        GradientDrawable idle = new GradientDrawable();
        idle.setColor(Color.TRANSPARENT);
        states.addState(new int[0], idle);
        return states;
    }

    /** Rounded at the top only, so the sheet reads as attached to the screen edge. */
    private static GradientDrawable topRounded(Context context, int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        float r = Ui.dp(context, radiusDp);
        drawable.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return drawable;
    }
}
