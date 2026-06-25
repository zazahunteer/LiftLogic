package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.engine.ProgressAnalytics.ChartPoint;
import com.liftlogic.app.core.engine.ProgressAnalytics.Granularity;
import com.liftlogic.app.core.engine.ProgressAnalytics.Metric;

import java.time.LocalDate;
import java.util.List;

/**
 * A clear fall at the end of a chart. The line under the chart says it first: "more than 11 weeks ago" is
 * true and still misleads when the last workout was much weaker than the one before it.
 */
public final class ChartFall {
    /** A smaller step down is an ordinary day. */
    private static final double CLEAR = .05;

    private ChartFall() {
    }

    /**
     * @param today a week or month of totals that is still running is not lower, it is not finished
     * @return the point before the last one when the last one is clearly lower, or null
     */
    public static ChartPoint from(List<ChartPoint> points, Metric metric, Granularity granularity, long today) {
        if (points.size() < 2) {
            return null;
        }
        ChartPoint last = points.get(points.size() - 1);
        ChartPoint before = points.get(points.size() - 2);
        boolean fell = before.value > 0 && last.value < before.value * (1 - CLEAR);
        return fell && !(isTotal(metric, granularity) && today <= lastDayOf(last.day, granularity)) ? before : null;
    }

    /** True when a point adds up several workouts, so it stands for a time and not for one day. */
    public static boolean isTotal(Metric metric, Granularity granularity) {
        return granularity != Granularity.DAY && (metric == Metric.VOLUME || metric == Metric.SETS);
    }

    private static long lastDayOf(long firstDay, Granularity granularity) {
        LocalDate first = LocalDate.ofEpochDay(firstDay);
        return (granularity == Granularity.MONTH ? first.plusMonths(1) : first.plusWeeks(1)).toEpochDay() - 1;
    }
}
