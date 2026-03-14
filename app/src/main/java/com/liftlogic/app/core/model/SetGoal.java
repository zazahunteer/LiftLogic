package com.liftlogic.app.core.model;

/**
 * The target of one set when the sets of an exercise are not all the same, for example one heavy set and then
 * three lighter ones. Saved in Firestore inside a {@link PlannedExercise} of a workout.
 */
public class SetGoal {
    /** Empty constructor, Firestore needs it to build the object. */
    public SetGoal() {
    }

    public SetGoal(double weight, int reps, int rir) {
    }
}
