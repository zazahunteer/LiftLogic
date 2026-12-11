package com.liftlogic.app.core.strength;

import java.util.List;

/** Is a lift growing or standing still? The answer comes from the estimate, not from one weight on the bar. */
public enum StrengthTrend {
    NOT_ENOUGH_DATA,
    GROWING,
    UNCLEAR,
    STANDING,
    /** Weaker than before, even with all the doubt on the side of the lift. */
    FALLING;

    /** The answer for the day the line was counted for. */
    public static StrengthTrend of(LiftTimeline line) {
        long today = line.day();
        List<LiftTimeline.Point> points = line.points();
        int lately = 0;
        for (LiftTimeline.Point point : points) {
            lately += today - point.day < StrengthConfig.STANDSTILL_DAYS ? 1 : 0;
        }
        boolean longEnough = !points.isEmpty() && today - points.get(0).day >= StrengthConfig.STANDSTILL_DAYS;
        if (!longEnough || lately < StrengthConfig.STANDSTILL_WORKOUTS) {
            return NOT_ENOUGH_DATA;
        }
        StrengthState now = line.last().state;
        return judge(now.weeklyGrowth(), now.growthDoubt(), line.change(StrengthConfig.STANDSTILL_DAYS));
    }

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
