package com.liftlogic.app.core.model;

/**
 * An exercise done with the weight of the body only.
 * There is no weight to raise, so progress means more reps.
 */
public class BodyweightExercise extends Exercise {

    public BodyweightExercise(String id, String name, Equipment equipment, MuscleGroup primary,
                              int minReps, int maxReps, boolean compound, MuscleGroup... secondary) {
        super(id, name, equipment, primary, minReps, maxReps, compound, secondary);
    }

    @Override
    public boolean isWeighted() {
        return false;
    }

    @Override
    public double weightStep(Gym gym) {
        return 0;
    }
}
