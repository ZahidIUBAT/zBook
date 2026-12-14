package com.zahidiubat.zbook.media;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;
import com.zahidiubat.zbook.R;

/**
 * Keeps audio playing when zBook is in the background.
 *
 * <p>Off unless the user turns it on: most people would rather a video stopped
 * when they left the app.
 *
 * <p>Why a service at all: a WebView playing audio in a background app is the
 * first thing a battery manager kills, and Android 14 requires a typed foreground
 * service before an app may keep working away from the screen. The type is
 * {@code mediaPlayback}, which is exactly what this is — audio the user started
 * and did not stop.
 */
public final class BackgroundAudio extends Service {

    private static final String TAG = "zBook/BackgroundAudio";
    private static final String CHANNEL_ID = "zbook_playback";
    private static final int NOTIFICATION_ID = 0x2B00D;
    /** Also used as the picture-in-picture action. */
    public static final String ACTION_PAUSE = "com.zahidiubat.zbook.PAUSE_PLAYBACK";

    public static void start(Context context) {
        try {
            context.startForegroundService(new Intent(context, BackgroundAudio.class));
        } catch (RuntimeException refused) {
            Log.w(TAG, "the system refused the playback service", refused);
        }
    }

    public static void stop(Context context) {
        try {
            context.stopService(new Intent(context, BackgroundAudio.class));
        } catch (RuntimeException ignored) {
            // Nothing running; nothing to stop.
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // The pause action arrives through the service itself: a broadcast
        // receiver would need to be exported or declared, and both are more
        // surface than this feature earns.
        if (intent != null && ACTION_PAUSE.equals(intent.getAction())) {
            com.zahidiubat.zbook.web.Playback.pause();
            stopSelf();
            return START_NOT_STICKY;
        }
        createChannel();
        startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        return START_NOT_STICKY;
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        PendingIntent pause = PendingIntent.getService(this, 1,
                new Intent(this, BackgroundAudio.class).setAction(ACTION_PAUSE),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(getString(R.string.audio_playing_title))
                .setContentText(getString(R.string.audio_playing_body))
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(
                        null, getString(R.string.audio_pause), pause).build())
                .setOngoing(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    private void createChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.audio_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.audio_channel_desc));
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }
}
