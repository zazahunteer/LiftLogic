package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The week of a bench goal. {@link PlanGenerator} gives the bench press its two or three days; here the
 * exercises that help it get their reps, and the back gets at least as many sets as the chest.
 */
public final class BenchGoalPlan {
    private static final Set<MuscleGroup> HELPERS = EnumSet.of(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.BACK);
    private static final int LOW = 6;
    private static final int HIGH = 12;
    /** A range narrower than this leaves nowhere to go. */
    private static final int RANGE = 2;

    private BenchGoalPlan() {
    }

    /** @param profile the answers of the user, with the bench goal already in its block */
    public static List<DayPlan> build(UserProfile profile, Gym gym) {
        List<DayPlan> plan = new PlanGenerator(true).generate(profile, gym);
        for (DayPlan day : plan) {
            for (PlannedExercise line : day.getExercises()) {
                Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
                if (line.roleValue() == null && exercise.isWeighted() && HELPERS.contains(exercise.getPrimary())) {
                    line.setRepsMax(Math.max(LOW + RANGE, Math.min(HIGH, line.getRepsMax())));
                    line.setRepsMin(Math.max(LOW, Math.min(line.getRepsMax() - RANGE, line.getRepsMin())));
                    line.setRir(exercise.isCompound() ? 2 : 1);
                }
            }
        }
        balance(plan);
        return plan;
    }

    /** A set of the exercises around the bench press becomes a set for the back, so the days keep their length. */
    private static void balance(List<DayPlan> plan) {
        while (sets(plan, MuscleGroup.BACK) < sets(plan, MuscleGroup.CHEST)) {
            boolean less = lessChest(plan);
            boolean more = PlanAdjuster.changeSets(plan, MuscleGroup.BACK, 1, PlanDay.MOST_SETS_A_MUSCLE) != 0;
            if (!less && !more) {
                return;
            }
        }
    }

    private static boolean lessChest(List<DayPlan> plan) {
        PlannedExercise most = null;
        for (DayPlan day : plan) {
            for (PlannedExercise line : day.getExercises()) {
                boolean helper = line.roleValue() == null && line.getSets() > 1
                        && ExerciseCatalog.byId(line.getExerciseId()).getPrimary() == MuscleGroup.CHEST;
                most = helper && (most == null || line.getSets() > most.getSets()) ? line : most;
            }
        }
        if (most != null) {
            most.setSets(most.getSets() - 1);
        }
        return most != null;
    }

    static double sets(List<DayPlan> plan, MuscleGroup muscle) {
        double sets = 0;
        for (DayPlan day : plan) {
            sets += PlanAdjuster.setsOn(day, muscle);
        }
        return sets;
    }
}
