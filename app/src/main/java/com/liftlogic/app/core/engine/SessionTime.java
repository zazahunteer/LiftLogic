package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import java.util.List;

/**
 * How long a training day takes: a general warm-up, getting to and setting up every exercise
 * (with a lighter set or two before a heavy one), the sets themselves and the rest between them.
 */
public final class SessionTime {

    static final int WARM_UP_SECONDS = 5 * 60;
    private static final int SETUP_BARBELL_SECONDS = 150;
    private static final int SETUP_COMPOUND_SECONDS = 120;
    private static final int SETUP_SIMPLE_SECONDS = 60;
    private static final int SECONDS_PER_REP = 4;
    private static final int MINUTES_PER_EXERCISE = 15;
    private static final int FEWEST_EXERCISES = 3;
    private static final int MOST_EXERCISES = 8;

    private SessionTime() {
    }

    static int setup(Exercise exercise) {
        if (!exercise.isCompound()) {
            return SETUP_SIMPLE_SECONDS;
        }
        return exercise.getEquipment() == Equipment.BARBELL ? SETUP_BARBELL_SECONDS : SETUP_COMPOUND_SECONDS;
    }

    static int set(Exercise exercise, int repsMin, int repsMax) {
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        int sides = info != null && info.unilateral ? 2 : 1;
        return (repsMin + repsMax) / 2 * SECONDS_PER_REP * sides;
    }

    /** The whole exercise. The rest after the last set is the way to the next exercise. */
    static int exercise(Exercise exercise, int sets, int repsMin, int repsMax, int rest) {
        return setup(exercise) + sets * set(exercise, repsMin, repsMax) + Math.max(0, sets - 1) * rest;
    }

    /** The estimated length of any day, also one the user wrote. 0 for an empty day. */
    public static int minutes(DayPlan day, UserProfile profile, int defaultRest) {
        int seconds = 0;
        for (PlannedExercise line : day.getExercises()) {
            Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
            if (exercise == null) {
                continue;
            }
            int min = line.ownRange() ? line.getRepsMin() : exercise.getMinReps();
            int max = line.ownRange() ? line.getRepsMax() : exercise.getMaxReps();
            seconds += exercise(exercise, line.getSets(), min, max, rest(line, day, profile, defaultRest));
        }
        return seconds == 0 ? 0 : inMinutes(seconds + WARM_UP_SECONDS);
    }

    /** In a superset only its last exercise is followed by a rest, the longest one of the round. */
    public static int rest(PlannedExercise line, DayPlan day, UserProfile profile, int defaultRest) {
        List<PlannedExercise> round = Supersets.round(day.getExercises(), day.getExercises().indexOf(line));
        if (round.get(round.size() - 1) != line) {
            return 0;
        }
        int longest = 0;
        for (PlannedExercise part : round) {
            longest = Math.max(longest, RestPolicy.seconds(part, day, profile, defaultRest));
        }
        return longest;
    }

    /** The usual number of exercises for the time of one workout: about a quarter of an hour each. */
    public static int exercisesFor(int minutes) {
        return Math.max(FEWEST_EXERCISES, Math.min(MOST_EXERCISES, minutes / MINUTES_PER_EXERCISE + 1));
    }

    static int inMinutes(int seconds) {
        return (seconds + 59) / 60;
    }
}
