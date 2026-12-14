package com.zahidiubat.zbook.web;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.ref.WeakReference;

/**
 * Whether a page is playing audio or video, and how to stop it.
 *
 * <p>Two features hang off this one boolean: pressing Home while something plays
 * enters picture-in-picture instead of pausing the page, and leaving the app
 * keeps the audio going only if the user asked for that. Both decisions have to
 * be made from the activity, at a moment when the page is already being
 * suspended — so the answer arrives through the bridge as it happens rather than
 * being asked for afterwards.
 *
 * <p>The WebView is held weakly: a global reference to a view is a leak, and the
 * activity destroys and rebuilds its WebView on every settings change.
 */
public final class Playback {

    private static final String TAG = "zBook/Playback";

    /** Notified on the main thread, once per change. */
    public interface Listener {
        void onPlaybackChanged(boolean playing);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile boolean playing;
    private static WeakReference<ZWebView> web = new WeakReference<>(null);
    private static volatile Listener listener;

    private Playback() {
    }

    public static void attach(ZWebView view) {
        web = new WeakReference<>(view);
    }

    /**
     * Forget the view and its state together.
     *
     * <p>Leaving {@code playing} true after a detach meant a rebuilt WebView could
     * inherit "still playing" from a page that no longer exists — and keep the
     * picture-in-picture and background-audio logic alive with it.
     */
    public static void detach() {
        web = new WeakReference<>(null);
        if (playing) {
            playing = false;
            final Listener current = listener;
            if (current != null) MAIN.post(() -> current.onPlaybackChanged(false));
        }
    }

    public static void setListener(Listener value) {
        listener = value;
    }

    public static boolean isPlaying() {
        return playing;
    }

    /**
     * Called from the injected script, on the JavaScript thread. The listener runs
     * on the main thread because everything it touches is UI.
     */
    public static void report(boolean nowPlaying) {
        if (playing == nowPlaying) return;
        playing = nowPlaying;
        Listener current = listener;
        if (current != null) {
            MAIN.post(() -> {
                Listener latest = listener;
                if (latest != null) latest.onPlaybackChanged(nowPlaying);
            });
        }
    }

    /** Pauses the page's media from a notification or a picture-in-picture action. */
    public static void pause() {
        final ZWebView view = web.get();
        if (view == null) return;
        MAIN.post(() -> {
            try {
                view.evaluateJavascript("window.__zbookMediaPause && window.__zbookMediaPause();",
                        null);
            } catch (RuntimeException error) {
                Log.w(TAG, "could not pause the page", error);
            }
        });
    }
}
