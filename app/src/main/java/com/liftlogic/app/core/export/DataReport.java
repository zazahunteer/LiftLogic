package com.liftlogic.app.core.export;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The training history in a few numbers. The same history always gives the same numbers, so a report from
 * before a change of the app and one from after it show whether anything was lost.
 */
public final class DataReport {
    public final int workouts;
    public final int finishedWorkouts;
    public final int sets;
    /** The sum of weight and reps of every set, warm-ups included, in kilograms. */
    public final String totalWeight;
    /** The first and the last day with a workout, or null without workouts. */
    public final String firstDay;
    public final String lastDay;
    /** Exercise id to the heaviest saved weight in kilograms. */
    public final Map<String, Double> heaviest = new TreeMap<>();
    /** Exercise id to the number of its sets. */
    public final Map<String, Integer> setsByExercise = new TreeMap<>();

    private DataReport(List<Workout> all) {
        int finished = 0;
        int count = 0;
        // Exact numbers: a sum of doubles would depend on the order of the workouts.
        BigDecimal total = BigDecimal.ZERO;
        long first = Long.MAX_VALUE;
        long last = Long.MIN_VALUE;
        for (Workout workout : all) {
            finished += workout.isFinished() ? 1 : 0;
            first = Math.min(first, workout.getEpochDay());
            last = Math.max(last, workout.getEpochDay());
            for (SetEntry set : workout.getSets()) {
                count++;
                total = total.add(BigDecimal.valueOf(set.getWeight()).multiply(BigDecimal.valueOf(set.getReps())));
                String id = String.valueOf(set.getExerciseId());
                heaviest.merge(id, set.getWeight(), Math::max);
                setsByExercise.merge(id, 1, Integer::sum);
            }
        }
        workouts = all.size();
        finishedWorkouts = finished;
        sets = count;
        totalWeight = total.signum() == 0 ? "0" : total.stripTrailingZeros().toPlainString();
        firstDay = all.isEmpty() ? null : LocalDate.ofEpochDay(first).toString();
        lastDay = all.isEmpty() ? null : LocalDate.ofEpochDay(last).toString();
    }

    /** @param workouts every saved workout, also the ones that are not finished */
    public static DataReport of(List<Workout> workouts) {
        return new DataReport(workouts);
    }

    /** Two reports with the same text describe the same history. */
    @Override
    public String toString() {
        return "workouts " + workouts + " (finished " + finishedWorkouts + "), sets " + sets
                + ", weight x reps " + totalWeight + " kg, from " + firstDay + " to " + lastDay
                + "\nheaviest " + heaviest + "\nsets " + setsByExercise;
    }
}
