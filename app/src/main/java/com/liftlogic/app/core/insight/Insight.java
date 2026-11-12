package com.liftlogic.app.core.insight;

/**
 * One dated observation with its evidence and an optional next step.
 *
 * It carries the facts only (numbers, dates, coverage, source and the rule
 * that fired); the screens turn them into words. "Why am I seeing this?"
 * shows exactly these fields.
 */
public final class Insight {

    public enum Topic { BODY_WEIGHT, SLEEP, RECOVERY, FOOD, TRAINING }

    public enum Kind {
        /** The mean body weight of this week against last week. */
        WEIGHT_WEEK_CHANGE,
        /** Last night against the user's usual sleep. */
        SLEEP_VS_USUAL,
        /** Several short nights in a row (relative to the user's own usual sleep). */
        SHORT_NIGHTS,
        /** The user reports low energy although the device shows a usual night. */
        LOW_ENERGY_USUAL_SLEEP,
        /** The weekly average of a nutrient over complete days against the user's saved target. */
        FOOD_AVERAGE_VS_TARGET,
        /** Food was logged, but too few days are marked complete for a weekly average. */
        FOOD_NEEDS_COMPLETE_DAYS
    }

    /** What the one button of the insight opens. Nothing is ever changed without the user. */
    public enum Action { NONE, OPEN_BODY, OPEN_FOOD, OPEN_CHECK_IN }

    /** The rule that fired, named for "Why am I seeing this?". */
    public enum Rule {
        WEEKLY_MEANS_3_OF_7,
        MEDIAN_7_OF_28,
        SHORT_NIGHTS_3,
        SELF_REPORT_FIRST,
        COMPLETE_DAYS_4_OF_7,
        NEEDS_COMPLETE_DAYS
    }

    public final Kind kind;
    public final Topic topic;
    public final Rule rule;
    public final Action action;
    /** The period the evidence covers. */
    public final long fromDay;
    public final long toDay;
    /** Days with usable data in the period, and the length of the period. */
    public final int coverageDays;
    public final int periodDays;
    /** "manual", a package name, or "mixed". */
    public final String source;
    /** The main value (for example this week's mean), the value it is compared with, and the unit. */
    public final Double value;
    public final Double reference;
    public final String unit;
    /** A second number when the rule has one (for example the earlier week's coverage). */
    public final int secondaryCoverage;
    /** 0..1: how complete and fresh the evidence is. */
    public final double quality;
    /** Filled by the engine. */
    double score;

    public Insight(Kind kind, Topic topic, Rule rule, Action action, long fromDay, long toDay, int coverageDays,
                   int periodDays, String source, Double value, Double reference, String unit,
                   int secondaryCoverage, double quality) {
        this.kind = kind;
        this.topic = topic;
        this.rule = rule;
        this.action = action;
        this.fromDay = fromDay;
        this.toDay = toDay;
        this.coverageDays = coverageDays;
        this.periodDays = periodDays;
        this.source = source;
        this.value = value;
        this.reference = reference;
        this.unit = unit;
        this.secondaryCoverage = secondaryCoverage;
        this.quality = quality;
    }

    /** The same prompt keeps one id across days, so its suppression holds. */
    public String id() {
        return kind.name();
    }

    public double score() {
        return score;
    }

    public Double change() {
        return value == null || reference == null ? null : value - reference;
    }
}
