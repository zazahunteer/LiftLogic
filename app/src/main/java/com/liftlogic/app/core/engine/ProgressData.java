package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/** Every summary, series and session list consumes this same completed-only range. */
public final class ProgressData {
    public static long day(Workout w, ZoneId zone) {
        return w.getDateMillis() > 0 ? Instant.ofEpochMilli(w.getDateMillis()).atZone(zone).toLocalDate().toEpochDay()
                : w.getEpochDay();
    }

    public static List<Workout> completed(List<Workout> all, long from, long to, ZoneId zone) {
        List<Workout> result = new ArrayList<>();
        for (Workout w : all) {
            if (w.isFinished() && day(w, zone) >= from && day(w, zone) <= to) {
                result.add(w);
            }
        }
        return result;
    }

    public static long bucket(long day, boolean weekly, DayOfWeek first) {
        return weekly ? LocalDate.ofEpochDay(day).with(TemporalAdjusters.previousOrSame(first)).toEpochDay() : day;
    }

    public static final class Totals {
        public int workouts, sets;
        public double volume;
    }

    public static SortedMap<Long, Totals> totals(List<Workout> sessions, boolean weekly, DayOfWeek first, ZoneId zone) {
        SortedMap<Long, Totals> out = new TreeMap<>();
        for (Workout w : sessions) {
            long key = bucket(day(w, zone), weekly, first);
            Totals t = out.computeIfAbsent(key, k -> new Totals());
            t.workouts++;
            t.sets += w.workSets().size();
            t.volume += w.volume();
        }
        return out;
    }

    public static SortedMap<Long, Double> strength(List<Workout> sessions, String exercise, boolean weighted,
            boolean weekly, DayOfWeek first, ZoneId zone) {
        SortedMap<Long, Double> out = new TreeMap<>();
        for (Workout w : sessions) {
            for (SetEntry set : w.setsOf(exercise)) {
                // A repetition-only result is not kilograms for a weighted exercise.
                if (set.isSyncConflict() || set.getReps() <= 0 || set.getRir() < 0 || !Double.isFinite(set.getWeight())
                        || (weighted && set.getWeight() <= 0)) {
                    continue;
                }
                double value = weighted ? set.estimatedMax() : set.getReps();
                if (!Double.isFinite(value) || value <= 0) {
                    continue;
                }
                long key = bucket(day(w, zone), weekly, first);
                out.put(key, Math.max(out.getOrDefault(key, 0.0), value));
            }
        }
        return out;
    }
}
