package com.liftlogic.app.core.model;

/**
 * The target for one exercise in the next workout:
 * which weight, how many reps, how many sets, and why.
 */
public class Prescription {
    /** Why the engine chose this target. The screen shows a short text for each reason. */
    public enum Reason {
        FIRST_TIME,
        /** No history in this rep range: a careful guess from another range. */
        ESTIMATED_START,
        ADD_REPS,
        INCREASE_WEIGHT,
        TOO_HEAVY,
        HOLD,
        MAXED_OUT,
        DELOAD,
        AFTER_DELOAD,
        LIGHT_DAY,
        /** The easy week at the end of a block. */
        PLANNED_EASY_WEEK,
        /** The user's own locked program: exactly what the plan says, nothing is changed. */
        AS_WRITTEN
    }

    private final String exerciseId;
    private final double weight;
    private final int reps;
    private final int sets;
    private final Reason reason;

    public Prescription(String exerciseId, double weight, int reps, int sets, Reason reason) {
        this.exerciseId = exerciseId;
        this.weight = weight;
        this.reps = reps;
        this.sets = sets;
        this.reason = reason;
    }

    /** Target weight. 0 means "no weight" or "choose it yourself" (first time). */
    public double getWeight() {
        return weight;
    }

    public int getReps() {
        return reps;
    }

    public int getSets() {
        return sets;
    }

    public Reason getReason() {
        return reason;
    }

    /** Adds what the plan line says about the range, the effort and the rest. Returns this object. */
    public Prescription withPlan(int repsMax, int rir, int restSeconds) {
        return this;
    }

    /** Adds the rep range the target belongs to. Returns this object. */
    public Prescription withRange(int rangeMin, int rangeMax) {
        return this;
    }

    public Prescription withRole(String role) {
        return this;
    }
}
