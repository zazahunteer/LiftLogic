package com.liftlogic.app.core.strength;

/**
 * Every number of the strength model, in one place.
 *
 * Some come from studies and some are our own choice. When a number
 * changes, {@link #VERSION} changes too, and the whole history is counted again with the new one.
 */
public final class StrengthConfig {
    public static final String VERSION = "strength_v1";

    /** False: the new calculation runs next to the old one and changes nothing on the screen. */
    public static final boolean LIVE = false;

    static final double K_BENCH = 30;
    static final double K_GENERAL = 33;
    static final double K_LEG_PRESS = 42;

    static final double DAY_FORM = 0.02;
    static final double LEVEL_DRIFT = 0.007;
    static final double SLOPE_DRIFT = 0.0008;
    static final double SLOPE_PRIOR_SD = 0.004;
    /** Nobody gets stronger by resting: after this many weeks without the lift the growth stops. */
    static final double GROWS_WITHOUT_LIFT_WEEKS = 3;
    static final double K_SPREAD = 0.17;
    static final double SURPRISE = 2.5;
    /** People had 0.95 reps more than they said (Halperin 2022, 95% CI 0.17 to 1.73). */
    static final double REPS_IN_RESERVE_BIAS = 0.95;
    static final double PROOF_CURVE = 1.3;
    static final double CURVE_DOUBT = 0.03;
    static final int MAX_REPS = 12;
    /** How sure the very first result is: with and without an answer about the reps left. */
    static final double START_DOUBT = 0.05;
    static final double START_DOUBT_NO_ANSWER = 0.08;

    static final double GROWTH_BEGINNER = 0.008;
    static final double GROWTH_INTERMEDIATE = 0.0035;
    static final double GROWTH_ADVANCED = 0.002;
    /** Beginners differ from each other more than anybody else, so the first weeks may correct them faster. */
    static final double GROWTH_DOUBT_BEGINNER = 0.007;

    static final double SLEEP_PER_HOUR = -0.007;
    static final double HRV_PER_Z = -0.005;
    static final double PULSE_PER_Z = -0.005;
    static final double FATIGUE = -0.01;
    static final double MAX_SLEEP_HOURS = 4;
    static final double WATCH_LIMIT = -0.035;
    static final double TOTAL_LIMIT = -0.05;
    static final double SLEEP_PRIOR_WEIGHT = 25;

    /** The reserve a set should have when the plan does not say. */
    public static final int DEFAULT_RIR = 2;
    /** Every next set is a little harder than the one before. */
    static final double SET_FATIGUE = 0.0075;
    /** The lighter sets come after one heavy set and start a little tired. */
    static final double AFTER_TOP_SET = 0.98;
    /** After an easy week the reserve was bigger than planned: about 10 percent of weight is 4 reps. */
    static final int EASY_DAY_EXTRA_RESERVE = 4;
    /** A target may be this much above the best weight of the last weeks, or one step of the plates. */
    static final double CAP_ABOVE_BEST = 1.05;
    static final int CAP_DAYS = 56;
    static final int BREAK_DAYS = 21;
    static final double AFTER_BREAK = 0.9;
    /** After this many workouts without an answer one set is done until one rep is left. */
    static final int WORKOUTS_WITHOUT_ANSWER = 3;
    static final int OPEN_SET_MIN_REPS = 3;
    static final int OPEN_SET_RESERVE = 1;
    /** The first set must differ from the plan by this many reps before another weight is offered. */
    static final double SURPRISE_REPS = 2;

    static final double FIRST_ATTEMPT = 0.9;
    static final double SECOND_ATTEMPT = 0.965;
    /** A goal a little above the estimate may be tried, a goal far above it may not. */
    static final double TEST_ABOVE_MAX = 1.02;

    static final double PAUSED_SHARE = 0.93;

    static final int STANDSTILL_DAYS = 28;
    static final int STANDSTILL_WORKOUTS = 6;
    /**
     * How much of the doubt is added to the growth before it is called zero. Four weeks can not tell 0 from
     * 0.3 percent a week, so a higher number hides real standstills and a lower one blames people who grow.
     */
    static final double STANDSTILL_DOUBTS = 0.5;

    /** The doubt that has to be added before a lift is called weaker, not only standing. */
    static final double FALLING_DOUBTS = 1;
    /** Body weight that goes down faster than this a week takes strength with it. */
    static final double FAST_WEIGHT_LOSS = -0.007;
    /** Fewer sets than this a week are too few to see growth, also when the strength still goes up. */
    public static final int FEW_SETS = 4;
    /** Above this many sets a week more of them give little. */
    public static final int MANY_SETS = 18;
    public static final int EXTRA_SETS = 2;
    /** Part of the sets that is left out for one week. */
    static final double REST_WEEK_CUT = 1 / 3.0;
    /** A night this much shorter than usual, on average, is named as a possible reason. */
    static final double SHORT_SLEEP_HOURS = 0.75;
    static final double ENOUGH_WORKOUTS = 0.75;
    static final int FORECAST_WEEKS = 104;

    private StrengthConfig() {
    }
}
