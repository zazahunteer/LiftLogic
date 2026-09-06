package com.liftlogic.app.background;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.liftlogic.app.R;
import com.liftlogic.app.data.Prefs;
import com.liftlogic.app.ui.AppLanguage;
import java.time.LocalDate;

/**
 * Receives the alarm of {@link ReminderScheduler}: shows the workout
 * reminder and sets the alarm for the next training day.
 */
public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context receiver, Intent intent) {
        Context context = AppLanguage.use(receiver);
        // The alarm may be older than the pause, for example when it was set on another phone.
        if (!new Prefs(context).getPauses().isPaused(LocalDate.now().toEpochDay())) {
            NotificationHelper.show(context, NotificationHelper.ID_REMINDER,
                    NotificationHelper.CHANNEL_REMINDERS,
                    context.getString(R.string.reminder_title),
                    context.getString(R.string.reminder_text), NotificationHelper.OPEN_TODAY);
        }
        ReminderScheduler.scheduleNext(context);
    }
}
