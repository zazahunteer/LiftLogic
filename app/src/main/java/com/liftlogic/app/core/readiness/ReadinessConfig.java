package com.liftlogic.app.core.readiness;

/**
 * Every number of the readiness algorithm, in one place.
 *
 * IMPORTANT: these weights, thresholds and time windows are a starting
 * engineering guess that must be checked on real data. They are NOT
 * scientific constants and NOT clinical limits. When a number changes,
 * {@link #VERSION} must change too, so old snapshots stay explainable.
 */
public final class ReadinessConfig {
    public static final String VERSION = "readiness_v2";

    public static final double W_SLEEP = 0.30;
    public static final double W_AUTONOMIC = 0.25;
    public static final double W_WELLBEING = 0.30;
    public static final double W_LOAD = 0.15;

    public static final int BASELINE_DAYS = 28;
    public static final int BASELINE_MIN_DAYS = 7;
    public static final int BASELINE_WORKING_DAYS = 14;
    public static final int BASELINE_MATURE_DAYS = 21;
    public static final double MATURITY_PRELIMINARY = 0.6;
    public static final double MATURITY_WORKING = 0.85;
    /** MAD times this number estimates the standard deviation of a normal distribution. */
    public static final double MAD_SCALE = 1.4826;
    /** Floors that protect from dividing by an almost zero spread. */
    public static final double HRV_LOG_SIGMA_FLOOR = 0.08;
    public static final double RHR_SIGMA_FLOOR = 3;
    public static final double Z_LIMIT = 3;
    public static final double NORM_SCORE = 75;
    public static final double POINTS_PER_Z = 15;
    public static final double SIGNAL_MIN = 15;
    public static final double SIGNAL_MAX = 90;
    public static final double W_HRV_IN_AUTONOMIC = 0.6;
    public static final double W_RHR_IN_AUTONOMIC = 0.4;

    public static final double HRV_MAX_MS = 400;
    public static final double RHR_MIN = 25;
    public static final double RHR_MAX = 150;
    public static final double SLEEP_MAX_MINUTES = 20 * 60;

    public static final double SLEEP_POINTS_PER_MISSING_HOUR = 30;
    public static final double LAST_NIGHT_SHARE = 0.7;
    public static final int PREVIOUS_NIGHTS = 3;
    public static final double SLEEP_QUALITY_BASE = 0.7;
    public static final double SLEEP_QUALITY_PER_NIGHT = 0.1;
    public static final double SOURCE_DEVICE = 1.0;
    public static final double SOURCE_MANUAL = 0.7;
    public static final long SLEEP_FRESH_MILLIS = 24 * 3600_000L;

    public static final long CHECK_IN_FRESH_MILLIS = 12 * 3600_000L;

    public static final double LOAD_DECAY_HOURS = 36;
    public static final int LOAD_WINDOW_DAYS = 7;
    public static final int LOAD_BASELINE_MIN_DAYS = 14;
    public static final double LOAD_MATURITY_WORKING = 0.8;
    public static final double LOAD_SIGMA_FLOOR = 100;
    public static final double LOAD_MAX = 85;
    public static final double LOAD_MIN = 25;
    /** A session counts as "significant" when it lasted at least this long. */
    public static final double SIGNIFICANT_SESSION_MINUTES = 10;
    public static final double LOG_PARTIAL = 0.7;
    /** For this long an unrated session is a real part of the load, so the load is unknown, not low. */
    public static final long UNRATED_BLOCKS_MILLIS = 72 * 3600_000L;
    /** "Above usual" means this much over the usual load right after a workout, not over a rest day. */
    public static final double LOAD_ABOVE_USUAL_PEAK = 1.25;

    public static final double COVERAGE_TO_SHOW = 0.55;
    public static final double COVERAGE_MEDIUM = 0.70;
    public static final double COVERAGE_HIGH = 0.85;
    public static final double DOMAIN_QUALITY_TO_COUNT = 0.5;
    public static final int DOMAINS_TO_SHOW = 2;
    public static final int SCORE_NORMAL_FROM = 75;
    public static final int SCORE_CHECK_FROM = 55;

    private ReadinessConfig() {
    }
}
