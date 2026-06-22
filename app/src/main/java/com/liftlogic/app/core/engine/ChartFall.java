package com.liftlogic.app.core.engine;

/**
 * A clear fall at the end of a chart. The line under the chart says it first: "more than 11 weeks ago" is
 * true and still misleads when the last workout was much weaker than the one before it.
 */
public final class ChartFall {
    /** A smaller step down is an ordinary day. */
    private static final double CLEAR = .05;

    private ChartFall() {
    }
}
