package com.zahidiubat.zbook.call;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;
import com.zahidiubat.zbook.R;

/**
 * Keeps a call alive while zBook is in the background.
 *
 * <p>Android 14 is explicit about this: an app that is not visible loses
 * microphone access unless it runs a foreground service of type
 * {@code microphone}. Without this service, the call keeps playing the other
 * person's audio but your microphone goes silent the moment the screen locks —
 * the "they can't hear me after a minute" report.
 */
public final class CallService extends Service {

    private static final String CHANNEL_ID = "zbook_call";
    private static final int NOTIFICATION_ID = 0x2B00C;

    /**
     * Android 14 refuses a microphone-typed foreground service that starts while
     * the app is not visible ({@code ForegroundServiceStartNotAllowedException}).
     * The call can still work while the screen is on, so a refusal is logged
     * rather than thrown into the activity.
     */
    public static void start(Context context) {
        try {
            context.startForegroundService(new Intent(context, CallService.class));
        } catch (RuntimeException refused) {
            Log.w("zBook/CallService", "the system refused the call service", refused);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, CallService.class));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createChannel();
        Notification notification = notification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        return START_NOT_STICKY;
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(
                this,
                0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_call)
                .setContentTitle(getString(R.string.call_ongoing))
                .setContentIntent(open)
                .setOngoing(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_CALL)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    private void createChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.call_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.call_channel_desc));
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }
}
