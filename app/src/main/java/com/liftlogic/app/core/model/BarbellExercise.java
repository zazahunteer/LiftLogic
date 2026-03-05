package com.liftlogic.app.core.model;

/**
 * An exercise with a barbell. The weight is the bar plus plates on both sides,
 * so the smallest step is two of the lightest plates.
 */
public class BarbellExercise extends Exercise {

    private static final double DEFAULT_STEP = 2.5;

    public BarbellExercise(String id, String name, MuscleGroup primary,
                           int minReps, int maxReps, boolean compound, MuscleGroup... secondary) {
        super(id, name, Equipment.BARBELL, primary, minReps, maxReps, compound, secondary);
    }

    @Override
    public boolean isWeighted() {
        return true;
    }
}
