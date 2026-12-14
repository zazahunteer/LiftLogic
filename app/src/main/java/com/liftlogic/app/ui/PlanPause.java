package com.liftlogic.app.ui;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.core.util.Pair;
import androidx.fragment.app.Fragment;

import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.background.ReminderScheduler;
import com.liftlogic.app.core.engine.PauseCalendar;
import com.liftlogic.app.core.model.TrainingPause;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.List;

/**
 * A pause of the plan: its words, and the way to set and to end it. The user is never asked for the reason, so
 * no other screen has to be careful with it.
 */
final class PlanPause {
    private static final String TAG = "pause_dates";
    private static final String WEEKDAY = "EEEE";
    private static final String DAY = "d MMMM";
    private static final long DAY_MILLIS = 86_400_000L;
    private static final int WEEK = 7;
    /** Someone who fell ill may notice the plan only days later. */
    private static final int DAYS_BACK = 14;

    private PlanPause() {
    }

    static PauseCalendar calendar() {
        return PauseCalendar.of(AppData.get().getProfile().getPauses());
    }

    static boolean isPaused(LocalDate date) {
        return calendar().isPaused(date.toEpochDay());
    }

    /** The pause of today, else the next one, or null. */
    @Nullable
    private static TrainingPause current() {
        return calendar().nowOrNext(LocalDate.now().toEpochDay());
    }

    /** "Until Friday, 30 April", or the dates of a pause that has not started, or null. */
    @Nullable
    static String now(Context context) {
        TrainingPause pause = current();
        if (pause == null) {
            return null;
        }
        return pause.getFromEpochDay() > LocalDate.now().toEpochDay()
                ? ProgressText.range(pause.getFromEpochDay(), pause.getToEpochDay())
                : until(context, pause.getToEpochDay());
    }

    static String until(Context context, long day) {
        LocalDate date = LocalDate.ofEpochDay(day);
        return context.getString(R.string.pause_until, AppLanguage.date(WEEKDAY).format(date),
                AppLanguage.date(DAY).format(date));
    }

    /** When the next workout of the plan is: "Monday", and with the date when it is further than a week. */
    static String nextDay(UserProfile profile) {
        long today = LocalDate.now().toEpochDay();
        PauseCalendar pauses = calendar();
        long next = profile.getTrainingDays().isEmpty() ? pauses.nextFree(today)
                : pauses.nextTraining(profile.getTrainingDays(), pauses.isPaused(today) ? today : today + 1);
        LocalDate date = LocalDate.ofEpochDay(next);
        return next - today < WEEK && !pauses.isPaused(today)
                ? date.getDayOfWeek().getDisplayName(TextStyle.FULL, AppLanguage.locale())
                : AppLanguage.date(WEEKDAY + ", " + DAY).format(date);
    }

    /** Without a pause the dates are asked at once. */
    static void open(BaseActivity activity, Runnable changed) {
        TrainingPause pause = current();
        if (pause == null) {
            choose(activity, changed);
            return;
        }
        boolean later = pause.getFromEpochDay() > LocalDate.now().toEpochDay();
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.pause_title)
                .setMessage(ProgressText.range(pause.getFromEpochDay(), pause.getToEpochDay()))
                .setPositiveButton(later ? R.string.pause_remove : R.string.pause_end,
                        (dialog, which) -> end(activity, changed))
                .setNeutralButton(R.string.pause_add_days, (dialog, which) -> choose(activity, changed))
                .setNegativeButton(R.string.cancel, null).show();
    }

    private static void choose(BaseActivity activity, Runnable changed) {
        long today = LocalDate.now().toEpochDay();
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.pause_dates)
                .setSelection(new Pair<>(today * DAY_MILLIS, (today + WEEK - 1) * DAY_MILLIS))
                .setCalendarConstraints(new CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointForward.from((today - DAYS_BACK) * DAY_MILLIS)).build())
                .build();
        listen(activity, picker, changed);
        picker.show(activity.getSupportFragmentManager(), TAG);
    }

    /** After a rotation the dates are still open, but the new screen has to hear the answer. */
    static void listenAgain(BaseActivity activity, Runnable changed) {
        Fragment open = activity.getSupportFragmentManager().findFragmentByTag(TAG);
        if (open instanceof MaterialDatePicker) {
            @SuppressWarnings("unchecked")
            MaterialDatePicker<Pair<Long, Long>> picker = (MaterialDatePicker<Pair<Long, Long>>) open;
            listen(activity, picker, changed);
        }
    }

    private static void listen(BaseActivity activity, MaterialDatePicker<Pair<Long, Long>> picker, Runnable changed) {
        picker.clearOnPositiveButtonClickListeners();
        picker.addOnPositiveButtonClickListener(dates -> {
            long from = Math.floorDiv(dates.first, DAY_MILLIS);
            List<TrainingPause> before = AppData.get().getProfile().getPauses();
            List<TrainingPause> after = PauseCalendar.with(before, from, Math.floorDiv(dates.second, DAY_MILLIS));
            // The real end: a pause has a longest length, and one that touches another becomes one with it.
            long last = PauseCalendar.of(after).on(from).getToEpochDay();
            save(activity, after, changed);
            Feedback.undo(activity, activity.getString(R.string.pause_set, until(activity, last)),
                    () -> save(activity, before, changed));
        });
    }

    /** From today on training is expected again. The days before stay a pause, so they do not become missed ones. */
    static void end(BaseActivity activity, Runnable changed) {
        TrainingPause pause = current();
        if (pause == null) {
            return;
        }
        List<TrainingPause> before = AppData.get().getProfile().getPauses();
        long day = Math.max(LocalDate.now().toEpochDay(), pause.getFromEpochDay());
        save(activity, PauseCalendar.endedOn(before, day), changed);
        Feedback.undo(activity, activity.getString(R.string.pause_ended), () -> save(activity, before, changed));
    }

    private static void save(BaseActivity activity, List<TrainingPause> pauses, Runnable changed) {
        AppData data = AppData.get();
        data.plans().setPauses(pauses);
        ReminderScheduler.follow(activity, data.getProfile());
        changed.run();
    }
}
