package com.zahidiubat.zbook.notify;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;

import com.zahidiubat.zbook.R;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.web.Urls;
import android.webkit.CookieManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Polls Facebook for unread counters and turns a rise into an Android
 * notification.
 *
 * <p>This is a plain HTTPS GET carrying the WebView's cookies — no hidden
 * WebView, no headless browser, no Meta API. It reads the tab bar out of the
 * mobile site's HTML (see {@link Counts}), which is the whole trick: the counts
 * are in server-rendered markup, so a request of a few kilobytes replaces
 * spinning up Chromium every fifteen minutes.
 *
 * <p>Two rules keep it safe:
 * <ul>
 *   <li><b>Redirects are followed by hand, and only to https facebook.com.</b>
 *       {@link HttpURLConnection} would happily forward the login cookie to
 *       wherever a redirect points; that is a session-stealing bug waiting for
 *       one DNS entry.</li>
 *   <li><b>A page without the tab bar is not a zero.</b> Login walls, error
 *       pages and interstitials all arrive as HTTP 200; treating them as "0
 *       unread" would clear every alert and then re-alert on the next rise.</li>
 * </ul>
 */
public final class Poll {

    private static final String TAG = "zBook/Poll";
    private static final String HOME = "https://m.facebook.com/";
    private static final String NOTIFICATIONS_PAGE = HOME + "notifications/";
    private static final int JOB_ID = 4301;
    private static final int ALARM_ID = 4302;
    /**
     * How often the alarm asks for a check.
     *
     * <p>Fifteen minutes is the job's floor and it is what a quiet app should ask for.
     * A message, though, is not a number that can wait a quarter of an hour — the
     * whole point of a notification is that it arrives near the moment it happened —
     * so when the person has messages switched on, the alarm asks every five minutes
     * and the tick decides whether the last check is old enough to be worth an HTTPS
     * GET. The web page is a few hundred kilobytes and the poll is one request; that
     * is the battery cost of "instant", stated plainly rather than hidden.
     */
    private static final long ALARM_PERIOD_FAST = 5 * 60 * 1000L;
    private static final long ALARM_PERIOD_SLOW = 15 * 60 * 1000L;
    /** A tick only polls when the last real check is at least this old. */
    public static final String ACTION_TICK = "com.zahidiubat.zbook.notify.TICK";
    private static final String STORE = "zbook_notif";
    private static final int MAX_REDIRECTS = 4;
    /** A catch-up check runs if the job has not managed one in this long. */
    private static final long CATCH_UP_AFTER = 30 * 60 * 1000L;
    private static final String MESSAGES_PAGE = "https://m.facebook.com/messages/";
    private static final String FALLBACK_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/140.0.0.0 Mobile Safari/537.36";

    /** False while the app is on screen: the badges are already in front of the user. */
    public static volatile boolean appVisible = true;

    /** What a check found, for diagnostics and for the job's log. */
    public static final class Report {
        public final boolean signedIn;
        public final boolean pageOk;
        public final Map<Counts.Kind, Integer> counts;
        public final String detail;

        Report(boolean signedIn, boolean pageOk, Map<Counts.Kind, Integer> counts, String detail) {
            this.signedIn = signedIn;
            this.pageOk = pageOk;
            this.counts = counts;
            this.detail = detail;
        }

        public String summary() {
            if (!signedIn) return "Not signed in — open Facebook in zBook once.";
            if (!pageOk) return detail;
            if (counts.isEmpty()) return "The page carried no counters.";
            StringBuilder text = new StringBuilder();
            for (Map.Entry<Counts.Kind, Integer> entry : counts.entrySet()) {
                if (text.length() > 0) text.append(" · ");
                text.append(entry.getKey().tab).append(' ').append(entry.getValue());
            }
            return text.toString();
        }
    }

    private Poll() {
    }

    /** Periodic check every 15 minutes, the shortest a job may be scheduled for. */
    public static void schedule(Context context, boolean enabled) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null) return;
        if (!enabled) {
            scheduler.cancel(JOB_ID);
            return;
        }
        if (scheduler.getPendingJob(JOB_ID) == null) {
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, PollService.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(15 * 60 * 1000L)
                    .setPersisted(true)
                    .build();
            try {
                scheduler.schedule(job);
            } catch (IllegalArgumentException error) {
                Log.w(TAG, "the system refused the polling job", error);
            }
        }
        alarm(context, true);
    }

    /** Five minutes when messages are on, fifteen when only the quiet counter is. */
    private static long period(Context context) {
        return new Prefs(context).get(Prefs.NOTIF_FAST, true)
                ? ALARM_PERIOD_FAST : ALARM_PERIOD_SLOW;
    }

    /**
     * The second, cruder timer: an inexact repeating alarm.
     *
     * <p>The job is the right mechanism and it is the one every battery manager
     * defers. On HyperOS, MIUI and their relatives a periodic job can be postponed for
     * hours while the phone sits in a pocket — and "I kept it on no restrictions and
     * autostart" is exactly the case where the job still does not run on time. An
     * alarm needs no quota, survives Doze batching, and is what the system clock is
     * for. The tick is cheap: it polls only if the last real check is old enough, so
     * when the job *is* running the alarm costs one comparison.
     */
    private static void alarm(Context context, boolean enabled) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        if (manager == null) return;
        Intent tick = new Intent(context, PollReceiver.class).setAction(ACTION_TICK);
        PendingIntent pending = PendingIntent.getBroadcast(context, ALARM_ID, tick,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (!enabled) {
            manager.cancel(pending);
            return;
        }
        try {
            long period = period(context);
            manager.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + period, period, pending);
        } catch (RuntimeException error) {
            Log.w(TAG, "the system refused the polling alarm", error);
        }
    }

    /** True when the backup alarm is registered. Diagnostics shows this. */
    public static boolean alarmScheduled(Context context) {
        return PendingIntent.getBroadcast(context, ALARM_ID,
                new Intent(context, PollReceiver.class).setAction(ACTION_TICK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE) != null;
    }

    /**
     * One tick from the alarm: poll only if the last real check is stale.
     *
     * <p>Runs on the receiver's own thread (see {@link PollReceiver}); it is the same
     * work the periodic job does, minus the waiting.
     */
    public static void maybeTick(Context context) {
        Context app = context.getApplicationContext();
        Prefs prefs = new Prefs(app);
        if (!prefs.get(Prefs.NOTIF_POLL, true)) return;
        alarm(app, true);       // re-arm: a reboot or a settings reset clears alarms
        long quiet = prefs.get(Prefs.NOTIF_FAST, true) ? 4 * 60 * 1000L : 10 * 60 * 1000L;
        if (System.currentTimeMillis() - prefs.lastPoll() < quiet) return;
        try {
            check(app, true);
        } catch (RuntimeException error) {
            Log.w(TAG, "alarm poll failed", error);
        }
    }

    /**
     * Posts the alert the user asked for, without waiting for a message.
     *
     * <p>"Does it work on my phone?" cannot be answered by explaining permissions. A
     * button that posts a notification through the same channel, with the same
     * permission and the same manager, answers it in a second — and if nothing
     * appears, the reason is a permission or a channel, not a selector in a parser.
     */
    public static void testAlert(Context context) {
        Alerts.ensureChannels(context);
        Alerts.post(context, Counts.Kind.MESSAGES, 1);
    }

    /**
     * A message notification, shaped exactly like a real one, with a made-up
     * conversation.
     *
     * <p>"Does the reply box work on my phone?" is a question only the phone can
     * answer, and the honest way to ask it is to post the same notification the poll
     * posts. Nothing is sent anywhere: the reply opens the real messages page.
     */
    public static void testMessage(Context context) {
        Alerts.ensureChannels(context);
        java.util.List<Inbox.Thread> sample = new java.util.ArrayList<>();
        sample.add(Inbox.sample());
        Alerts.postMessages(context, sample, 1);
    }

    /** The call alert, full-screen intent and all, without waiting for a call. */
    public static void testCall(Context context) {
        Alerts.ensureChannels(context);
        Alerts.postCall(context, context.getString(R.string.call_test_name));
    }

    /** True when the system currently holds the periodic job. */
    public static boolean jobScheduled(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        return scheduler != null && scheduler.getPendingJob(JOB_ID) != null;
    }

    /**
     * Runs a check if the job has been quiet for a while.
     *
     * <p>HyperOS, MIUI and every other aggressive battery manager will postpone or
     * drop periodic jobs; when they do, the first alert would otherwise arrive
     * whenever the system felt like it. Opening the app is the one moment we know
     * the phone is awake, so that is when a stale poll is refreshed — silently,
     * because the app is on screen and the counts are already visible.
     */
    public static void maybeCatchUp(Context context) {
        final Context app = context.getApplicationContext();
        Prefs prefs = new Prefs(app);
        if (!prefs.get(Prefs.NOTIF_POLL, true)) return;
        if (System.currentTimeMillis() - prefs.lastPoll() < CATCH_UP_AFTER) return;
        new Thread(() -> {
            try {
                check(app, true);
            } catch (RuntimeException error) {
                Log.w(TAG, "catch-up poll failed", error);
            }
        }, "zbook-catchup").start();
    }

    /**
     * One check. With {@code alert} false nothing is stored and nothing is
     * posted — that is the mode the diagnostics screen uses, so looking at the
     * counters does not silence the next real alert.
     */
    public static Report check(Context context, boolean alert) {
        String cookies = CookieManager.getInstance().getCookie(HOME);
        if (cookies == null || !cookies.contains("c_user=")) {
            return new Report(false, false, Collections.emptyMap(), "Not signed in");
        }

        // Two pages, because one of them stopped carrying the tab bar on this phone.
        // /notifications/ is the obvious source; the home page is the one that is
        // always rendered by whichever shell Facebook is testing this month. The first
        // page that yields counters wins, and when neither does the report carries the
        // evidence instead of an opinion.
        String html;
        StringBuilder tried = new StringBuilder();
        for (String page : new String[]{NOTIFICATIONS_PAGE, HOME}) {
            try {
                html = fetch(page, cookies, userAgent(context));
            } catch (IOException error) {
                tried.append(page.endsWith("notifications/") ? "notifications page: " : "feed: ")
                        .append(error.getMessage() == null ? "failed" : error.getMessage()).append(". ");
                continue;
            }

            if (!Counts.looksLikeMobileSite(html)) {
                tried.append(page.endsWith("notifications/") ? "notifications page: " : "feed: ")
                        .append("not the mobile site (").append(html.length()).append(" bytes). ");
                continue;
            }

            Map<Counts.Kind, Integer> now = Counts.parse(html);
            java.util.Set<Counts.Kind> present = Counts.tabsPresent(html);
            if (now.isEmpty()) {
                tried.append(page.endsWith("notifications/") ? "notifications page: " : "feed: ")
                        .append("no counters of ").append(present.size())
                        .append(" tabs present — ").append(Counts.evidence(html)).append(". ");
                continue;
            }

            if (alert) apply(context, now, present, cookies, userAgent(context));
            return new Report(true, true, now, "ok");
        }
        return new Report(true, false, Collections.emptyMap(),
                tried.length() == 0 ? "No counters on the page." : tried.toString().trim());
    }

    private static void apply(Context context, Map<Counts.Kind, Integer> now,
                              java.util.Set<Counts.Kind> present, String cookies, String agent) {
        SharedPreferences store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
        boolean primed = store.getBoolean("primed", false);

        Map<Counts.Kind, Integer> before = new EnumMap<>(Counts.Kind.class);
        for (Counts.Kind kind : Counts.Kind.values()) {
            before.put(kind, store.getInt(kind.tab, 0));
        }

        // Two different absences. A tab that is on the page and carries no "N new"
        // has nothing unread: that is a real zero, and a notification for it should
        // go. A tab that is not on the page at all is unknown: keep what we had and
        // leave its notification alone, because we did not see it — and never infer
        // a zero from a missing element.
        Map<Counts.Kind, Integer> complete = new EnumMap<>(Counts.Kind.class);
        for (Counts.Kind kind : Counts.Kind.values()) {
            if (!present.contains(kind)) {
                complete.put(kind, before.containsKey(kind) ? before.get(kind) : 0);
            } else {
                complete.put(kind, now.containsKey(kind) ? now.get(kind) : 0);
            }
        }

        Map<Counts.Kind, Counts.Action> actions = Counts.decide(before, complete, primed);
        for (Map.Entry<Counts.Kind, Counts.Action> entry : actions.entrySet()) {
            Counts.Kind kind = entry.getKey();
            switch (entry.getValue()) {
                case NOTIFY:
                    if (!appVisible) raise(context, kind, complete.get(kind), cookies, agent);
                    break;
                case CLEAR:
                    Alerts.cancel(context, kind);
                    break;
                default:
                    break;
            }
        }

        SharedPreferences.Editor editor = store.edit();
        for (Counts.Kind kind : Counts.Kind.values()) {
            // Only a tab we saw may be written: an unseen tab must not have its
            // stored count replaced by a value we inferred.
            if (!present.contains(kind)) continue;
            Integer value = complete.get(kind);
            if (value != null) editor.putInt(kind.tab, value);
        }
        editor.putBoolean("primed", true);
        editor.apply();
        // Only a real check counts as "we know the state of the inbox"; the
        // diagnostics screen deliberately does not move this.
        new Prefs(context).setLastPoll(System.currentTimeMillis());
    }

    /**
     * The alert itself: a name and the words when the page will give them, a count
     * when it will not.
     *
     * <p>Two extra requests at most, and only when something actually arrived. A
     * message posts one notification per conversation, with a reply action; a
     * notification that mentions a call posts the call alert, which is the one alert
     * allowed to cover the locked screen. Everything else stays a count.
     */
    private static void raise(Context context, Counts.Kind kind, int count,
                              String cookies, String agent) {
        if (kind == Counts.Kind.MESSAGES) {
            try {
                java.util.List<Inbox.Thread> threads =
                        Inbox.threads(fetch(MESSAGES_PAGE, cookies, agent));
                if (!threads.isEmpty()) {
                    Alerts.postMessages(context, threads, count);
                    return;
                }
            } catch (IOException quiet) {
                // The count is still true; it is just not the name.
                Log.i(TAG, "the messages page did not load: " + quiet.getMessage());
            }
        } else if (kind == Counts.Kind.NOTIFICATIONS) {
            try {
                java.util.List<String> callers =
                        Inbox.callers(fetch(NOTIFICATIONS_PAGE, cookies, agent));
                if (!callers.isEmpty()) Alerts.postCall(context, callers.get(0));
            } catch (IOException quiet) {
                Log.i(TAG, "the notifications page did not load: " + quiet.getMessage());
            }
        }
        Alerts.post(context, kind, count);
    }

    /**
     * A GET with the login's cookies, following redirects only to Facebook's own
     * https pages.
     */
    private static String fetch(String start, String cookies, String agent) throws IOException {
        URL url = new URL(start);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("Cookie", cookies);
                connection.setRequestProperty("User-Agent", agent);
                // The "new" in the tab labels is English in every locale; ask for it.
                connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
                connection.setRequestProperty("Upgrade-Insecure-Requests", "1");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);

                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) {
                        throw new IOException("HTTP " + code + " with no Location header");
                    }
                    URL next = new URL(url, location);
                    if (!isFacebookHttps(next)) {
                        throw new IOException("a redirect off Facebook, to " + next.getHost());
                    }
                    url = next;
                    continue;
                }
                if (code != 200) {
                    // The number is the answer: 403 is a login or a block, 429 is a
                    // rate limit, 500 is Facebook. "0 bytes" said none of that.
                    throw new IOException("HTTP " + code + " from " + url.getHost());
                }

                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                    char[] buffer = new char[8192];
                    int read;
                    while ((read = reader.read(buffer)) > 0) {
                        body.append(buffer, 0, read);
                        // The tab bar is near the top; no need to pull a whole feed.
                        if (body.length() > 400_000) break;
                    }
                }
                return body.toString();
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("too many redirects");
    }

    static boolean isFacebookHttps(URL url) {
        if (!"https".equals(url.getProtocol())) return false;
        String host = url.getHost();
        return "facebook.com".equals(host) || host.endsWith(".facebook.com");
    }

    /**
     * The WebView's own user agent, remembered by the app when it creates one.
     *
     * <p>Deliberately not {@code WebSettings.getDefaultUserAgent} here: asking for
     * it initialises the WebView provider, and this code runs on a job thread.
     * Before the app has ever been opened there is no cached string — and no
     * login either, which the caller checks first.
     */
    private static String userAgent(Context context) {
        String cached = new Prefs(context).userAgent();
        if (cached == null || cached.isEmpty()) return FALLBACK_AGENT;
        // A desktop string cached by an older build gets m.facebook.com redirected
        // to www.facebook.com, where there is no tab bar to read.
        return Urls.looksDesktop(cached) ? Urls.MOBILE_FALLBACK : cached;
    }
}
