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

    @Override
    public boolean isWeighted() {
        return base.isWeighted();
    }

    /** The exercise from the library, for checks like "is it a barbell lift". */
    public Exercise getBase() {
        return base;
    }
}
