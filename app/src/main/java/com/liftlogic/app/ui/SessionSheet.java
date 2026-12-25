package com.liftlogic.app.ui;

import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.WorkoutCompletion;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.SetRevision;
import com.liftlogic.app.core.health.SharedWorkout;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The record of one finished workout: every logged set, grouped by exercise.
 * Every chart and list that leads to a workout opens this same sheet, and its
 * totals come from the same calculation as the charts.
 */
public final class SessionSheet {

    private SessionSheet() {
    }

    /** @param onChanged runs after the workout was deleted or a conflict was resolved */
    public static void show(BaseActivity activity, Workout workout, @Nullable Runnable onChanged,
            @Nullable View opener) {
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);

        TextView title = new TextView(activity);
        title.setTextAppearance(R.style.Text_CardTitle);
        PageUi.fitLineHeight(title);
        title.setText(Formats.sessionName(activity, workout));
        ViewCompat.setAccessibilityHeading(title, true);
        content.addView(title);

        TextView when = new TextView(activity);
        when.setTextAppearance(R.style.Text_Secondary);
        when.setText(context(activity, workout));
        content.addView(when);

        LinearLayout summary = addTotals(activity, content, workout);

        final BottomSheetDialog[] holder = new BottomSheetDialog[1];
        Rows.add(summary, 0, activity.getString(R.string.effort_question), null, EffortScale.label(activity, workout),
                () -> EffortScale.edit(activity, workout, () -> {
                    holder[0].dismiss();
                    if (onChanged != null) {
                        onChanged.run();
                    }
                    show(activity, workout, onChanged, opener);
                }));

        WorkoutSummaryViews.add(activity, content, workout);
        addExercises(activity, content, workout);

        addConflict(activity, content, workout, holder, onChanged, opener);
        Button delete = PageUi.action(activity, activity.getString(R.string.rd_delete_workout), false,
                () -> delete(activity, workout, holder, onChanged));
        delete.setTextColor(activity.getColor(R.color.danger));
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(-1, -2);
        deleteParams.topMargin = activity.getResources().getDimensionPixelSize(R.dimen.space_xl);
        content.addView(delete, deleteParams);

        holder[0] = Sheets.show(activity, content, opener);
    }

    /** Two phones changed the same set: the user chooses which numbers stay. */
    private static void addConflict(BaseActivity activity, LinearLayout content, Workout workout,
            BottomSheetDialog[] holder, @Nullable Runnable onChanged, @Nullable View opener) {
        SetEntry conflict = workout.getSets().stream().filter(SetEntry::isSyncConflict).findFirst().orElse(null);
        if (conflict == null) {
            return;
        }
        content.addView(PageUi.action(activity, activity.getString(R.string.ux_review_edits), false, () -> {
            holder[0].dismiss();
            SetConflictDialog.show(activity, workout, conflict, () -> {
                changed(onChanged);
                show(activity, workout, onChanged, opener);
            });
        }));
    }

    /** The sets, the total weight and the pulse, when a watch measured it. */
    private static LinearLayout addTotals(BaseActivity activity, LinearLayout content, Workout workout) {
        ProgressAnalytics.Tonnage totals = ProgressAnalytics.tonnage(Collections.singletonList(workout));
        LinearLayout summary = Rows.newGroup(activity);
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-1, -2);
        summaryParams.topMargin = PageUi.dp(activity, 12);
        content.addView(summary, summaryParams);
        Rows.add(summary, 0, activity.getString(R.string.rd_working_sets), null,
                String.valueOf(totals.sets), null);
        Rows.add(summary, 0, activity.getString(R.string.rd_tonnage),
                totals.isPartial() ? activity.getResources().getQuantityString(R.plurals.rd_sets_without_load,
                        totals.uncountedSets(), totals.uncountedSets()) : null,
                ProgressText.tonnage(activity, totals), null);
        ActivityRows.addPulse(activity, summary, workout.getDateMillis(), SharedWorkout.end(workout));
        return summary;
    }

    /** Every exercise with its sets as they were logged. */
    private static void addExercises(BaseActivity activity, LinearLayout content, Workout workout) {
        for (String id : exerciseOrder(workout)) {
            Exercise exercise = ExerciseCatalog.byId(id);
            Rows.section(content, exercise == null ? id : ExerciseWords.name(activity, exercise));
            LinearLayout group = Rows.group(content);
            int number = 0;
            for (SetEntry set : workout.allSetsOf(id)) {
                boolean warmUp = !set.countsAsWork();
                if (!warmUp) {
                    number++;
                }
                String label = warmUp ? activity.getString(R.string.rd_warm_up)
                        : activity.getString(R.string.rd_set_number, number);
                Rows.add(group, 0, ProgressText.setValue(activity, set), details(activity, set), label, null);
            }
            if (exercise != null) {
                Rows.add(group, R.drawable.ic_progress, activity.getString(R.string.gx_view_statistics),
                        ExerciseWords.name(activity, exercise), null, () -> activity.startActivity(
                                ExerciseDetailActivity.intent(activity, id, ExerciseDetailActivity.ENTRY_PROGRESS)));
            }
        }
    }

    private static String context(BaseActivity activity, Workout workout) {
        String text = Formats.date(workout.getDateMillis());
        if (workout.getGymName() != null && !workout.getGymName().isEmpty()) {
            text += " · " + workout.getGymName();
        }
        int seconds = WorkoutCompletion.shownSeconds(workout);
        if (seconds >= 60) {
            text += " · " + activity.getString(WorkoutCompletion.durationCorrected(workout)
                    ? R.string.minutes_corrected : R.string.rd_minutes, seconds / 60);
        }
        return text + ShortSheet.mark(activity, workout);
    }

    /** The exercises in screen order, then any exercise that has sets but is not in that order. */
    private static List<String> exerciseOrder(Workout workout) {
        List<String> ids = new ArrayList<>();
        for (String id : workout.getExerciseOrder()) {
            if (!workout.allSetsOf(id).isEmpty()) {
                ids.add(id);
            }
        }
        for (SetEntry set : workout.getSets()) {
            if (!ids.contains(set.getExerciseId())) {
                ids.add(set.getExerciseId());
            }
        }
        return ids;
    }

    private static String details(BaseActivity activity, SetEntry set) {
        List<String> parts = new ArrayList<>();
        if (!Boolean.FALSE.equals(set.getEffortRecorded()) && set.getRir() >= 0) {
            parts.add(TargetText.repsLeft(activity, set.getRir()));
        }
        if (SetEntry.TYPE_DROP.equals(set.getType())) {
            parts.add(activity.getString(R.string.rd_drop_set));
        }
        if (SetEntry.TYPE_FAILURE.equals(set.getType())) {
            parts.add(activity.getString(R.string.set_type_failure));
        }
        if (!set.hasRecordedType()) {
            parts.add(activity.getString(R.string.rd_type_unknown));
        }
        if (set.isSyncConflict()) {
            parts.add(activity.getString(R.string.ux_review_edits));
        }
        for (SetRevision revision : set.getPreviousValues()) {
            parts.add(activity.getString(R.string.ux_previous_values) + " " + SetConflictDialog.label(activity,
                    revision));
        }
        return parts.isEmpty() ? null : TextUtils.join(" · ", parts);
    }

    /** Nothing is asked: one tap brings the workout back. */
    private static void delete(BaseActivity activity, Workout workout, BottomSheetDialog[] holder,
            @Nullable Runnable onChanged) {
        AppData.get().deleteWorkout(workout);
        holder[0].dismiss();
        changed(onChanged);
        Feedback.undo(activity, activity.getString(R.string.workout_deleted), () -> {
            AppData.get().restoreWorkout(workout);
            changed(onChanged);
        });
    }

    private static void changed(@Nullable Runnable onChanged) {
        if (onChanged != null) {
            onChanged.run();
        }
    }
}
