package com.zahidiubat.zbook.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.zahidiubat.zbook.R;

/**
 * The screen a call notification shows over a locked phone.
 *
 * <p>A full-screen intent starts the app; something has to look like a call when it
 * does. That something is this card: who, that it is a call on Messenger, and two
 * ways out — answer, which opens the conversation, or dismiss, which puts the phone
 * back. Drawn in code, because a call card that needs a layout file to inflate is a
 * card that can be missing from a build.
 *
 * <p>It covers the page rather than replacing it: dismissing must not cost the person
 * the page they were on.
 */
public final class CallCard {

    private CallCard() {
    }

    /**
     * Draws the card over {@code activity}'s own content and returns the view, so a
     * caller can take it away again.
     */
    public static View show(final Activity activity, String who, final Runnable answer) {
        final FrameLayout overlay = new FrameLayout(activity);
        overlay.setBackgroundColor(0xF00B0F14);
        overlay.setClickable(true);
        // A call UI is a thing you look at, not a thing you scroll behind.
        overlay.setFocusable(true);

        LinearLayout column = Ui.column(activity);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(activity, 28);
        column.setPadding(pad, Ui.dp(activity, 48), pad, Ui.dp(activity, 32));

        TextView label = Ui.text(activity,
                activity.getString(R.string.call_card_label), 12, Ui.ACCENT, true);
        label.setLetterSpacing(0.14f);
        label.setAllCaps(true);
        column.addView(label);

        TextView name = Ui.text(activity, who, 28, Ui.TEXT, true);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setPadding(0, Ui.dp(activity, 14), 0, 0);
        column.addView(name);

        TextView body = Ui.text(activity,
                activity.getString(R.string.call_card_body), 14.5f, Ui.TEXT_DIM, false);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(0, Ui.dp(activity, 10), 0, Ui.dp(activity, 36));
        column.addView(body);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);

        View dismiss = Ui.button(activity,
                activity.getString(R.string.call_card_dismiss), Ui.TEXT_DIM,
                () -> remove(overlay, activity));
        buttons.addView(dismiss, weight(activity));

        View spacer = new View(activity);
        buttons.addView(spacer, new LinearLayout.LayoutParams(Ui.dp(activity, 12), 1));

        View pick = Ui.button(activity,
                activity.getString(R.string.call_card_answer), Color.WHITE,
                () -> {
                    remove(overlay, activity);
                    if (answer != null) answer.run();
                });
        // The answer button is the one a thumb reaches for, and green is what a call
        // screen has taught everyone to look for.
        GradientDrawable green = new GradientDrawable();
        green.setColor(Color.parseColor("#1E7A4D"));
        green.setCornerRadius(Ui.dp(activity, 14));
        pick.setBackground(green);
        buttons.addView(pick, weight(activity));

        column.addView(buttons, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        overlay.addView(column, params);
        activity.addContentView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return overlay;
    }

    private static LinearLayout.LayoutParams weight(Activity activity) {
        return new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private static void remove(View overlay, Activity activity) {
        ViewGroup parent = (ViewGroup) overlay.getParent();
        if (parent != null) parent.removeView(overlay);
        // The call is over; the phone may go back to sleep.
        try {
            activity.setShowWhenLocked(false);
        } catch (RuntimeException ignored) {
            // Not every launcher path keeps the flag; nothing to do about it.
        }
    }
}
