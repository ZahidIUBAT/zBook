package com.zahidiubat.zbook;

/**
 * One-shot requests from Settings back to the shell.
 *
 * <p>The feed lives in {@code MainActivity}; Settings is its own screen, and by
 * the time a button there is pressed the activity is stopped. A single pending
 * action, consumed on resume, is the smallest thing that says "reload the page"
 * across that gap without a service or a broadcast — and it cannot leak, because
 * taking it clears it.
 */
public final class Shell {

    public static final int NONE = 0;
    public static final int RELOAD = 1;
    public static final int COPY_LINK = 2;

    private static volatile int pending = NONE;

    private Shell() {
    }

    public static void request(int action) {
        pending = action;
    }

    public static int take() {
        int action = pending;
        pending = NONE;
        return action;
    }
}
