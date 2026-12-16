package com.zahidiubat.zbook.notify;

import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;

/**
 * What happens when somebody replies from the notification.
 *
 * <p>The reply is typed into the conversation, not sent behind their back: an app
 * that posts a message to Facebook on its own would need Messenger's own form token
 * and would be sending words the person cannot see before they leave. Instead the
 * text is carried into the thread, put in the composer, and sent from there — one
 * tap, on a page where they can see what they are about to say.
 */
public final class ReplyReceiver extends BroadcastReceiver {

    private static final String TAG = "zBook/Reply";

    public static final String ACTION_REPLY = "com.zahidiubat.zbook.notify.REPLY";
    public static final String KEY_TEXT = "zbook_reply_text";
    public static final String EXTRA_THREAD_ID = "zbook_thread_id";
    public static final String EXTRA_THREAD_URL = "zbook_thread_url";
    public static final String EXTRA_NOTIFICATION_ID = "zbook_notification_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_REPLY.equals(intent.getAction())) return;

        CharSequence typed = null;
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results != null) typed = results.getCharSequence(KEY_TEXT);

        String url = intent.getStringExtra(EXTRA_THREAD_URL);
        if (url == null) url = "https://m.facebook.com/messages/";
        String text = typed == null ? "" : typed.toString().trim();

        Alerts.cancelMessage(context, intent.getStringExtra(EXTRA_THREAD_ID));

        Intent open = new Intent(context, MainActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(MainActivity.EXTRA_OPEN_URL, url)
                .putExtra(MainActivity.EXTRA_REPLY_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            context.startActivity(open);
        } catch (RuntimeException error) {
            // A background start can be refused; the notification is still gone and
            // the thread is one tap away, so this is worth a log and nothing more.
            Log.w(TAG, "could not open the conversation for a reply", error);
        }
    }
}
