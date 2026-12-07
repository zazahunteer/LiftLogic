package com.liftlogic.app.core.strength;

/**
 * Keeps one strength estimate per lift for all rep ranges, so a heavy day and a volume day
 * help each other instead of fighting. A Kalman filter with two numbers: level and weekly growth.
 */
public final class StrengthEstimator {

    static final double DAY_FORM = StrengthConfig.DAY_FORM;
    static final double LEVEL_DRIFT = StrengthConfig.LEVEL_DRIFT;
    static final double SLOPE_DRIFT = StrengthConfig.SLOPE_DRIFT;
    static final double SLOPE_PRIOR_SD = StrengthConfig.SLOPE_PRIOR_SD;
    static final double K_SPREAD = StrengthConfig.K_SPREAD;
    static final double SURPRISE = StrengthConfig.SURPRISE;
    /**
     * People stop earlier than they think: on average they had 0.95 reps more than they said
     * (Halperin et al. 2022, 95% CI 0.17 to 1.73). Not added to an honest zero.
     */
    static final double REPS_IN_RESERVE_BIAS = StrengthConfig.REPS_IN_RESERVE_BIAS;
    /** The rep curve of a person who does more reps than most: it proves the least. */
    static final double PROOF_CURVE = StrengthConfig.PROOF_CURVE;
    /**
     * Sets longer than this say little about the max and are not used for it. The rule looks at
     * the reps done, not at reps plus reserve: otherwise the best days would be thrown away.
     */
    static final int MAX_REPS = StrengthConfig.MAX_REPS;

    private StrengthEstimator() {
    }

    public static StrengthState start(double max, double uncertainty, double priorWeeklyGrowth, long day) {
        StrengthState s = new StrengthState();
        s.level = Math.log(max);
        s.slope = priorWeeklyGrowth;
        s.p00 = uncertainty * uncertainty;
        s.p11 = SLOPE_PRIOR_SD * SLOPE_PRIOR_SD;
        s.day = day;
        return s;
    }

    /** The state on a later day, with no new workout. */
    public static StrengthState predict(StrengthState from, long day) {
        StrengthState s = from.copy();
        double weeks = Math.max(0, day - from.day) / 7.0;
        s.level += s.slope * Math.min(weeks, StrengthConfig.GROWS_WITHOUT_LIFT_WEEKS);
        s.p00 += 2 * weeks * s.p01 + weeks * weeks * s.p11 + LEVEL_DRIFT * LEVEL_DRIFT * weeks;
        s.p01 += weeks * s.p11;
        s.p11 += SLOPE_DRIFT * SLOPE_DRIFT * weeks;
        s.day = Math.max(day, from.day);
        return s;
    }

    /**
     * One observation per lift per workout: the first hard work set.
     *
     * @param rir      reps left as the user said, or null when nothing was recorded
     * @param plannedRir what the plan asked for, used with low trust when rir is null
     * @param failed   true when the user could not do the asked reps
     * @param dayForm  the expected form of the day, 1 is normal (see {@link DayForm})
     */
    public static StrengthState observe(StrengthState from, double kg, int reps, Integer rir, int plannedRir,
                                        boolean failed, double dayForm, double k, long day) {
        StrengthState s = predict(from, day);
        // A failed set ended somewhere inside the next rep, so half a rep is added there too.
        double left = failed ? 0.5 : rir != null ? rir + (rir > 0 ? REPS_IN_RESERVE_BIAS : 0) : plannedRir;
        double total = reps + left;
        if (kg <= 0 || reps < 1 || reps > MAX_REPS) {
            return s;
        }
        double repError = failed ? 0.5 : rir != null ? 0.6 + 0.3 * left : 2.5;
        double shape = 1 + (total - 1) / k;
        double curve = (total - 1) / k * K_SPREAD / shape;
        double error = repError / k / shape;
        double r = DAY_FORM * DAY_FORM + curve * curve + error * error;
        double seen = Math.log(RepCurve.max(kg, total, k) / dayForm);
        double diff = seen - s.level;
        double limit = SURPRISE * Math.sqrt(s.p00 + r);
        int sign = diff > limit ? 1 : diff < -limit ? -1 : 0;
        if (sign != 0 && sign == s.surprise) {
            s.p00 = Math.max(s.p00 * 4, 0.0016);
            sign = 0;
        } else if (sign != 0) {
            diff = sign * limit;
        }
        s.surprise = sign;
        double total2 = s.p00 + r;
        double g0 = s.p00 / total2;
        double g1 = s.p01 / total2;
        s.level += g0 * diff;
        s.slope += g1 * diff;
        double p00 = s.p00;
        double p01 = s.p01;
        s.p00 = (1 - g0) * p00;
        s.p01 = (1 - g0) * p01;
        s.p11 = s.p11 - g1 * p01;
        s.observations++;
        believeWhatWasLifted(s, kg, reps, k);
        return s;
    }

    /**
     * A lifted set is a fact, not a guess: the max can not be lower than what this set proves, even for
     * someone with an unusual rep curve. It matters for a beginner, who grows faster than the filter expects.
     */
    private static void believeWhatWasLifted(StrengthState s, double kg, int reps, double k) {
        double missing = Math.log(RepCurve.max(kg, reps, k * PROOF_CURVE)) - s.level;
        if (missing > 0) {
            s.level += missing;
            s.slope += 0.25 * missing;
            s.p00 += missing * missing;
        }
    }
}
