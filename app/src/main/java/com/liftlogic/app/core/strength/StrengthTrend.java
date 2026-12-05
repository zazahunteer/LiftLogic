package com.liftlogic.app.core.strength;

/** Is a lift growing or standing still? The answer comes from the estimate, not from one weight on the bar. */
public enum StrengthTrend {
    NOT_ENOUGH_DATA,
    GROWING,
    UNCLEAR,
    STANDING,
    /** Weaker than before, even with all the doubt on the side of the lift. */
    FALLING;

    /**
     * @param growth a week as a share
     * @param doubt  one standard deviation of it
     * @param lately the change of the estimate in the last four weeks, or null
     */
    static StrengthTrend judge(double growth, double doubt, Double lately) {
        if (growth + StrengthConfig.FALLING_DOUBTS * doubt <= 0) {
            return FALLING;
        }
        if (growth + StrengthConfig.STANDSTILL_DOUBTS * doubt <= 0) {
            return STANDING;
        }
        // Nobody is told that a lift grows while its estimate is lower than four weeks ago.
        return growth > 0 && (lately == null || lately > 0) ? GROWING : UNCLEAR;
    }

    /** True for a lift that does not grow any more. */
    public boolean isStuck() {
        return this == STANDING || this == FALLING;
    }
}
