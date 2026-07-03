package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.liftlogic.app.core.engine.ProgressAnalytics.ChartPoint;
import com.liftlogic.app.core.engine.ProgressAnalytics.Granularity;
import com.liftlogic.app.core.engine.ProgressAnalytics.Metric;
import com.liftlogic.app.core.engine.ProgressAnalytics.Range;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The line under a chart: a clear fall at the end is said before the way since the start. */
public class ChartFallTest {
    private static final Exercise BENCH = ExerciseCatalog.byId("bench_press");
    private static final long MONDAY = LocalDate.of(2026, 12, 21).toEpochDay();

    /** @param weights one set of five in every workout, a week between them, the last one on {@link #MONDAY} */
    private static List<ChartPoint> points(Metric metric, Granularity granularity, double... weights) {
        List<Workout> log = new ArrayList<>();
        for (int i = 0; i < weights.length; i++) {
            long day = MONDAY - 7L * (weights.length - 1 - i);
            Workout workout = new Workout();
            workout.setId("w" + i);
            workout.setEpochDay(day);
            workout.setDateMillis(LocalDate.ofEpochDay(day).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli());
            workout.setFinished(true);
            workout.setSets(new ArrayList<>(Collections.singletonList(new SetEntry("bench_press", weights[i], 5, 0, 1))));
            log.add(workout);
        }
        return ProgressAnalytics.points(ProgressAnalytics.sessions(log, BENCH, metric, ZoneOffset.UTC), metric,
                new Range(MONDAY - 90, MONDAY), granularity, DayOfWeek.MONDAY);
    }

    private static ChartPoint fall(Metric metric, double... weights) {
        return ChartFall.from(points(metric, Granularity.DAY, weights), metric, Granularity.DAY, MONDAY);
    }

    @Test
    public void aClearFallNamesTheWorkoutBeforeIt() {
        // The chart of the screenshot: more than at the start, and much less than a week ago.
        for (Metric metric : new Metric[]{Metric.ESTIMATED_MAX, Metric.TOP_WEIGHT, Metric.VOLUME}) {
            assertEquals(metric.name(), MONDAY - 7, fall(metric, 70, 97.5, 72.5).day);
        }
    }

    @Test
    public void growthAndAnOrdinaryDayStayAsTheyWere() {
        assertNull(fall(Metric.TOP_WEIGHT, 70, 80, 90));
        assertNull("exactly five percent is not more than five", fall(Metric.TOP_WEIGHT, 70, 100, 95));
        assertEquals(MONDAY - 7, fall(Metric.TOP_WEIGHT, 70, 100, 94.5).day);
        assertNull("the fall was earlier", fall(Metric.TOP_WEIGHT, 100, 70, 72.5));
        assertNull("one workout", fall(Metric.TOP_WEIGHT, 70));
    }

    @Test
    public void aWeekThatIsStillRunningIsNotAFall() {
        List<ChartPoint> weeks = points(Metric.VOLUME, Granularity.WEEK, 100, 50);
        assertNull(ChartFall.from(weeks, Metric.VOLUME, Granularity.WEEK, MONDAY + 6));
        assertEquals(MONDAY - 7, ChartFall.from(weeks, Metric.VOLUME, Granularity.WEEK, MONDAY + 7).day);
        List<ChartPoint> best = points(Metric.TOP_WEIGHT, Granularity.WEEK, 100, 50);
        assertEquals("the best of a week is one workout", MONDAY - 7,
                ChartFall.from(best, Metric.TOP_WEIGHT, Granularity.WEEK, MONDAY).day);
    }
}
