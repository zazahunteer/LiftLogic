package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;

import java.util.List;

/**
 * Progression for exercises without weight: one more rep than last time,
 * until the top of the rep range is reached.
 */
public class RepsProgression implements ProgressionStrategy {

    @Override
    public Prescription next(Exercise exercise, List<SetEntry> lastSets, Gym gym, int plannedSets) {
        if (lastSets.isEmpty()) {
            return new Prescription(exercise.getId(), 0, exercise.getMinReps(), plannedSets,
                    Prescription.Reason.FIRST_TIME);
        }
        int lowestReps = Integer.MAX_VALUE;
        for (SetEntry set : lastSets) {
            lowestReps = Math.min(lowestReps, set.getReps());
        }
        if (lowestReps >= exercise.getMaxReps()) {
            return new Prescription(exercise.getId(), 0, exercise.getMaxReps(), plannedSets,
                    Prescription.Reason.MAXED_OUT);
        }
        return new Prescription(exercise.getId(), 0, lowestReps + 1, plannedSets,
                Prescription.Reason.ADD_REPS);
    }
}
