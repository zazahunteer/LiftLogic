package com.liftlogic.app.core.engine;

/**
 * Gives a lift its days of the week: one heavy, one with volume at least 48 hours away from it, and a light
 * one when a third day is there. Strength needs practice more often, not more heavy sets.
 */
final class FocusDays {
    private static final int WEEK = 7;
    /** 48 hours: with a day between them the heavy sets are not done tired. */
    private static final int DAYS_APART = 2;
    /** Two lifts share a day more easily than two heavy lifts. */
    private static final int HEAVY_WEIGHT = 3;

    private FocusDays() {
    }
}
