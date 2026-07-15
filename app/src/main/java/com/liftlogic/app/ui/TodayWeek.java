package com.liftlogic.app.ui;

import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PauseCalendar;
import com.liftlogic.app.core.engine.ProgressData;
import com.liftlogic.app.core.engine.Week;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.views.DayCellView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.LongConsumer;

/** The seven days of this week and how many of the planned workouts are done. A day opens its history. */
final class TodayWeek {
    private static final int DAYS = 7;

    private final BaseActivity activity;
    private final TextView summary;
    private final ViewGroup strip;

    TodayWeek(BaseActivity activity, TextView summary, ViewGroup strip, LongConsumer openDay) {
        this.activity = activity;
        this.summary = summary;
        this.strip = strip;
        for (int i = 0; i < DAYS; i++) {
            int place = i;
            DayCellView cell = new DayCellView(activity);
            cell.setOnClickListener(tapped -> openDay.accept(firstDay().plusDays(place).toEpochDay()));
            strip.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private static LocalDate firstDay() {
        return Week.start(LocalDate.now(), AppLanguage.firstDay());
    }

    void render() {
        List<Workout> workouts = AppData.get().getWorkouts();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now();
        LocalDate start = firstDay();
        int done = ProgressData.completed(workouts, start.toEpochDay(), today.toEpochDay(), zone).size();
        // Only a schedule makes a number of workouts to reach. Without one, and past it, the week just counts.
        List<Integer> days = AppData.get().getProfile().getTrainingDays();
        PauseCalendar pauses = PauseCalendar.of(AppData.get().getProfile().getPauses());
        long end = start.toEpochDay() + DAYS - 1;
        int paused = pauses.pausedDays(start.toEpochDay(), end);
        int planned = paused == 0 ? days.size() : pauses.expected(days, start.toEpochDay(), end);
        summary.setText(planned > 0 && done <= planned
                ? activity.getResources().getQuantityString(R.plurals.week_done_of, planned, done, planned)
                : done == 0 ? activity.getString(paused == DAYS ? R.string.pause_title : R.string.rd_week_none)
                : Formats.count(activity, R.plurals.workouts, done));

        for (int i = 0; i < DAYS; i++) {
            LocalDate date = start.plusDays(i);
            long day = date.toEpochDay();
            boolean completed = !ProgressData.completed(workouts, day, day, zone).isEmpty();
            boolean scheduled = !completed
                    && AppData.get().getProfile().getTrainingDays().contains(date.getDayOfWeek().getValue());
            boolean isToday = date.equals(today);
            DayCellView cell = (DayCellView) strip.getChildAt(i);
            cell.bind(Labels.shortest(activity, date.getDayOfWeek()), String.valueOf(date.getDayOfMonth()), isToday,
                    false, completed, scheduled, !completed && pauses.isPaused(day));
            cell.setContentDescription(MonthGrid.describe(activity, date, isToday, completed, scheduled));
        }
    }
}
