package com.liftlogic.app.core.insight;

/**
 * Every number the personal rules use, in one place, so the "How this is
 * calculated" text, the tests and the code can never disagree.
 *
 * These are display rules of a careful first version, not clinical cut-offs.
 * They decide when the app has enough of the user's own history to say
 * something, never what is healthy.
 */
public final class InsightRules {

    /** Body-weight trend: the mean of daily representatives over 7 calendar days ... */
    public static final int WEIGHT_WINDOW_DAYS = 7;
    /** ... and only with at least this many distinct measured days in the window. */
    public static final int WEIGHT_MIN_DAYS_PER_WINDOW = 3;

    /** A "usual" value of sleep or a resting metric looks this far back, without the day being assessed ... */
    public static final int BASELINE_LOOKBACK_DAYS = 28;
    /** ... and needs at least this many comparable days from one source and method. */
    public static final int BASELINE_MIN_DAYS = 7;

    /** A weekly food average for one nutrient needs this many confirmed complete days with that field. */
    public static final int FOOD_MIN_COMPLETE_DAYS = 4;
    public static final int FOOD_WINDOW_DAYS = 7;

    /** A suggestion the user ignored comes back the next day at the earliest. */
    public static final int SNOOZE_IGNORED_DAYS = 1;
    /** A suggestion the user dismissed comes back after a week at the earliest. */
    public static final int SNOOZE_DISMISSED_DAYS = 7;
    /** Today shows at most this many insights. */
    public static final int TODAY_MAX_INSIGHTS = 1;

    /** Two lift sessions are "comparable" with the same exercise variant and rep basis; this many are needed. */
    public static final int LIFT_MIN_COMPARABLE_SESSIONS = 2;
    /** Short nights: shorter than this share of the user's own usual sleep. */
    public static final double SHORT_NIGHT_SHARE = 0.85;

    private InsightRules() {
    }
}
