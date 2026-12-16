package com.zahidiubat.zbook.notify;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;
import com.zahidiubat.zbook.R;

import java.util.ArrayList;
import java.util.List;

/**
 * The Android notifications a poll produces, and taking them back.
 *
 * <p>Three channels, because they are three different things to a person holding
 * the phone: a message (high importance, a name, a preview, a reply), a call
 * (high importance, shown over the locked screen), and everything else (quiet).
 *
 * <p>Every notification is built here and nowhere else, so the thing the test
 * button posts is the thing a real message posts — same channel, same importance,
 * same reply action. When nothing appears, the reason is a permission or a channel
 * setting, not a selector in a parser.
 */
public final class Alerts {

    private static final String TAG = "zBook/Alerts";

    /** Notifications, friend requests, and anything a count is enough for. */
    public static final String CHANNEL_ALERTS = "zbook_alerts";
    /** Messages: high importance, so they arrive at once and show a preview. */
    public static final String CHANNEL_MESSAGES = "zbook_messages";
    /** Calls: high importance and allowed over the locked screen. */
    public static final String CHANNEL_CALLS = "zbook_calls";

    /** Ids are per kind so one replaces one; the message id carries its thread. */
    private static final int CALL_ID = 2004;

    private Alerts() {
    }

    public static void ensureChannels(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;

        NotificationChannel alerts = new NotificationChannel(
                CHANNEL_ALERTS,
                context.getString(R.string.alerts_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        alerts.setDescription(context.getString(R.string.alerts_channel_desc));
        alerts.setShowBadge(true);
        manager.createNotificationChannel(alerts);

        NotificationChannel messages = new NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.messages_channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        messages.setDescription(context.getString(R.string.messages_channel_desc));
        messages.setShowBadge(true);
        messages.enableVibration(true);
        manager.createNotificationChannel(messages);

        NotificationChannel calls = new NotificationChannel(
                CHANNEL_CALLS,
                context.getString(R.string.calls_channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        calls.setDescription(context.getString(R.string.calls_channel_desc));
        calls.setShowBadge(true);
        // Ringing-shaped: the screen turns on and a call alert is allowed to be
        // shown over the lock screen, which is the whole point of a call channel.
        calls.setBypassDnd(false);
        calls.enableVibration(true);
        calls.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(calls);
    }

    /** Kept for older call sites: the quiet channel, by count. */
    public static void ensureChannel(Context context) {
        ensureChannels(context);
    }

    /**
     * The channel's own state: {@code "on"}, {@code "blocked"} or {@code "not created yet"}.
     *
     * <p>The third thing that eats an alert silently. A granted permission, a scheduled
     * job and a correct counter still produce nothing when the user muted the channel
     * in Android's settings — so the app says so instead of pretending it delivered.
     */
    public static String channelState(Context context) {
        return state(context, CHANNEL_ALERTS);
    }

    /** The same answer for one named channel. Diagnostics row. */
    public static String state(Context context, String channelId) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return "unknown";
        NotificationChannel channel = manager.getNotificationChannel(channelId);
        if (channel == null) return "not created yet";
        return channel.getImportance() == NotificationManager.IMPORTANCE_NONE ? "blocked" : "on";
    }

    /**
     * A count, for whatever has no better shape.
     *
     * <p>A message count goes on the messages channel even when the page gave no name:
     * the person asked to be told about messages, and a message alert that arrives
     * silently because a selector changed is the failure mode this app keeps having.
     * Everything else stays quiet.
     */
    public static void post(Context context, Counts.Kind kind, int count) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        ensureChannels(context);

        boolean message = kind == Counts.Kind.MESSAGES;
        String url = "https://m.facebook.com/" + kind.path;
        Notification notification = new Notification.Builder(context,
                message ? CHANNEL_MESSAGES : CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(Counts.describe(kind, count))
                .setContentIntent(open(context, kind.alertId, url))
                .setAutoCancel(true)
                .setCategory(message
                        ? Notification.CATEGORY_MESSAGE : Notification.CATEGORY_SOCIAL)
                .setNumber(count)
                .build();

        notify(context, manager, kind.alertId, notification);
    }

    /**
     * A message, with the sender's name, the words, and a reply box.
     *
     * <p>MessagingStyle is what makes Android draw this like a conversation rather
     * than like a system message: a name, an avatar slot, the text, and — through a
     * RemoteInput action — typing a reply without opening anything. When the page
     * gave names, one notification per thread is posted; when it only gave a count,
     * the count is posted instead, because a nameless "New message" is not news.
     */
    public static void postMessages(Context context, List<Inbox.Thread> threads, int count) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || threads == null || threads.isEmpty()) return;
        ensureChannels(context);

        int shown = 0;
        for (Inbox.Thread thread : threads) {
            if (shown++ >= 4) break;
            int id = messageId(thread.id);

            Person sender = new Person.Builder()
                    .setName(thread.name.isEmpty() ? context.getString(R.string.app_name) : thread.name)
                    .setKey(thread.id)
                    .setImportant(true)
                    .build();

            Notification.MessagingStyle style = new Notification.MessagingStyle(
                    new Person.Builder().setName(context.getString(R.string.app_name)).build())
                    .setConversationTitle(thread.name)
                    .setGroupConversation(false)
                    .addMessage(thread.snippet, System.currentTimeMillis(), sender);

            Notification notification = new Notification.Builder(context, CHANNEL_MESSAGES)
                    .setSmallIcon(R.drawable.ic_bell)
                    .setStyle(style)
                    .setContentTitle(thread.name)
                    .setContentText(thread.snippet)
                    .setContentIntent(open(context, id, thread.url()))
                    .setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setWhen(System.currentTimeMillis())
                    .addAction(replyAction(context, id, thread))
                    .setNumber(count)
                    .build();

            notify(context, manager, id, notification);
        }
    }

    /**
     * A call, allowed to cover the locked screen.
     *
     * <p>A full-screen intent is the only way an app may draw over a lock screen
     * without the person unlocking first, and Android grants it to a notification on an
     * importance-high channel with this permission declared; on some builds the person
     * can still turn it off, and the app says which state this channel is in instead of
     * promising a ring it cannot produce.
     */
    public static void postCall(Context context, String who) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        ensureChannels(context);

        String name = who == null || who.isEmpty() ? context.getString(R.string.call_someone) : who;
        Intent screen = new Intent(context, MainActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(MainActivity.EXTRA_CALL_FROM, name)
                .putExtra(MainActivity.EXTRA_OPEN_URL, "https://m.facebook.com/messages/");
        screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent full = PendingIntent.getActivity(context, CALL_ID, screen,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notification = new Notification.Builder(context, CHANNEL_CALLS)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(context.getString(R.string.call_title, name))
                .setContentText(context.getString(R.string.call_body))
                .setContentIntent(full)
                .setFullScreenIntent(full, true)
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();

        notify(context, manager, CALL_ID, notification);
    }

    /** Removes a thread's notification once its messages have been read. */
    public static void cancelMessage(Context context, String threadId) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(messageId(threadId));
    }

    public static void cancel(Context context, Counts.Kind kind) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(kind.alertId);
    }

    /** The id of the notification that carries one conversation. */
    static int messageId(String threadId) {
        return 3000 + Math.abs(threadId == null ? 0 : threadId.hashCode() % 500);
    }

    private static Notification.Action replyAction(Context context, int id, Inbox.Thread thread) {
        RemoteInput input = new RemoteInput.Builder(ReplyReceiver.KEY_TEXT)
                .setLabel(context.getString(R.string.reply_hint))
                .build();
        Intent intent = new Intent(context, ReplyReceiver.class)
                .setAction(ReplyReceiver.ACTION_REPLY)
                .putExtra(ReplyReceiver.EXTRA_THREAD_ID, thread.id)
                .putExtra(ReplyReceiver.EXTRA_THREAD_URL, thread.url())
                .putExtra(ReplyReceiver.EXTRA_NOTIFICATION_ID, id);
        PendingIntent pending = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(
                R.drawable.ic_bell, context.getString(R.string.reply_action), pending)
                .addRemoteInput(input)
                .setAllowGeneratedReplies(true)
                .build();
    }

    /** A tap opens the page in the app, never in a browser. */
    private static PendingIntent open(Context context, int id, String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url), context, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_OPEN_URL, url);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, id, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void notify(Context context, NotificationManager manager, int id,
                               Notification notification) {
        try {
            manager.notify(id, notification);
        } catch (SecurityException denied) {
            // POST_NOTIFICATIONS not granted; the poll still records the counts.
            Log.i(TAG, "no permission to post notifications", denied);
        }
    }

    /**
     * What the settings screen promises, in words the app can keep.
     *
     * <p>Written because the honest answer for Messenger is narrower than "like the
     * real app": a page poll can see a message when the page lists it, and it can see
     * a call once Facebook has written a notification about it. A ringing call inside
     * Messenger, and a message that arrives while the poll is asleep, are outside what
     * an app without push notification service can observe.
     */
    public static List<String> notes(Context context) {
        List<String> notes = new ArrayList<>();
        notes.add(context.getString(R.string.notif_note_messages, state(context, CHANNEL_MESSAGES)));
        notes.add(context.getString(R.string.notif_note_calls, state(context, CHANNEL_CALLS)));
        return notes;
    }
}
