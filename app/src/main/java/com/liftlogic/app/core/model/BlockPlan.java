package com.liftlogic.app.core.model;

/** The choice to train in blocks. Saved inside the profile, null there means no blocks. */
public class BlockPlan {
    /** {@link #LIFT_GOAL}, or null for the usual blocks with an easy week. */
    private String kind;
    /** The lift of the goal. */
    private String exerciseId;
    /** Two or three days of this lift a week. */
    private int timesAWeek;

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

    public int getTimesAWeek() {
        return timesAWeek;
    }

    /** Empty constructor, Firestore needs it to build the object. */
    public BlockPlan() {
    }

    public BlockPlan(int weeks, long startEpochDay) {
    }
}
