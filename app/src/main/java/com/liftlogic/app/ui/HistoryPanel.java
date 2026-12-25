package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressData;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.health.OtherActivity;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.health.WatchReader;

import java.time.LocalDate;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Progress > History: a month and under it the workouts. The list starts at the shown month and goes
 * back in time; a chosen day leaves only its workouts, a chosen muscle only the workouts that train it.
 */
final class HistoryPanel {
    private static final int STEP = 20;
    private static final String MONTH = "LLLL yyyy";

    private final BaseActivity activity;
    private final LinearLayout parent;
    private YearMonth month = YearMonth.now();
    private Long day;
    private MuscleGroup muscle;
    private int shown = STEP;
    private YearMonth heading;
    private LinearLayout group;
    private MonthGrid grid;
    private LinearLayout list;
    /** What other apps stored in the shown time, and which time that was. */
    private List<OtherActivity> others = new ArrayList<>();
    private String othersOf;

    HistoryPanel(BaseActivity activity, LinearLayout parent) {
        this.activity = activity;
        this.parent = parent;
    }

    /** Opens at one day, for example from the week on Today. */
    void show(long epochDay) {
        day = epochDay;
        month = YearMonth.from(LocalDate.ofEpochDay(epochDay));
        parent.removeAllViews();
        grid = null;
    }

    void render() {
        if (grid == null) {
            parent.removeAllViews();
            LinearLayout card = PageUi.column(activity);
            card.setBackgroundResource(R.drawable.bg_group);
            int pad = activity.getResources().getDimensionPixelSize(R.dimen.space_m);
            card.setPadding(pad, pad / 2, pad, pad);
            grid = new MonthGrid(activity, month, day, (newMonth, newDay) -> {
                month = newMonth;
                day = newDay;
                shown = STEP;
                renderList();
            });
            card.addView(grid);
            parent.addView(card, new LinearLayout.LayoutParams(-1, -2));
            list = PageUi.column(activity);
            parent.addView(list, new LinearLayout.LayoutParams(-1, -2));
        } else {
            grid.draw();
        }
        renderList();
    }

    private void renderList() {
        list.removeAllViews();
        loadOthers();
        if (day == null) {
            LinearLayout filter = Rows.group(list);
            ((LinearLayout.LayoutParams) filter.getLayoutParams()).topMargin = PageUi.dp(activity, 12);
            Rows.add(filter, R.drawable.ic_filter, activity.getString(R.string.history_muscle_label), null,
                    muscle == null ? activity.getString(R.string.all_muscles) : Labels.of(activity, muscle),
                    this::chooseMuscle);
        }
        List<Workout> found = matches();
        List<OtherActivity> activities = muscle == null || day != null ? others : Collections.emptyList();
        if (found.isEmpty() && activities.isEmpty()) {
            list.addView(PageUi.text(activity, emptyWords(), R.style.Text_Secondary));
        }
        addRows(found.subList(0, Math.min(shown, found.size())), activities, found.size() <= shown);
        if (found.size() > shown) {
            list.addView(PageUi.action(activity, activity.getString(R.string.history_older), false, () -> {
                shown += STEP;
                renderList();
            }));
        }
        if (AppData.get().historyMayBeIncomplete()) {
            list.addView(PageUi.text(activity, activity.getString(R.string.history_limited), R.style.Text_Caption));
        }
    }

    /**
     * One list by time, with a title for every month.
     *
     * @param toTheEnd true when no older workout waits behind "Show older": then older activities are listed too
     */
    private void addRows(List<Workout> workouts, List<OtherActivity> activities, boolean toTheEnd) {
        heading = null;
        group = null;
        int next = 0;
        for (Workout workout : workouts) {
            while (next < activities.size() && activities.get(next).startMillis > workout.getDateMillis()) {
                addActivity(activities.get(next++));
            }
            startMonth(LocalDate.ofEpochDay(ProgressData.day(workout, ZoneId.systemDefault())));
            WorkoutRows.add(activity, group, workout, this::render);
        }
        while (toTheEnd && next < activities.size()) {
            addActivity(activities.get(next++));
        }
    }

    private void addActivity(OtherActivity other) {
        startMonth(date(other.startMillis));
        ActivityRows.add(activity, group, other);
    }

    private void startMonth(LocalDate date) {
        if (group == null || day == null && !YearMonth.from(date).equals(heading)) {
            heading = YearMonth.from(date);
            Rows.section(list, day != null ? MonthGrid.name(date)
                    : Formats.heading(AppLanguage.date(MONTH).format(heading)));
            group = Rows.group(list);
        }
    }

    private static LocalDate date(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** Asks Health Connect once for the shown time, when the user allowed it. The list never waits for the answer. */
    private void loadOthers() {
        String wanted = month + "|" + day;
        if (wanted.equals(othersOf)) {
            return;
        }
        othersOf = wanted;
        others = new ArrayList<>();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate first = day == null ? month.atDay(1) : LocalDate.ofEpochDay(day);
        LocalDate last = day == null ? month.atEndOfMonth() : first;
        long from = first.atStartOfDay(zone).toInstant().toEpochMilli();
        long to = Math.min(System.currentTimeMillis(), last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1);
        WatchReader.activities(activity, from, to, found -> {
            List<OtherActivity> toShow = OtherActivity.toShow(found, AppData.get().getWorkouts(),
                    activity.getPackageName());
            if (wanted.equals(othersOf) && !toShow.isEmpty()) {
                others = toShow;
                renderList();
            }
        });
    }

    private List<Workout> matches() {
        long from = day == null ? Long.MIN_VALUE : day;
        long to = day == null ? month.atEndOfMonth().toEpochDay() : day;
        List<Workout> found = new ArrayList<>();
        for (Workout workout : ProgressData.completed(AppData.get().getWorkouts(), from, to, ZoneId.systemDefault())) {
            if (!workout.getSets().isEmpty() && (day != null || trains(workout))) {
                found.add(workout);
            }
        }
        return found;
    }

    /** True when the main muscle of one of its exercises is the chosen one. */
    private boolean trains(Workout workout) {
        if (muscle == null) {
            return true;
        }
        for (String id : workout.exerciseIds()) {
            Exercise exercise = ExerciseCatalog.byId(id);
            if (exercise != null && exercise.getPrimary() == muscle) {
                return true;
            }
        }
        return false;
    }

    /** An empty history, an empty day and a filter without a match are different situations. */
    private String emptyWords() {
        if (day != null) {
            LocalDate date = LocalDate.ofEpochDay(day);
            if (PlanPause.isPaused(date)) {
                return activity.getString(R.string.pause_day);
            }
            return activity.getString(MonthGrid.isPlanned(date) ? R.string.rd_day_scheduled
                    : date.isAfter(LocalDate.now()) ? R.string.rd_day_future : R.string.rd_day_empty);
        }
        boolean nothingYet = AppData.get().finishedWorkouts().isEmpty();
        return activity.getString(nothingYet ? R.string.history_empty : R.string.history_empty_filtered);
    }

    private void chooseMuscle() {
        MuscleGroup[] muscles = MuscleGroup.values();
        String[] names = new String[muscles.length + 1];
        names[0] = activity.getString(R.string.all_muscles);
        for (int i = 0; i < muscles.length; i++) {
            names[i + 1] = Labels.of(activity, muscles[i]);
        }
        ChoiceSheet.show(activity, activity.getString(R.string.history_muscle_label), null, names, null,
                muscle == null ? 0 : muscle.ordinal() + 1, 0, choice -> {
                    muscle = choice == 0 ? null : muscles[choice - 1];
                    shown = STEP;
                    renderList();
                });
    }
}
