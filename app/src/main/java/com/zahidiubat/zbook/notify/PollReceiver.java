package com.zahidiubat.zbook.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * The alarm's landing point.
 *
 * <p>Exists because a periodic job is a request the battery manager is free to
 * ignore, and on HyperOS it usually is. An alarm still wakes the app, and this does
 * the same work the job does: one HTTPS GET, the counters, one notification if a
 * count grew.
 *
 * <p>{@link #goAsync()} is used on purpose — a receiver's own thread is killed the
 * moment {@code onReceive} returns, and a network call takes longer than that.
 */
public final class PollReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                Poll.maybeTick(app);
            } finally {
                pending.finish();
            }
        }, "zbook-tick").start();
    }
}
