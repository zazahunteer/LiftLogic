package com.liftlogic.app.core.strength;

/** An honest answer to "will I bench X by this date": a range and a chance, never a promise. */
public final class GoalForecast {

    public final double low;
    public final double expected;
    public final double high;
    /** 0 to 1. */
    public final double chance;

    private GoalForecast(double low, double expected, double high, double chance) {
        this.low = low;
        this.expected = expected;
        this.high = high;
        this.chance = chance;
    }

    /**
     * A fast month does not last: the present growth slides to the usual growth of this level.
     *
     * @param usualWeeklyGrowth the start value for the experience of the user
     */
    public static GoalForecast of(StrengthState state, double usualWeeklyGrowth, double goalKg, double weeks) {
        double fade = 13;
        double growth = usualWeeklyGrowth * weeks
                + (state.slope - usualWeeklyGrowth) * fade * (1 - Math.exp(-weeks / fade));
        double middle = state.level + growth;
        double slopeSd = Math.max(0.0015, Math.sqrt(state.p11));
        double sd = Math.sqrt(state.uncertainty() * state.uncertainty()
                + Math.pow(slopeSd * fade * (1 - Math.exp(-weeks / fade)), 2) + Math.pow(0.0015 * weeks, 2));
        double chance = 1 - normal((Math.log(goalKg) - middle) / sd);
        return new GoalForecast(Math.exp(middle - 1.28 * sd), Math.exp(middle), Math.exp(middle + 1.28 * sd), chance);
    }

    /**
     * In how many weeks the chance is about even, or -1 when it is not within two years: then a nearer goal
     * says more than a date.
     */
    public static int weeksToEvenChance(StrengthState state, double usualWeeklyGrowth, double goalKg) {
        for (int weeks = 0; weeks <= StrengthConfig.FORECAST_WEEKS; weeks++) {
            if (of(state, usualWeeklyGrowth, goalKg, weeks).chance >= 0.5) {
                return weeks;
            }
        }
        return -1;
    }

    private static double normal(double z) {
        double t = 1 / (1 + 0.2316419 * Math.abs(z));
        double d = 0.3989423 * Math.exp(-z * z / 2);
        double p = d * t * (0.3193815 + t * (-0.3565638 + t * (1.781478 + t * (-1.821256 + t * 1.330274))));
        return z > 0 ? 1 - p : p;
    }
}
