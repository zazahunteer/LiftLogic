package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
        /** A replacement the user never did: a careful guess from the exercise it stands in for. */
        SIMILAR_START,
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
        AS_WRITTEN,
        // New names only at the end: an older version of the app reads them as AS_WRITTEN.
        /** From the estimated max of this lift. */
        BY_ESTIMATE,
        /** The first workout after more than three weeks without this lift. */
        AFTER_BREAK,
        /** The same target, but the first set goes on until one rep is left: nobody answered lately. */
        OPEN_SET,
        /** One day of the twelve weeks of a bench goal. */
        BLOCK_WEEK
    }

    private final String exerciseId;
    private final double weight;
    private final int reps;
    private final int sets;
    private final Reason reason;
    /** The top of the rep range, 0 when the target is one number. */
    private int repsMax;
    /** The rep range the target was calculated for, 0 when unknown. */
    private int rangeMin;
    private int rangeMax;
    /** Target reps in reserve, -1 when the plan does not say. */
    private int rir = -1;
    /** Rest after a set in seconds, 0 to use the general setting. */
    private int restSeconds;
    /** One target for every set, or empty when all sets are the same. */
    private List<SetGoal> goals = Collections.emptyList();
    /** A name of a {@link PlannedExercise.Role} value, or null. */
    private String role;

    public Prescription(String exerciseId, double weight, int reps, int sets, Reason reason) {
        this.exerciseId = exerciseId;
        this.weight = weight;
        this.reps = reps;
        this.sets = sets;
        this.reason = reason;
    }

    public String getExerciseId() {
        return exerciseId;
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

    /** The same target with another number of sets, for example an exercise closed after a replacement. */
    public Prescription withSets(int newSets) {
        return new Prescription(exerciseId, weight, reps, newSets, reason)
                .withPlan(repsMax, rir, restSeconds).withRange(rangeMin, rangeMax).withRole(role)
                .withGoals(goals.subList(0, Math.min(goals.size(), newSets)));
    }

    /** Adds what the plan line says about the range, the effort and the rest. Returns this object. */
    public Prescription withPlan(int repsMax, int rir, int restSeconds) {
        this.repsMax = repsMax;
        this.rir = rir;
        this.restSeconds = restSeconds;
        return this;
    }

    /** Adds the rep range the target belongs to. Returns this object. */
    public Prescription withRange(int rangeMin, int rangeMax) {
        this.rangeMin = rangeMin;
        this.rangeMax = rangeMax;
        return this;
    }

    /** Adds a target for every single set. Returns this object. */
    public Prescription withGoals(List<SetGoal> goals) {
        this.goals = goals == null ? Collections.emptyList() : new ArrayList<>(goals);
        return this;
    }

    public Prescription withRole(String role) {
        this.role = role;
        return this;
    }

    public List<SetGoal> getGoals() {
        return goals;
    }

    /**
     * The target of one set.
     *
     * @param number the place of the set among the planned ones, from 0. Extra sets repeat the last target.
     */
    public SetGoal goalOf(int number) {
        return goals.isEmpty() ? new SetGoal(weight, reps, rir) : goals.get(Math.min(number, goals.size() - 1));
    }

    public String getRole() {
        return role;
    }

    public int getRangeMin() {
        return rangeMin;
    }

    public int getRangeMax() {
        return rangeMax;
    }

    public int getRepsMax() {
        return repsMax;
    }

    public int getRir() {
        return rir;
    }

    public int getRestSeconds() {
        return restSeconds;
    }
}
