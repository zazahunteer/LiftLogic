package com.liftlogic.app.background;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import com.liftlogic.app.core.engine.PauseCalendar;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.Prefs;

import java.time.ZonedDateTime;
import java.util.List;

/**
 * Sets an alarm for the next training day with AlarmManager.
 * Each alarm is for one moment only. When it fires, {@link ReminderReceiver}
 * shows the notification and asks for the next alarm.
 */
public final class ReminderScheduler {

    private static final int REQUEST_CODE = 100;

    private ReminderScheduler() {
    }

    /** The alarm works without the profile, so it has its own copy of the days and the pauses. */
    public static void follow(Context context, UserProfile profile) {
        if (new Prefs(context).setSchedule(profile)) {
            scheduleNext(context);
        }
    }

    /** Sets the next alarm, or removes it when reminders are off. */
    public static void scheduleNext(Context context) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        PendingIntent intent = PendingIntent.getBroadcast(context, REQUEST_CODE,
                new Intent(context, ReminderReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Prefs prefs = new Prefs(context);
        long time = nextReminderTime(ZonedDateTime.now(), prefs.getTrainingDays(), prefs.getPauses(),
                prefs.getReminderHour(), prefs.getReminderMinute());
        if (!prefs.isRemindersEnabled() || time < 0) {
            alarms.cancel(intent);
            return;
        }
        // Not an exact alarm: a reminder may be a few minutes late, and this
        // way the app needs no special permission.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent);
    }

    /**
     * Finds the next moment that is on a training day at the reminder time.
     *
     * @param trainingDays days of the week, 1 is Monday
     * @return the moment in milliseconds, or -1 when there are no training days
     */
    static long nextReminderTime(ZonedDateTime now, List<Integer> trainingDays, PauseCalendar pauses, int hour,
            int minute) {
        long today = now.toLocalDate().toEpochDay();
        long day = pauses.nextTraining(trainingDays, today);
        if (day == today && at(now, 0, hour, minute).isBefore(now)) {
            day = pauses.nextTraining(trainingDays, today + 1);
        }
        return day < 0 ? -1 : at(now, day - today, hour, minute).toInstant().toEpochMilli();
    }

    private static ZonedDateTime at(ZonedDateTime now, long daysAhead, int hour, int minute) {
        return now.plusDays(daysAhead).withHour(hour).withMinute(minute).withSecond(0).withNano(0);
    }
}
