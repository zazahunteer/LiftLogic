package com.liftlogic.app.core.model;

/**
 * The target of one set when the sets of an exercise are not all the same, for example one heavy set and then
 * three lighter ones. Saved in Firestore inside a {@link PlannedExercise} of a workout.
 */
public class SetGoal {
    private double weight;
    private int reps;
    /** Reps in reserve, -1 when the plan does not say. */
    private int rir = -1;

    /** Empty constructor, Firestore needs it to build the object. */
    public SetGoal() {
    }

    public SetGoal(double weight, int reps, int rir) {
        this.weight = weight;
        this.reps = reps;
        this.rir = rir;
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = weight;
    }

    public int getReps() {
        return reps;
    }

    public void setReps(int reps) {
        this.reps = reps;
    }

    public int getRir() {
        return rir;
    }

    public void setRir(int rir) {
        this.rir = rir;
    }
}
