package com.zahidiubat.zbook.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.zahidiubat.zbook.data.Prefs;

/**
 * Puts the polling back after a reboot.
 *
 * <p>The job survives on its own ({@code setPersisted(true)}), the backup alarm does
 * not: it is stored in the alarm service, which starts empty. Without this, a phone
 * that was restarted stopped notifying until the app was opened — and "I restarted my
 * phone" is not a thing a person should have to connect to "my notifications stopped".
 */
public final class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && !"android.intent.action.QUICKBOOT_POWERON".equals(intent.getAction())
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            return;
        }
        Prefs prefs = new Prefs(context);
        Poll.schedule(context, prefs.get(Prefs.NOTIF_POLL, true));
    }
}
