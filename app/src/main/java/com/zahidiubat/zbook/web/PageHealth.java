package com.zahidiubat.zbook.web;

/**
 * The last things that went wrong with the page, kept for Diagnostics.
 *
 * <p>Static, and holding no {@code WebView} on purpose: the moment this matters
 * most is the moment a renderer has just been killed, and a static reference to a
 * dead WebView is a leak with a black screen attached.
 *
 * <p>Three numbers and one string are enough to tell the two failure shapes
 * apart, which is otherwise impossible from a photograph of a dark screen: the
 * page never arrived ({@link #lastError()}), or it arrived and the process behind
 * it was reaped ({@link #crashes()}).
 */
public final class PageHealth {

    private static volatile int crashes;
    private static volatile long lastCrashAt;
    private static volatile String lastError = "";
    private static volatile long lastLoadMs;

    private PageHealth() {
    }

    public static void noteCrash() {
        crashes++;
        lastCrashAt = System.currentTimeMillis();
    }

    public static void noteError(String message) {
        lastError = message == null ? "" : message;
    }

    public static void noteLoad(long elapsedMs) {
        lastLoadMs = elapsedMs;
    }

    public static int crashes() {
        return crashes;
    }

    public static long lastCrashAt() {
        return lastCrashAt;
    }

    public static String lastError() {
        return lastError;
    }

    public static long lastLoadMs() {
        return lastLoadMs;
    }

    /** Crashes in the last minute: two means rebuilding again would loop. */
    public static int crashesRecently() {
        long now = System.currentTimeMillis();
        if (lastCrashAt == 0 || now - lastCrashAt > 60_000L) return 0;
        return crashes;
    }
}
