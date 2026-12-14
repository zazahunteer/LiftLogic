package com.liftlogic.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.provider.CalendarContract;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.TrainingCalendar;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/**
 * "Add to calendar": opens the calendar app with one repeating event on the training days. The user looks at it and
 * saves it there. LiftLogic asks for no calendar permission and can not see or change the calendar.
 */
final class CalendarEvent {

    private CalendarEvent() {
    }

    static void open(BaseActivity activity) {
        UserProfile profile = AppData.get().getProfile();
        List<Integer> days = profile.getTrainingDays();
        if (days == null || days.isEmpty()) {
            activity.showMessage(R.string.calendar_no_days);
            return;
        }
        Prefs prefs = new Prefs(activity);
        LocalDate today = LocalDate.now();
        LocalDate free = LocalDate.ofEpochDay(PlanPause.calendar().nextFree(today.toEpochDay()));
        LocalDateTime start = TrainingCalendar.firstStart(days,
                LocalTime.of(prefs.getReminderHour(), prefs.getReminderMinute()),
                free.equals(today) ? LocalDateTime.now() : free.atStartOfDay());
        Intent event = new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, millis(start))
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, millis(start.plusMinutes(profile.getSessionMinutes())))
                .putExtra(CalendarContract.Events.TITLE, activity.getString(R.string.calendar_title))
                .putExtra(CalendarContract.Events.RRULE, TrainingCalendar.weeklyRule(days));
        try {
            activity.startActivity(event);
        } catch (ActivityNotFoundException missing) {
            activity.showMessage(R.string.calendar_missing);
        }
    }

    private static long millis(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
