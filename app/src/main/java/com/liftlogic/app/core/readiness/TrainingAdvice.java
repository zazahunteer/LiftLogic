package com.liftlogic.app.core.readiness;

/**
 * What to do with the planned workout of today.
 * The progression engine uses it to change the planned weights and sets.
 */
public class TrainingAdvice {
    public enum Decision {
        /** Train as planned, the weight may go up. */
        TRAIN_AS_PLANNED,
        /** Train, but keep the weights of the last workout. */
        TRAIN_WITHOUT_PROGRESSION,
        /** Train with less weight and fewer sets. */
        TRAIN_LIGHT,
        /** The last week of a training block: lighter for everybody, not because of today's readiness. */
        PLANNED_EASY_WEEK,
        /** Better to rest today. */
        REST,
        /** Nothing is known or nothing was confirmed: the app plans as usual. */
        NO_DATA
    }

    private final Decision decision;
    private final boolean progressionAllowed;
    private final double weightMultiplier;
    private final int setsChange;
    private final boolean accessoriesOnly;

    public TrainingAdvice(Decision decision, boolean progressionAllowed,
                          double weightMultiplier, int setsChange) {
        this(decision, progressionAllowed, weightMultiplier, setsChange, false);
    }

    /**
     * @param accessoriesOnly true when sets are removed only from single-joint exercises,
     *                        so the main lifts keep their practice
     */
    public TrainingAdvice(Decision decision, boolean progressionAllowed,
                          double weightMultiplier, int setsChange, boolean accessoriesOnly) {
        this.decision = decision;
        this.progressionAllowed = progressionAllowed;
        this.weightMultiplier = weightMultiplier;
        this.setsChange = setsChange;
        this.accessoriesOnly = accessoriesOnly;
    }

    public Decision getDecision() {
        return decision;
    }

    public boolean isAccessoriesOnly() {
        return accessoriesOnly;
    }

    /** False means the progression engine must not raise the weight or the reps today. */
    public boolean isProgressionAllowed() {
        return progressionAllowed;
    }

    public double getWeightMultiplier() {
        return weightMultiplier;
    }

    public int getSetsChange() {
        return setsChange;
    }

    /** The number of sets to do today, never less than one. */
    public int adjustSets(int plannedSets) {
        return Math.max(1, plannedSets + setsChange);
    }
}
