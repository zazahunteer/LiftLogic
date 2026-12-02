package com.liftlogic.app.core.strength;

/**
 * How much today differs from a usual day, from watch data and the check-in.
 * It can only make the day easier, never heavier, and only by a few percent.
 * The first work set of the day always has the last word.
 */
public final class DayForm {

    /** Start value: 0.7 percent weaker for every hour of sleep below the person's usual night. */
    public static final double SLEEP_PER_HOUR = StrengthConfig.SLEEP_PER_HOUR;
    /** Product choices with weak evidence, kept small on purpose. */
    public static final double HRV_PER_Z = StrengthConfig.HRV_PER_Z;
    public static final double PULSE_PER_Z = StrengthConfig.PULSE_PER_Z;
    static final double FATIGUE = StrengthConfig.FATIGUE;
    static final double MAX_SLEEP_HOURS = StrengthConfig.MAX_SLEEP_HOURS;
    static final double WATCH_LIMIT = StrengthConfig.WATCH_LIMIT;
    static final double TOTAL_LIMIT = StrengthConfig.TOTAL_LIMIT;
    /** How many "hour squared" of own data weigh as much as the start value. */
    static final double PRIOR_WEIGHT = StrengthConfig.SLEEP_PRIOR_WEIGHT;

    private DayForm() {
    }

    /** Unknown values are null and change nothing. Returns a multiplier from 0.95 to 1. */
    public static double multiplier(Double hoursBelowUsual, Double hrvZ, Double pulseZ, Integer fatigue1to5,
                                    double sleepPerHour) {
        double watch = 0;
        if (hoursBelowUsual != null && hoursBelowUsual > 0) {
            watch += Math.min(0, sleepPerHour) * Math.min(MAX_SLEEP_HOURS, hoursBelowUsual);
        }
        if (hrvZ != null && hrvZ < -1) {
            watch += HRV_PER_Z * Math.min(2, -1 - hrvZ);
        }
        if (pulseZ != null && pulseZ > 1) {
            watch += PULSE_PER_Z * Math.min(2, pulseZ - 1);
        }
        double all = Math.max(WATCH_LIMIT, watch);
        if (fatigue1to5 != null && fatigue1to5 >= 4) {
            all += FATIGUE * (fatigue1to5 - 3);
        }
        return 1 + Math.max(TOTAL_LIMIT, all);
    }

    /**
     * The person's own effect of short sleep, pulled towards the start value while there is little data.
     *
     * @param hours    hours below the usual night, one value per workout, 0 for a normal night
     * @param residual log(result of the day / expected result), the expectation made without sleep
     */
    public static double learnSleepEffect(double[] hours, double[] residual) {
        double xy = PRIOR_WEIGHT * SLEEP_PER_HOUR;
        double xx = PRIOR_WEIGHT;
        for (int i = 0; i < hours.length; i++) {
            double x = Math.min(MAX_SLEEP_HOURS, Math.max(0, hours[i]));
            xy += x * residual[i];
            xx += x * x;
        }
        return Math.max(-0.02, Math.min(0, xy / xx));
    }
}
