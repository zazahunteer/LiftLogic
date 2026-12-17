package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.BeforeClass;
import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Years of training: 500 workouts with 10 000 sets. The screens ask for these numbers on the main
 * thread, so one answer has to fit into a frame. A phone is several times slower than a computer
 * and the first run is not compiled yet, so the limit here is loose and only stops a slip like
 * a loop inside a loop.
 */
public class LargeHistoryTest {
    private static final int WORKOUTS = 500;
    private static final int SETS_PER_EXERCISE = 4;
    private static final long LIMIT_MS = 60;
    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final long TODAY = LocalDate.of(2026, 12, 25).toEpochDay();
    private static final String[][] DAYS = {
        {"bench_press", "barbell_row", "overhead_press", "pull_up", "push_up"},
        {"squat", "deadlift", "leg_press", "bench_press", "barbell_row"},
    };
    private static List<Workout> history;

    private final Map<String, Double> millis = new TreeMap<>();

    @BeforeClass
    public static void train() {
        history = new ArrayList<>();
        for (int i = 0; i < WORKOUTS; i++) {
            long start = (TODAY - i * 2L) * 86_400_000L + 36_000_000L;
            Workout workout = new Workout();
            workout.setId("w" + i);
            workout.setDateMillis(start);
            workout.setPlanTitle("Day");
            workout.setFinished(true);
            workout.setFinishedAtMillis(start + 3_600_000L);
            int number = 0;
            for (String id : DAYS[i % 2]) {
                for (int set = 0; set < SETS_PER_EXERCISE; set++) {
                    double weight = 40 + (WORKOUTS - i) / 20 * 2.5;
                    workout.getSets().add(new SetEntry(id, weight, 6 + set % 3, 2, start + 120_000L * number++));
                }
            }
            history.add(workout);
        }
    }

    @Test
    public void everyScreenGetsItsNumbersInTime() {
        assertEquals(10_000, history.stream().mapToInt(w -> w.getSets().size()).sum());
        Exercise bench = ExerciseCatalog.byId("bench_press");
        ProgressAnalytics.Range all = ProgressAnalytics.range(ProgressAnalytics.Period.ALL, TODAY, history, ZONE);

        measure("start a workout", () -> new SessionBuilder().build(day(), TestData.fullGym(), new UserProfile(),
                history, null));
        measure("records of a workout", () -> new RecordTracker(history));
        measure("week for Coach", () -> WeeklyStats.build(history, new UserProfile(), TODAY));
        measure("list of exercises", () -> ProgressAnalytics.loggedExercises(history, ZONE));
        for (ProgressAnalytics.Metric metric : ProgressAnalytics.metricsFor(bench)) {
            measure("chart " + metric, () -> ProgressAnalytics.points(
                    ProgressAnalytics.sessions(history, bench, metric, ZONE), metric, all,
                    ProgressAnalytics.granularity(all), DayOfWeek.MONDAY));
        }
        measure("volume of all time", () -> ProgressAnalytics.buckets(history, all,
                ProgressAnalytics.volumeGranularity(all), DayOfWeek.MONDAY, TODAY, ZONE)
                .forEach(ProgressAnalytics.Bucket::tonnage));
        measure("share of a muscle", () -> ProgressAnalytics.contributions(history, MuscleGroup.values()[0]));
        measure("exercise summary", () -> ExerciseSummary.of(history, "bench_press", true, all.from, all.to, ZONE));
        measure("weight check", () -> SetCheck.of(bench, null, 80, history, history.get(0), null, 80));
        measure("month of the calendar", () -> {
            for (long day = TODAY - 41; day <= TODAY; day++) {
                ProgressData.completed(history, day, day, ZONE);
            }
        });
        millis.forEach((what, time) -> assertTrue(what + " took " + time + " ms", time < LIMIT_MS));
    }

    private static DayPlan day() {
        List<PlannedExercise> lines = new ArrayList<>();
        for (String id : DAYS[0]) {
            lines.add(new PlannedExercise(id, SETS_PER_EXERCISE));
        }
        return new DayPlan("Day", lines);
    }

    /** The first run is the one the user feels; the best of the next ones shows the work itself. */
    private void measure(String what, Runnable work) {
        long start = System.nanoTime();
        work.run();
        double first = (System.nanoTime() - start) / 1e6;
        double best = first;
        for (int i = 0; i < 20; i++) {
            start = System.nanoTime();
            work.run();
            best = Math.min(best, (System.nanoTime() - start) / 1e6);
        }
        System.out.printf("%-24s first %7.2f ms, best %7.2f ms%n", what, first, best);
        millis.put(what, best);
    }
}
