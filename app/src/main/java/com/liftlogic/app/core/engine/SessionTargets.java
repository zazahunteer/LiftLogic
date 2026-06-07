package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;

/**
 * Keeps the target of every exercise inside the workout itself.
 *
 * The target is calculated once, when the exercise joins the session. After
 * that the saved copy is used, so a change of the plan or of the history in the
 * middle of a workout never moves the numbers the user already sees.
 */
public final class SessionTargets {

    private SessionTargets() {
    }

    /** Saves the target in the workout. The reason is saved by {@link #remember}. */
    public static void freeze(Workout workout, Prescription target, int restSeconds) {
        PlannedExercise copy = new PlannedExercise(target.getExerciseId(), target.getSets());
        copy.setWeight(target.getWeight());
        copy.setRepsMin(target.getReps());
        copy.setRepsMax(target.getRepsMax());
        copy.setRangeMin(target.getRangeMin());
        copy.setRangeMax(target.getRangeMax());
        copy.setRir(target.getRir());
        copy.setRestOverrideSeconds(restSeconds);
        copy.setRole(target.getRole());
        copy.setSetGoals(target.getGoals().isEmpty() ? null : new ArrayList<>(target.getGoals()));
        workout.getPrescriptions().put(target.getExerciseId(), copy);
    }

    /**
     * The same for a line of the plan: its rest and its superset come along.
     *
     * @param planned the line, or null when the exercise was added or swapped in by hand
     * @param day     the day of the plan, or null
     */
    public static void freeze(Workout workout, Prescription target, PlannedExercise planned, DayPlan day,
            UserProfile profile, int usualRest) {
        int rest = RestPolicy.seconds(planned, day, profile, usualRest);
        target.withPlan(target.getRepsMax(), target.getRir(), rest);
        freeze(workout, target, rest);
        if (planned != null) {
            workout.getPrescriptions().get(target.getExerciseId()).setSupersetGroup(planned.getSupersetGroup());
        }
    }

    /**
     * The saved target, or null when this exercise has none yet.
     *
     * @param defaultRest the rest in seconds for a copy that was saved without one
     */
    public static Prescription restore(Workout workout, String exerciseId, int defaultRest) {
        PlannedExercise copy = workout.getPrescriptions().get(exerciseId);
        if (copy == null) {
            return null;
        }
        int rest = copy.getRestOverrideSeconds() == null ? defaultRest : copy.getRestOverrideSeconds();
        return new Prescription(exerciseId, copy.getWeight(), copy.getRepsMin(), copy.getSets(),
                reasonOf(workout, exerciseId)).withPlan(copy.getRepsMax(), copy.getRir(), rest)
                .withRange(copy.getRangeMin(), copy.getRangeMax()).withRole(copy.getRole())
                .withGoals(copy.getSetGoals());
    }

    /** The engine reads the reason next time, for example to know that this session was a deload. */
    public static void remember(Workout workout, Prescription target) {
        workout.getReasons().put(target.getExerciseId(), target.getReason().name());
    }

    /** A reason written by a newer version of the app is unknown here and reads as "as written". */
    private static Prescription.Reason reasonOf(Workout workout, String exerciseId) {
        try {
            return Prescription.Reason.valueOf(workout.reasonOf(exerciseId));
        } catch (RuntimeException unknown) {
            return Prescription.Reason.AS_WRITTEN;
        }
    }
}
