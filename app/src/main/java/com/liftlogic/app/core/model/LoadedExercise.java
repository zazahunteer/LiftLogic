package com.liftlogic.app.core.model;

/**
 * An exercise with dumbbells, a cable or a machine.
 * The weight changes in fixed steps that depend on the gym.
 */
public class LoadedExercise extends Exercise {

    private static final double DEFAULT_STEP = 2.5;

    public LoadedExercise(String id, String name, Equipment equipment, MuscleGroup primary,
                          int minReps, int maxReps, boolean compound, MuscleGroup... secondary) {
        super(id, name, equipment, primary, minReps, maxReps, compound, secondary);
    }

    @Override
    public boolean isWeighted() {
        return true;
    }

    @Override
    public double weightStep(Gym gym) {
        if (gym == null) {
            return DEFAULT_STEP;
        }
        double step = getEquipment() == Equipment.DUMBBELLS ? gym.getDumbbellStep() : gym.getMachineStep();
        return step > 0 ? step : DEFAULT_STEP;
    }
}
