package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;

import java.util.List;

/**
 * Double progression for exercises with weight.
 * First the reps grow inside the rep range. When all sets reach the top
 * of the range, the weight goes up one step and the reps start again from the
 * bottom of the range. When the user recorded the reps in reserve, the sets must
 * also have had a rep left; sets without an answer are not judged by effort.
 */
public class DoubleProgression implements ProgressionStrategy {

    /** The weight goes up only if the rated sets were not taken to failure. */
    private static final double MIN_RIR_TO_INCREASE = 1;

    /** When the reps are far below the range the weight is cut by this share. */
    private static final double TOO_HEAVY_MULTIPLIER = 0.9;

    @Override
    public Prescription next(Exercise exercise, List<SetEntry> lastSets, Gym gym, int plannedSets) {
        String id = exercise.getId();
        if (lastSets.isEmpty()) {
            return new Prescription(id, 0, exercise.getMinReps(), plannedSets, Prescription.Reason.FIRST_TIME);
        }

        double top = 0;
        for (SetEntry set : lastSets) {
            top = Math.max(top, set.getWeight());
        }

        // Only the sets with the working (heaviest) weight are judged.
        int lowestReps = Integer.MAX_VALUE;
        int rirSum = 0;
        int ratedSets = 0;
        for (SetEntry set : lastSets) {
            if (set.getWeight() == top) {
                lowestReps = Math.min(lowestReps, set.getReps());
                if (set.effortKnown()) {
                    rirSum += set.getRir();
                    ratedSets++;
                }
            }
        }
        // No answer is not "nothing left": without any answer the reps alone decide.
        boolean hadReserve = ratedSets == 0 || (double) rirSum / ratedSets >= MIN_RIR_TO_INCREASE;

        if (lowestReps >= exercise.getMaxReps()) {
            double step = exercise.weightStep(gym);
            // With a bar lighter than the usual one the next weight is still only one step away.
            double heavier = Math.min(top + step, exercise.roundDown(top + step, gym));
            if (hadReserve && heavier > top) {
                return new Prescription(id, heavier, exercise.getMinReps(), plannedSets,
                        Prescription.Reason.INCREASE_WEIGHT);
            }
            // The top of the range was reached, but with no reserve: repeat it first.
            return new Prescription(id, top, exercise.getMaxReps(), plannedSets, Prescription.Reason.HOLD);
        }

        if (lowestReps < exercise.getMinReps() - 1) {
            double lighter = ProgressionEngine.lighter(exercise, top, TOO_HEAVY_MULTIPLIER, gym);
            if (lighter >= top) {
                lighter = Math.max(0, top - exercise.weightStep(gym));
            }
            return new Prescription(id, lighter, exercise.getMinReps(), plannedSets,
                    Prescription.Reason.TOO_HEAVY);
        }

        return new Prescription(id, top, lowestReps + 1, plannedSets, Prescription.Reason.ADD_REPS);
    }
}
