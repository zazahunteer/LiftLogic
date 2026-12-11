package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Small changes inside the days the user wrote. Exercises, order and reps stay as they are. */
public final class PlanAdjuster {

    private static final int MOST_SETS = 6;

    private PlanAdjuster() {
    }

    /**
     * Adds sets to the exercises of one muscle, or takes them away. One set at a time: a new one
     * goes to the exercise with the fewest sets, a removed one comes from the exercise with the most.
     *
     * @return the change that was really made. 0 when the plan has no exercise for this muscle.
     */
    public static int changeSets(List<DayPlan> plan, MuscleGroup muscle, int change) {
        return changeSets(plan, muscle, change, Integer.MAX_VALUE);
    }

    /** @param mostADay the most sets the muscle may have on one day of the plan after the change */
    public static int changeSets(List<DayPlan> plan, MuscleGroup muscle, int change, int mostADay) {
        int done = 0;
        int step = Integer.signum(change);
        while (done != change) {
            PlannedExercise best = lineToChange(plan, muscle, step, mostADay);
            if (best == null) {
                return done;
            }
            best.setSets(best.getSets() + step);
            done += step;
        }
        return done;
    }

    /** The sets every muscle gets in one week of the plan. Every muscle is in the result. */
    public static Map<MuscleGroup, Double> weeklySets(UserProfile profile) {
        return weeklySets(profile.getPlan(), profile.getTrainingDays().size());
    }

    static Map<MuscleGroup, Double> weeklySets(List<DayPlan> plan, int trainingDays) {
        Map<MuscleGroup, Double> result = new EnumMap<>(MuscleGroup.class);
        // With 4 training days and a plan of 3 days, every day comes a little more than once a week.
        double turns = plan.isEmpty() ? 0 : trainingDays / (double) plan.size();
        for (MuscleGroup muscle : MuscleGroup.values()) {
            double sets = 0;
            for (DayPlan day : plan) {
                sets += setsOn(day, muscle);
            }
            result.put(muscle, sets * turns);
        }
        return result;
    }

    /** @param step 1 to add a set, -1 to take one away */
    public static boolean canChange(List<DayPlan> plan, MuscleGroup muscle, int step) {
        return canChange(plan, muscle, step, Integer.MAX_VALUE);
    }

    public static boolean canChange(List<DayPlan> plan, MuscleGroup muscle, int step, int mostADay) {
        return lineToChange(plan, muscle, step, mostADay) != null;
    }

    /** The sets of a muscle on one day of the plan. */
    static double setsOn(DayPlan day, MuscleGroup muscle) {
        double sets = 0;
        for (PlannedExercise line : day.getExercises()) {
            Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
            sets += exercise == null ? 0 : line.getSets() * exercise.muscleShare(muscle);
        }
        return sets;
    }

    private static PlannedExercise lineToChange(List<DayPlan> plan, MuscleGroup muscle, int step, int mostADay) {
        PlannedExercise best = null;
        for (DayPlan day : plan) {
            if (step > 0 && setsOn(day, muscle) + step > mostADay) {
                continue;
            }
            for (PlannedExercise line : day.getExercises()) {
                Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
                int sets = line.getSets() + step;
                // The sets of a heavy, volume or light day of a focus lift belong to that day.
                if (exercise == null || exercise.getPrimary() != muscle || sets < 1 || sets > MOST_SETS
                        || line.roleValue() != null) {
                    continue;
                }
                if (best == null || step * line.getSets() < step * best.getSets()) {
                    best = line;
                }
            }
        }
        return best;
    }
}
