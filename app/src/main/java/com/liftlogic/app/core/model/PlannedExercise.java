package com.liftlogic.app.core.model;

/**
 * One line of the weekly plan: an exercise and how many sets to do.
 */
public class PlannedExercise {
    private String exerciseId;
    private int sets;
    /** The rep range of this line. 0 means "use the range of the exercise itself". */
    private int repsMin;
    private int repsMax;
    /**
     * The rep range the target was calculated for. Only filled in the copy inside a workout,
     * where repsMin holds the target of that day. 0 in workouts of older versions.
     */
    private int rangeMin;
    private int rangeMax;
    /** Target reps in reserve, -1 when the plan does not say. */
    private int rir = -1;
    /** Rest after a set in seconds, 0 to use the general setting. */
    private int restSeconds;
    /** A fixed weight in kilograms from the user's own program, 0 when the plan does not fix it. */
    private double weight;
    /** A name of a {@link Role} value, or null in old plans. */
    private String role;
    private String note;

    /** What the line is in the plan for. */
    public enum Role {
        /** The heavy day of a lift the user wants to get strong in. */
        STRENGTH_PRIORITY,
        /** The day with more reps and sets of the same lift. */
        VOLUME_PRIORITY,
        MAIN,
        ACCESSORY,
        /** The third day: a few light sets with good technique. */
        LIGHT_PRACTICE
    }

    /** Empty constructor, Firestore needs it to build the object. */
    public PlannedExercise() {
    }

    public PlannedExercise(String exerciseId, int sets) {
        this.exerciseId = exerciseId;
        this.sets = sets;
    }

    public String getExerciseId() {
        return exerciseId;
    }

    public int getSets() {
        return sets;
    }

    public void setSets(int sets) {
        this.sets = sets;
    }

    public int getRepsMin() {
        return repsMin;
    }

    public void setRepsMin(int repsMin) {
        this.repsMin = repsMin;
    }

    public int getRepsMax() {
        return repsMax;
    }

    public void setRepsMax(int repsMax) {
        this.repsMax = repsMax;
    }

    public int getRangeMin() {
        return rangeMin;
    }

    public int getRangeMax() {
        return rangeMax;
    }

    public int getRir() {
        return rir;
    }

    public int getRestSeconds() {
        return restSeconds;
    }

    public void setRestSeconds(int restSeconds) {
        this.restSeconds = restSeconds;
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = weight;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    /** True when the plan gives its own rep range for this line. */
    public boolean ownRange() {
        return repsMin > 0 && repsMax >= repsMin;
    }
}
