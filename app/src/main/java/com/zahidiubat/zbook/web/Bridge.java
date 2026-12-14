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
 * <p>{@link #mediaContext} is the one exception: it carries the address of the
 * picture or video a finger rested on. It cannot make the app fetch anything on
 * its own — the activity re-validates both URLs, and what the page gets is a
 * menu to choose from, not a download.
 */
public final class Bridge {

    /** The activity's handler for a long press on a picture or video. */
    public interface MediaListener {
        /**
         * @param mediaUrl a fetchable http(s) file, or "" when there is none
         * @param linkUrl  the link under the finger, or ""
         * @param video    the media is a video
         * @param profile  the post author's path ("/liberate.labs"), or ""
         * @param name     the post author's name as rendered, or ""
         * @param bestUrl  the same file asked for at full size, or "" for none
         */
        void onMedia(android.webkit.WebView source, String mediaUrl, String linkUrl, boolean video,
                     String profile, String name, String bestUrl, String streamUrl);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile MediaListener mediaListener;

    public static void setMediaListener(MediaListener listener) {
        mediaListener = listener;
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
     * <p>The gesture is detected in the page because the WebView's own long-press
     * is claimed by text selection on most versions — which is why the menu felt
     * broken on a phone. Both URLs are plain strings; the app re-validates them
     * before fetching anything.
     */
    @JavascriptInterface
    /**
     * @param streamUrl the page's own media address when it cannot be saved as one
     *                  file (an HLS/DASH manifest or a blob), for "copy address"
     */
    public void mediaContext(String mediaUrl, String linkUrl, boolean video,
                             String profile, String name, String bestUrl, String streamUrl) {
        final MediaListener listener = mediaListener;
        if (listener == null) return;
        // The view that asked is part of the message: the app has a feed, a Messages
        // layer and a call window, and acting on the wrong one is how a long-press in
        // the layer hid a post in the feed.
        final android.webkit.WebView source = owner == null ? null : owner.get();
        MAIN.post(() -> listener.onMedia(source, mediaUrl, linkUrl, video, profile, name,
                bestUrl, streamUrl));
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
