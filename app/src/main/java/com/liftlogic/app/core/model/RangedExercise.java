package com.liftlogic.app.core.model;

/**
 * The same exercise with another rep range. The plan may ask for bench press
 * 3-5 reps on the strength day and 6-8 on the volume day; the progression
 * rules read the range from the exercise, so the plan line wraps it in this.
 */
public class RangedExercise extends Exercise {

    private final Exercise base;

    public RangedExercise(Exercise base, int minReps, int maxReps) {
        super(base.getId(), base.getName(), base.getEquipment(), base.getPrimary(), minReps, maxReps,
                base.isCompound(), base.getSecondary().toArray(new MuscleGroup[0]));
        this.base = base;
    }

    /** Gives the exercise with the range of the plan line, or the exercise itself when the line has none. */
    public static Exercise of(Exercise exercise, PlannedExercise planned) {
        if (planned == null || !planned.ownRange()) {
            return exercise;
        }
        return new RangedExercise(exercise, planned.getRepsMin(), planned.getRepsMax());
    }

    @Override
    public boolean isWeighted() {
        return base.isWeighted();
    }

    @Override
    public double weightStep(Gym gym) {
        return base.weightStep(gym);
    }

    @Override
    public double roundDown(double weight, Gym gym) {
        return base.roundDown(weight, gym);
    }

    /** The exercise from the library, for checks like "is it a barbell lift". */
    public Exercise getBase() {
        return base;
    }
}
