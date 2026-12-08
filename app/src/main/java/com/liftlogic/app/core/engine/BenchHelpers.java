package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise.Role;
import com.liftlogic.app.core.model.UserProfile;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The two exercises a bench goal always has next to the bench press: one more for the chest, one for the triceps. */
final class BenchHelpers {
    /** The upper chest and dumbbells first: they train what the flat bar trains less. */
    private static final List<String> CHEST = Arrays.asList("incline_db_press", "incline_bench_press", "db_bench_press");

    private BenchHelpers() {
    }

    /** The muscles that need a helper, none without a bench goal. */
    static List<MuscleGroup> muscles(UserProfile profile) {
        boolean goal = profile.getBlock() != null && profile.getBlock().isFor(ExerciseCatalog.BENCH);
        return goal ? Arrays.asList(MuscleGroup.CHEST, MuscleGroup.TRICEPS) : Collections.emptyList();
    }

    /** The emptiest day where the muscle belongs. The heavy day of the bench press only when there is no other. */
    static PlanDay day(List<PlanDay> days, MuscleGroup muscle) {
        PlanDay best = null;
        for (PlanDay day : days) {
            if (TrainingSplit.muscles(day.kind).contains(muscle) && (best == null || cost(day) < cost(best))) {
                best = day;
            }
        }
        return best;
    }

    private static int cost(PlanDay day) {
        int cost = day.lines.size();
        for (PlanLine line : day.lines) {
            cost += line.role == Role.STRENGTH_PRIORITY ? PlanGenerator.MAX_EXERCISES : 0;
        }
        return cost;
    }

    /** @return null when the gym has nothing for the muscle besides the bench press */
    static Exercise exercise(List<Exercise> possible, MuscleGroup muscle) {
        Exercise best = null;
        int bestCost = 0;
        for (int i = 0; i < possible.size(); i++) {
            Exercise exercise = possible.get(i);
            if (exercise.getPrimary() != muscle || ExerciseCatalog.BENCH.equals(exercise.getId())) {
                continue;
            }
            int wanted = CHEST.indexOf(exercise.getId());
            int cost = wanted >= 0 ? wanted - possible.size() : i + (exercise.isCompound() ? possible.size() : 0);
            if (best == null || cost < bestCost) {
                best = exercise;
                bestCost = cost;
            }
        }
        return best;
    }
}
