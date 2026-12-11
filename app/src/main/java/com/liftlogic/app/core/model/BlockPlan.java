package com.liftlogic.app.core.model;

/** The choice to train in blocks. Saved inside the profile, null there means no blocks. */
public class BlockPlan {
    /** How many weeks a block has, the easy one at its end included. */
    private int weeks;
    /** The first day of the first block. The next blocks follow it without a gap. */
    private long startEpochDay;
    /** {@link #LIFT_GOAL}, or null for the usual blocks with an easy week. */
    private String kind;
    /** The lift of the goal. */
    private String exerciseId;
    /** The goal in kilograms. */
    private double goalKg;
    /** The day of the goal, 0 without a date. */
    private long goalEpochDay;
    /** Two or three days of this lift a week. */
    private int timesAWeek;
    private boolean shortOnTime;

    /** Twelve weeks towards a weight in one lift. Older versions take no block of this length and show none. */
    public static final String LIFT_GOAL = "LIFT_GOAL";

    public boolean isLiftGoal() {
        return LIFT_GOAL.equals(kind);
    }

    /** True when this block works towards a weight in the given lift. */
    public boolean isFor(String exerciseId) {
        return isLiftGoal() && exerciseId.equals(this.exerciseId);
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getExerciseId() {
        return exerciseId;
    }

    public void setExerciseId(String exerciseId) {
        this.exerciseId = exerciseId;
    }

    public double getGoalKg() {
        return goalKg;
    }

    public void setGoalKg(double goalKg) {
        this.goalKg = goalKg;
    }

    public long getGoalEpochDay() {
        return goalEpochDay;
    }

    public void setGoalEpochDay(long goalEpochDay) {
        this.goalEpochDay = goalEpochDay;
    }

    public int getTimesAWeek() {
        return timesAWeek;
    }

    public void setTimesAWeek(int timesAWeek) {
        this.timesAWeek = timesAWeek;
    }

    public boolean isShortOnTime() {
        return shortOnTime;
    }

    public void setShortOnTime(boolean shortOnTime) {
        this.shortOnTime = shortOnTime;
    }

    /** Empty constructor, Firestore needs it to build the object. */
    public BlockPlan() {
    }

    public BlockPlan(int weeks, long startEpochDay) {
        this.weeks = weeks;
        this.startEpochDay = startEpochDay;
    }

    public int getWeeks() {
        return weeks;
    }

    public void setWeeks(int weeks) {
        this.weeks = weeks;
    }

    public long getStartEpochDay() {
        return startEpochDay;
    }

    public void setStartEpochDay(long startEpochDay) {
        this.startEpochDay = startEpochDay;
    }
}
