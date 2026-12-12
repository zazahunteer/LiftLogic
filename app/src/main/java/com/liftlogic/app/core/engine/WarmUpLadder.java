package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.List;

/**
 * The warm-up sets before the first working set: from light to almost the working weight,
 * with fewer reps each time, so the muscles get ready and do not get tired.
 */
public final class WarmUpLadder {

    public static final class Step {
        public final double weight;
        public final int reps;

        private Step(double weight, int reps) {
            this.weight = weight;
            this.reps = reps;
        }
    }

    /** Shares of the working weight and the reps of each step. */
    private static final double[] SHARES = {0.4, 0.6, 0.8, 0.9};
    private static final int[] REPS = {8, 5, 3, 1};
    /** The last single is only for sets of a few heavy reps. */
    private static final int HEAVY_REPS = 5;
    private static final double SMALL_MOVEMENT_SHARE = 0.5;
    private static final int SMALL_MOVEMENT_REPS = 10;
    /** Two steps closer than this share of the working weight are one step. */
    private static final double SMALLEST_GAP = 0.07;
    /** After this many working sets the muscle needs only a short warm-up. */
    private static final int WARM_AFTER_SETS = 2;

    private WarmUpLadder() {
    }

    /**
     * @param working the weight of the first working set
     * @param reps    the reps of the first working set
     * @param warm    true when the same muscle has already worked today
     * @return the steps from light to heavy; empty when no warm-up set is needed
     */
    public static List<Step> steps(Exercise exercise, double working, int reps, Gym gym, boolean warm) {
        List<Step> steps = new ArrayList<>();
        if (!exercise.isWeighted() || working <= 0) {
            return steps;
        }
        if (!exercise.isCompound()) {
            if (!warm) {
                add(steps, exercise, SMALL_MOVEMENT_SHARE, SMALL_MOVEMENT_REPS, working, gym);
            }
            return steps;
        }
        for (int i = 0; i < SHARES.length; i++) {
            boolean lastSingle = i == SHARES.length - 1;
            if (warm ? i == 1 : !lastSingle || reps <= HEAVY_REPS) {
                add(steps, exercise, SHARES[i], REPS[i], working, gym);
            }
        }
        return steps;
    }

    private static void add(List<Step> steps, Exercise exercise, double share, int reps, double working, Gym gym) {
        double weight = exercise.roundDown(working * share, gym);
        double before = steps.isEmpty() ? 0 : steps.get(steps.size() - 1).weight;
        double gap = working * SMALLEST_GAP;
        if (weight > 0 && weight - before >= gap && working - weight >= gap) {
            steps.add(new Step(weight, reps));
        }
    }

    /** How many warm-up sets of the exercise are logged, which is also the place of the next step. */
    public static int done(Workout workout, Exercise exercise) {
        int done = 0;
        for (SetEntry set : workout.allSetsOf(exercise.getId())) {
            done += set.countsAsWork() ? 0 : 1;
        }
        return done;
    }

    /** True when the main muscle of the exercise has already done some working sets in this workout. */
    public static boolean alreadyWarm(Workout workout, Exercise exercise) {
        int sets = 0;
        for (SetEntry set : workout.workSets()) {
            Exercise done = ExerciseCatalog.byId(set.getExerciseId());
            if (done != null && done.muscleShare(exercise.getPrimary()) >= 1) {
                sets++;
            }
        }
        return sets >= WARM_AFTER_SETS;
    }
}
