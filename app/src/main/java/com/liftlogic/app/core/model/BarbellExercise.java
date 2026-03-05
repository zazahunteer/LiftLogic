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

    @Override
    public double weightStep(Gym gym) {
        double smallest = gym == null ? 0 : gym.smallestPlate();
        return smallest > 0 ? smallest * 2 : DEFAULT_STEP;
    }

    /** The bar alone is the lightest option, then it grows in steps of two plates. */
    @Override
    public double roundDown(double weight, Gym gym) {
        double bar = gym == null ? 0 : gym.getBarWeight();
        if (weight <= bar) {
            return bar;
        }
        double step = weightStep(gym);
        return bar + Math.floor((weight - bar) / step + 1e-9) * step;
    }
}
