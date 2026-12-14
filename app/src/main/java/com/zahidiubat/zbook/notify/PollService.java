package com.zahidiubat.zbook.notify;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.util.Log;

/**
 * The background half of notification polling.
 *
 * <p>A {@link JobService} rather than a foreground service on purpose: this work
 * is a single request every fifteen minutes, the system should decide when to
 * run it (batching it with everything else waking up), and nothing here needs to
 * pretend to be user-visible.
 */
public final class PollService extends JobService {

    private static final String TAG = "zBook/PollJob";

    @Override
    public boolean onStartJob(JobParameters params) {
        // Network work on a thread we own; returning true means "still working".
        new Thread(() -> {
            try {
                Poll.Report report = Poll.check(getApplicationContext(), true);
                Log.i(TAG, "poll: " + report.summary());
            } catch (RuntimeException error) {
                Log.w(TAG, "poll failed", error);
            } finally {
                jobFinished(params, false);
            }
        }, "zbook-poll").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // The system interrupted the run (no network, doze). Ask for another go.
        return true;
    }
}
