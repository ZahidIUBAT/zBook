package com.zahidiubat.zbook.update;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.util.Log;
import android.widget.Toast;

/**
 * Where Android reports back on an install.
 *
 * <p>A package session is asynchronous: {@code commit()} returns before the user has
 * seen the confirmation, and the answer arrives here. Two of the four answers matter.
 * {@code STATUS_PENDING_USER_ACTION} carries an Intent that shows the system's own
 * "install this update?" screen — without starting it the update waits forever behind
 * a dialog nobody was shown, which is the classic way a hand-rolled updater dies.
 */
public final class UpdateInstallReceiver extends BroadcastReceiver {

    public static final String ACTION_RESULT = "com.zahidiubat.zbook.update.RESULT";

    private static final String TAG = "zBook/Updater";

    // The Intent to launch is the system installer's own confirmation screen, handed
    // to us in the pending-intent result. Lint cannot see that and calls any launch of
    // a received Intent unsafe; there is no other way to show the screen Android owns.
    @SuppressLint("UnsafeIntentLaunch")
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_RESULT.equals(intent.getAction())) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirmation != null) {
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(confirmation);
                } catch (RuntimeException missing) {
                    Log.w(TAG, "no installer screen to show", missing);
                }
            }
            return;
        }

        String detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Toast.makeText(context, "zBook updated. Open it from the app drawer.",
                    Toast.LENGTH_LONG).show();
        } else if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            String message = detail == null || detail.isEmpty()
                    ? "Android did not finish the install." : detail;
            Log.w(TAG, "install ended with " + status + ": " + message);
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        }
    }
}
