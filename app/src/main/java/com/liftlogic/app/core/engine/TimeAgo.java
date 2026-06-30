package com.liftlogic.app.core.engine;

/** How long ago a day was, in the unit a person would use: "9 days", "12 weeks", "5 months". */
public final class TimeAgo {
    private static final int DAYS_UNTIL = 14;
    private static final int WEEKS_UNTIL = 92;
    private static final int MONTHS_UNTIL = 730;
    private static final double DAYS_IN_MONTH = 365.25 / 12;

    public enum Unit { DAYS, WEEKS, MONTHS, YEARS }

    public final Unit unit;
    public final int count;

    private TimeAgo(Unit unit, double count) {
        this.unit = unit;
        this.count = (int) Math.round(count);
    }

    /** @param days whole days, 1 or more */
    public static TimeAgo of(long days) {
        if (days < DAYS_UNTIL) {
            return new TimeAgo(Unit.DAYS, days);
        }
        if (days < WEEKS_UNTIL) {
            return new TimeAgo(Unit.WEEKS, days / 7.0);
        }
        return days < MONTHS_UNTIL ? new TimeAgo(Unit.MONTHS, days / DAYS_IN_MONTH)
                : new TimeAgo(Unit.YEARS, days / 365.25);
    }
}
