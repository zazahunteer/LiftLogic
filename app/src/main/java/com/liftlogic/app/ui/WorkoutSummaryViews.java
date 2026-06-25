package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.WorkoutSummary;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;

import java.util.Collections;

/** The part of the workout sheet that answers "how did it go": records, the last same workout and next time. */
final class WorkoutSummaryViews {
    private WorkoutSummaryViews() {
    }

    /** Adds nothing for a workout that is still going on. */
    static void add(BaseActivity activity, LinearLayout content, Workout workout) {
        WorkoutSummary summary = summaryOf(workout);
        if (summary != null) {
            addRecords(activity, content, summary);
            addComparison(activity, content, summary);
            addNext(activity, content, summary);
        }
    }

    /** The result screen: first the records and what changes next time. The comparison is the detail under them. */
    static void addNews(BaseActivity activity, LinearLayout content, Workout workout) {
        WorkoutSummary summary = summaryOf(workout);
        if (summary != null) {
            addRecords(activity, content, summary);
            addNext(activity, content, summary);
            addComparison(activity, content, summary);
        }
    }

    private static WorkoutSummary summaryOf(Workout workout) {
        AppData data = AppData.get();
        if (!workout.isFinished() || workout.workSets().isEmpty() || data.getProfile() == null) {
            return null;
        }
        return WorkoutSummary.of(workout, data.finishedWorkouts(), data.getProfile(), data.gyms().forTraining());
    }

    private static void addRecords(BaseActivity activity, LinearLayout content, WorkoutSummary summary) {
        // Without the older workouts a usual result could be called a record.
        if (summary.records.isEmpty() || AppData.get().historyMayBeIncomplete()) {
            return;
        }
        Rows.section(content, activity.getString(R.string.sum_records));
        LinearLayout group = Rows.group(content);
        for (SetEntry set : summary.records) {
            Exercise exercise = ExerciseCatalog.byId(set.getExerciseId());
            Rows.add(group, 0, exercise == null ? set.getExerciseId() : ExerciseWords.name(activity, exercise), null,
                    ProgressText.setValue(activity, set), null);
        }
    }

    private static void addNext(BaseActivity activity, LinearLayout content, WorkoutSummary summary) {
        if (summary.next.isEmpty()) {
            return;
        }
        Rows.section(content, activity.getString(R.string.sum_next));
        LinearLayout group = Rows.group(content);
        for (WorkoutSummary.Next next : summary.next) {
            Rows.add(group, 0, ExerciseWords.name(activity, next.exercise),
                    TargetText.why(activity, next.exercise, next.target, next.basis),
                    TargetText.target(activity, next.exercise, next.target), null);
        }
    }

    private static void addComparison(BaseActivity activity, LinearLayout content, WorkoutSummary summary) {
        if (summary.changes.isEmpty()) {
            return;
        }
        Workout previous = summary.previous;
        Rows.section(content, activity.getString(R.string.sum_compared, ProgressText.day(previous.getEpochDay())));
        LinearLayout group = Rows.group(content);
        for (WorkoutSummary.Change change : summary.changes) {
            Rows.add(group, 0, ExerciseWords.name(activity, change.exercise), null, text(activity, change), null);
        }
        ProgressAnalytics.Tonnage before = ProgressAnalytics.tonnage(Collections.singletonList(previous));
        content.addView(PageUi.text(activity, activity.getString(R.string.sum_last_time,
                Formats.count(activity, R.plurals.planned_sets, before.sets), ProgressText.tonnage(activity, before)),
                R.style.Text_Caption));
    }

    private static String text(BaseActivity activity, WorkoutSummary.Change change) {
        if (change.weight != 0) {
            return ProgressText.metricChange(activity, ProgressAnalytics.Metric.TOP_WEIGHT, change.weight);
        }
        return change.reps == 0 ? activity.getString(R.string.sum_same)
                : Formats.count(activity, change.reps > 0 ? R.plurals.sum_reps_more : R.plurals.sum_reps_fewer,
                        Math.abs(change.reps));
    }
}
