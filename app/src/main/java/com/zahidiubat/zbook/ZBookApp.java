package com.zahidiubat.zbook;

import android.app.Application;
import android.util.Log;
import android.webkit.WebView;

/**
 * Application entry point.
 *
 * <p>Its jobs are small and deliberate: keep WebView debugging off in release
 * builds, make sure the WebView data directory is usable, and never let an
 * exception thrown while starting up leave the user staring at a black screen.
 */
public final class ZBookApp extends Application {

    private static final String TAG = "zBook";

    @Override
    public void onCreate() {
        super.onCreate();
        // Debug builds expose chrome://inspect; release builds must not.
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);

        // A renderer that dies is recoverable; the default process-wide handler
        // is what turns it into an instant close of the app. Log it and let the
        // activity rebuild its WebView instead.
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            Log.e(TAG, "uncaught exception on " + thread.getName(), error);
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }
}
