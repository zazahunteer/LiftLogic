package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import com.liftlogic.app.R;
import com.liftlogic.app.background.DailyCheckWorker;
import com.liftlogic.app.background.NextWorkoutWidget;
import com.liftlogic.app.background.ReminderScheduler;
import com.liftlogic.app.data.Prefs;

/** What may ring, speak or appear outside the app: reminders, the weekly report, the voice and the widget. */
public class RemindersActivity extends PageActivity {

    @Override
    int title() {
        return R.string.reminders_title;
    }

    @Override
    void draw(LinearLayout content) {
        Prefs prefs = new Prefs(this);
        LinearLayout reminders = Rows.group(content);
        SwitchRow.add(reminders, getString(R.string.ux_workout_reminders), null, prefs.isRemindersEnabled(), on -> {
            prefs.setRemindersEnabled(on);
            ReminderScheduler.scheduleNext(this);
            if (on) {
                notifications.askForReminders(this::redraw);
            } else {
                redraw();
            }
        });
        Rows.add(reminders, 0, getString(R.string.ux_reminder_time), null,
                String.format(AppLanguage.locale(), "%02d:%02d", prefs.getReminderHour(), prefs.getReminderMinute()),
                () -> askTime(prefs));
        SwitchRow.add(reminders, getString(R.string.weekly_report), getString(R.string.weekly_report_note),
                prefs.isWeeklyReportEnabled(), on -> {
                    prefs.setWeeklyReportEnabled(on);
                    DailyCheckWorker.schedule(this);
                    if (on) {
                        notifications.askForReminders(this::redraw);
                    }
                });
        Rows.add(reminders, 0, getString(R.string.notify_row), NotificationAccess.state(this), null,
                () -> NotificationAccess.openSettings(this));

        Rows.section(content, getString(R.string.reminders_rest));
        SwitchRow.add(Rows.group(content), getString(R.string.ux_rest_voice_announcements), null,
                prefs.isVoiceEnabled(), prefs::setVoiceEnabled);

        if (NextWorkoutWidget.canAdd(this)) {
            Rows.section(content, getString(R.string.reminders_home_screen));
            Rows.add(Rows.group(content), 0, getString(R.string.widget_name), getString(R.string.widget_add), null,
                    () -> NextWorkoutWidget.add(this));
        }
    }

    private void askTime(Prefs prefs) {
        MaterialTimePicker picker = new MaterialTimePicker.Builder().setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(prefs.getReminderHour()).setMinute(prefs.getReminderMinute()).build();
        picker.addOnPositiveButtonClickListener(view -> {
            prefs.setReminderTime(picker.getHour(), picker.getMinute());
            ReminderScheduler.scheduleNext(this);
            redraw();
        });
        picker.show(getSupportFragmentManager(), "reminder");
    }
}
