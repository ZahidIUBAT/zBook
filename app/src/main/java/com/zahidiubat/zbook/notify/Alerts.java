package com.zahidiubat.zbook.notify;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;
import com.zahidiubat.zbook.R;

/** The Android notifications a poll produces, and taking them back. */
public final class Alerts {

    private static final String TAG = "zBook/Alerts";
    private static final String CHANNEL_ID = "zbook_alerts";

    private Alerts() {
    }

    public static void ensureChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.alerts_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.alerts_channel_desc));
        channel.setShowBadge(true);
        manager.createNotificationChannel(channel);
    }

    /**
     * The channel's own state: {@code "on"}, {@code "blocked"} or {@code "not created yet"}.
     *
     * <p>The third thing that eats an alert silently. A granted permission, a scheduled
     * job and a correct counter still produce nothing when the user muted the channel
     * in Android's settings — so the app says so instead of pretending it delivered.
     */
    public static String channelState(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return "unknown";
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL_ID);
        if (channel == null) return "not created yet";
        return channel.getImportance() == NotificationManager.IMPORTANCE_NONE ? "blocked" : "on";
    }

    public static void post(Context context, Counts.Kind kind, int count) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        ensureChannel(context);

        String url = "https://m.facebook.com/" + kind.path;
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(url), context, MainActivity.class);
        open.putExtra(MainActivity.EXTRA_OPEN_URL, url);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent pending = PendingIntent.getActivity(
                context,
                kind.alertId,
                open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notification = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(Counts.describe(kind, count))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_SOCIAL)
                .setNumber(count)
                .build();

        try {
            manager.notify(kind.alertId, notification);
        } catch (SecurityException denied) {
            // POST_NOTIFICATIONS not granted; the poll still records the counts.
            Log.i(TAG, "no permission to post notifications", denied);
        }
    }

    public static void cancel(Context context, Counts.Kind kind) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(kind.alertId);
    }
}
