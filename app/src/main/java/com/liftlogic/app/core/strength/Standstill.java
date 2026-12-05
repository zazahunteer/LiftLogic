package com.liftlogic.app.core.strength;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** A lift stands still: what could be the reason, and the one thing to change. */
public final class Standstill {

    /** Things that explain a standstill better than the plan does. */
    public enum Finding {SHORT_SLEEP, WEIGHT_LOSS, MISSED_WORKOUTS}

    /** One change at a time, or nobody knows what helped. */
    public enum Action {
        /** The planned workouts first: a plan that was not done can not be judged. */
        DO_THE_PLAN,
        EASY_WEEK,
        MORE_SETS,
        OTHER_REPS
    }

    public final Set<Finding> findings;
    public final Action action;

    private Standstill(Set<Finding> findings, Action action) {
        this.findings = Collections.unmodifiableSet(findings);
        this.action = action;
    }

    /**
     * @param workoutsDone the share of the planned workouts that was done, 1 is all of them
     * @param shortSleep   hours below the usual night on average, or null when it is not known
     * @param weightChange change of the body weight a week as a share, or null
     * @param tired        true when the answers or the watch say so
     * @param roomForSets  true when the plan can take two more sets of this lift
     */
    public static Standstill of(double workoutsDone, Double shortSleep, Double weightChange, boolean tired,
                                boolean roomForSets) {
        Set<Finding> findings = EnumSet.noneOf(Finding.class);
        if (shortSleep != null && shortSleep >= StrengthConfig.SHORT_SLEEP_HOURS) {
            findings.add(Finding.SHORT_SLEEP);
        }
        if (MuscleVerdict.losesWeightFast(weightChange)) {
            findings.add(Finding.WEIGHT_LOSS);
        }
        if (workoutsDone < StrengthConfig.ENOUGH_WORKOUTS) {
            findings.add(Finding.MISSED_WORKOUTS);
            return new Standstill(findings, Action.DO_THE_PLAN);
        }
        return new Standstill(findings, tired ? Action.EASY_WEEK : roomForSets ? Action.MORE_SETS : Action.OTHER_REPS);
    }
}
