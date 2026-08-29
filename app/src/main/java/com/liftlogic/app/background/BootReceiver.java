package com.liftlogic.app.background;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Listens to the system event "the phone finished starting".
 * A restart deletes all alarms, so the reminder alarm is set again here.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            ReminderScheduler.scheduleNext(context);
        }
    }
}
