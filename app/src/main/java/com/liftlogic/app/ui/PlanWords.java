package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.SessionTime;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** A plan day and its lines in a few plain words. */
final class PlanWords {
    /** More names than this do not fit into one line. */
    private static final int MOST_MUSCLES = 3;

    private PlanWords() {
    }

    /** "Chest, Back, Biceps": what the day trains most, the biggest share first. */
    static String muscles(Context context, DayPlan day) {
        Map<MuscleGroup, Integer> sets = new EnumMap<>(MuscleGroup.class);
        for (PlannedExercise line : day.getExercises()) {
            Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
            if (exercise != null) {
                sets.merge(exercise.getPrimary(), line.getSets(), Integer::sum);
            }
        }
        List<MuscleGroup> order = new ArrayList<>(sets.keySet());
        order.sort((first, second) -> sets.get(second) - sets.get(first));
        return Labels.names(context, order.subList(0, Math.min(MOST_MUSCLES, order.size())));
    }

    /** "7 exercises · about 55 min". */
    static String size(Context context, DayPlan day) {
        int minutes = SessionTime.minutes(day, AppData.get().getProfile(), new Prefs(context).getRestSeconds());
        String exercises = Formats.count(context, R.plurals.ux_exercises, day.getExercises().size());
        return minutes <= 0 ? exercises : exercises + " · " + context.getString(R.string.plan_minutes, minutes);
    }

    /** "3 sets, 6 to 10 reps", with the superset when there is one. */
    static String line(Context context, DayPlan day, PlannedExercise line) {
        String sets = Formats.count(context, R.plurals.planned_sets, line.getSets());
        String text = context.getString(R.string.plan_line, sets, range(context, line));
        return SupersetText.join(text, SupersetText.place(context, day.getExercises(), line.getExerciseId()));
    }

    /** "6 to 10", or one number when both ends are the same. */
    static String range(Context context, PlannedExercise line) {
        int low = lowest(line);
        int high = highest(line);
        return low == high ? String.valueOf(low) : context.getString(R.string.plan_range, low, high);
    }

    /** A line of an older plan has no range of its own and uses the one of the exercise. */
    static int lowest(PlannedExercise line) {
        Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
        return line.ownRange() || exercise == null ? line.getRepsMin() : exercise.getMinReps();
    }

    static int highest(PlannedExercise line) {
        Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
        return line.ownRange() || exercise == null ? line.getRepsMax() : exercise.getMaxReps();
    }

    static String name(Context context, PlannedExercise line) {
        Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
        return exercise == null ? line.getExerciseId() : ExerciseWords.name(context, exercise);
    }

    /** "1:45", or that there is none. */
    static String rest(Context context, int seconds) {
        return seconds <= 0 ? context.getString(R.string.ux_no_rest) : Formats.clock(seconds);
    }

    /** The same for TalkBack. */
    static String restSpoken(Context context, int seconds) {
        return seconds <= 0 ? context.getString(R.string.ux_no_rest) : Spoken.duration(seconds);
    }
}
