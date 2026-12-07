package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.model.MuscleGroup;

/** What to do with the sets of one muscle. The result decides, and the number of sets only comes after it. */
public final class MuscleVerdict {

    public enum Action {
        /** The strength says nothing yet, or there are almost no sets: the number of sets decides. */
        UNKNOWN,
        /** It works, also with a few sets less than usual. */
        KEEP,
        ADD_SETS,
        /** A third less for one week, then back to the usual sets. */
        REST_WEEK,
        /** Weaker while the body weight drops fast: more sets would not help. */
        EAT_MORE
    }

    /** How the person recovers lately. Without a watch and answers nothing speaks against more work. */
    public enum Recovery {GOOD, POOR, UNKNOWN}

    public final MuscleGroup muscle;
    public final Action action;
    /** Sets a week to add, or to leave out when negative. */
    public final int change;

    private MuscleVerdict(MuscleGroup muscle, Action action, int change) {
        this.muscle = muscle;
        this.action = action;
        this.change = change;
    }

    /**
     * @param sets         the sets a week this muscle really gets
     * @param weightChange change of the body weight a week as a share, or null when it is not known
     */
    public static MuscleVerdict of(MuscleGroup muscle, StrengthTrend trend, double sets, Recovery recovery,
                                   Double weightChange) {
        if (trend == StrengthTrend.NOT_ENOUGH_DATA || trend == StrengthTrend.UNCLEAR
                || trend == StrengthTrend.GROWING && sets < StrengthConfig.FEW_SETS) {
            return new MuscleVerdict(muscle, Action.UNKNOWN, 0);
        }
        if (!trend.isStuck()) {
            return new MuscleVerdict(muscle, Action.KEEP, 0);
        }
        if (trend == StrengthTrend.FALLING && losesWeightFast(weightChange)) {
            return new MuscleVerdict(muscle, Action.EAT_MORE, 0);
        }
        if (recovery == Recovery.POOR || sets >= StrengthConfig.MANY_SETS) {
            return new MuscleVerdict(muscle, Action.REST_WEEK,
                    -(int) Math.max(1, Math.round(sets * StrengthConfig.REST_WEEK_CUT)));
        }
        return new MuscleVerdict(muscle, Action.ADD_SETS,
                Math.min(StrengthConfig.EXTRA_SETS, (int) Math.ceil(StrengthConfig.MANY_SETS - sets)));
    }

    static boolean losesWeightFast(Double weightChange) {
        return weightChange != null && weightChange < StrengthConfig.FAST_WEIGHT_LOSS;
    }
}
