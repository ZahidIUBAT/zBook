package com.zahidiubat.zbook.web;

import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;

import com.zahidiubat.zbook.data.Prefs;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The only thing Facebook's pages can call back into the app.
 *
 * <p>Deliberately tiny. Three of the calls are one-way reports — how many posts
 * were hidden, whether a video is playing — so the count in Settings is real
 * rather than decorative and picture-in-picture knows when to offer itself.
 *
 * <p>{@link #mediaCandidates} is the one exception: it carries what a finger
 * rested on — the files the page can see, with the sizes it reported. It cannot
 * make the app fetch anything on its own: the activity re-validates every address
 * against the media allow-list, and what the page gets is a menu to choose from,
 * not a download.
 */
public final class Bridge {

    /** The activity's handler for a long press on a picture or video. */
    public interface MediaListener {
        /**
         * @param json everything the page found, as one JSON object: the files it
         *             can see with their reported sizes, the stream addresses that
         *             are not files, the post's link, and the author. The activity
         *             is the only thing that decides what to offer and what to
         *             fetch.
         */
        void onMedia(android.webkit.WebView source, String json);
    }

    /** The activity's handler for the HTML of a page the app asked the page for. */
    public interface PageListener {
        /**
         * @param json {@code {token, url, html}} or {@code {token, url, error}} — the
         *             page fetched itself, with its own cookies and its own headers.
         */
        void onPage(String json);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile MediaListener mediaListener;
    private static volatile PageListener pageListener;
    private static volatile String lastPress = "";

    public static void setMediaListener(MediaListener listener) {
        mediaListener = listener;
    }

    public static void setPageListener(PageListener listener) {
        pageListener = listener;
    }

    /**
     * A page the app asked for, fetched by the page itself.
     *
     * <p>The reason this exists: {@code HttpURLConnection} asking m.facebook.com for a
     * post got {@code HTTP 400} — Facebook refuses a request that does not come from
     * its own page, and the video's files are only named inside that post. The page can
     * fetch itself: same origin, same cookies, same headers, no fence to cross. The HTML
     * is handed back as text and read by the same tested parser.
     */
    @JavascriptInterface
    public void pageHtml(String json) {
        final PageListener listener = pageListener;
        if (json == null || json.isEmpty() || listener == null) return;
        MAIN.post(() -> listener.onPage(json));
    }

    /**
     * Hidden posts that have not reached disk yet.
     *
     * <p>One {@code SharedPreferences} write per hidden post is a write every
     * second or two on a busy feed — a page that hides twenty ads would trigger
     * twenty disk commits per sweep. Counting in memory and flushing is the
     * difference between constant background I/O and none.
     */
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static final int FLUSH_AT = 40;

    private final Prefs prefs;
    /** The view this bridge belongs to; every callback carries it back. */
    private final java.lang.ref.WeakReference<android.webkit.WebView> owner;

    public Bridge(Prefs prefs, android.webkit.WebView view) {
        this.prefs = prefs;
        this.owner = new java.lang.ref.WeakReference<>(view);
    }

    @JavascriptInterface
    public void hidden() {
        if (PENDING.incrementAndGet() >= FLUSH_AT) flush(prefs);
    }

    /**
     * The page started or stopped playing. Drives picture-in-picture and the
     * background-audio service; the argument is a plain boolean, so a page cannot
     * make the app do anything except know it is playing.
     */
    @JavascriptInterface
    public void media(boolean playing) {
        Playback.report(playing);
    }

    /**
     * A long press landed on a picture or a video.
     *
     * <p>The gesture is detected in the page because the WebView's own long-press is
     * claimed by text selection on most versions — which is why the menu felt broken
     * on a phone. The argument is one JSON string of URLs and sizes: nothing in it
     * can make the app fetch anything, and every address in it is re-validated
     * against the media allow-list before it is used.
     */
    @JavascriptInterface
    public void mediaCandidates(String json) {
        final MediaListener listener = mediaListener;
        if (json == null || json.isEmpty()) return;
        // Kept for Diagnostics: the only way a phone that offers nothing to save can
        // say what it actually saw under the finger.
        lastPress = json.length() > 4000 ? json.substring(0, 4000) : json;
        if (listener == null) return;
        // The view that asked is part of the message: the app has a feed, a Messages
        // layer and a call window, and acting on the wrong one is how a long-press in
        // the layer hid a post in the feed.
        final android.webkit.WebView source = owner == null ? null : owner.get();
        final String payload = lastPress;
        MAIN.post(() -> listener.onMedia(source, payload));
    }

    /** The most recent long press, verbatim, for the Diagnostics screen. */
    public static String lastPress() {
        return lastPress;
    }

    @JavascriptInterface
    public int hiddenTotal() {
        return prefs.hiddenTotal() + PENDING.get();
    }

    /** Called when the app goes to the background, and when the batch grows. */
    public static void flush(Prefs prefs) {
        int count = PENDING.getAndSet(0);
        if (count > 0) prefs.bumpHidden(count);
    }
}
