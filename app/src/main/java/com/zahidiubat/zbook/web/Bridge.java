package com.zahidiubat.zbook.web;

import android.webkit.JavascriptInterface;

import com.zahidiubat.zbook.data.Prefs;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The only thing Facebook's pages can call back into the app.
 *
 * <p>It is deliberately one-way and tiny: the script reports how many posts it
 * hid, so the count in Settings is real rather than decorative. Nothing here
 * accepts a URL or an action from the page.
 */
public final class Bridge {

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

    public Bridge(Prefs prefs) {
        this.prefs = prefs;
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
