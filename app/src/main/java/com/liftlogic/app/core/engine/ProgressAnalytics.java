package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * The single source of the numbers on the Progress screens. Everything is
 * calculated again from the saved, finished workouts, so an edit, a deletion
 * or a repeated sync can never leave an old total behind.
 *
 * The rules:
 * - A working set is every set that is not a warm-up. Old sets without a type
 *   count as working sets, the policy the app always had.
 * - Tonnage is weight x reps of the sets that have a real load. A set without
 *   one (bodyweight, zero weight, an unresolved sync conflict) still counts as
 *   a set, and the tonnage is then marked as partial.
 * - All weights stay in kilograms here. Pounds exist only on the screen.
 */
public final class ProgressAnalytics {
    /** What a chart of one exercise can show. */
    public enum Metric { ESTIMATED_MAX, TOP_WEIGHT, VOLUME, BEST_REPS, SETS }

    /** The period selector. ALL starts at the first finished workout. */
    public enum Period {
        W4(28), W12(84), Y1(365), ALL(0);

        public final int days;

        Period(int days) {
            this.days = days;
        }
    }

    /** How many days one point or bar of a chart covers. */
    public enum Granularity { DAY, WEEK, MONTH }

    private static final int DAILY_UP_TO_DAYS = 120;
    private static final int WEEKLY_UP_TO_DAYS = 550;
    private static final int MAX_GAP_DAILY = 42;
    private static final int MAX_GAP_WEEKLY = 63;
    private static final int MAX_GAP_MONTHLY = 120;

    private ProgressAnalytics() {
    }

    /** A range of local days, both ends included. */
    public static final class Range {
        public final long from;
        public final long to;

        public Range(long from, long to) {
            this.from = from;
            this.to = to;
        }

        public boolean contains(long day) {
            return day >= from && day <= to;
        }
    }

    /** 4W is the last 28 local days with today. ALL starts at the first finished workout. */
    public static Range range(Period period, long today, List<Workout> all, ZoneId zone) {
        if (period != Period.ALL) {
            return new Range(today - period.days + 1, today);
        }
        long first = today;
        for (Workout workout : all) {
            if (workout.isFinished()) {
                first = Math.min(first, ProgressData.day(workout, zone));
            }
        }
        return new Range(first, today);
    }

    /** Longer ranges use larger steps, so a chart never gets crowded. */
    public static Granularity granularity(Range range) {
        long span = range.to - range.from + 1;
        if (span <= DAILY_UP_TO_DAYS) {
            return Granularity.DAY;
        }
        return span <= WEEKLY_UP_TO_DAYS ? Granularity.WEEK : Granularity.MONTH;
    }

    /** Volume bars are weekly, and monthly for a year or more. */
    public static Granularity volumeGranularity(Range range) {
        return range.to - range.from + 1 <= DAILY_UP_TO_DAYS ? Granularity.WEEK : Granularity.MONTH;
    }

    /** True when the set has a real external load that can go into tonnage. */
    public static boolean hasCountableLoad(SetEntry set) {
        return set.countsAsWork() && !set.isSyncConflict() && set.getReps() > 0
                && Double.isFinite(set.getWeight()) && set.getWeight() > 0;
    }

    /** True when the existing estimate may be used: a real load, reps and a valid effort value. */
    public static boolean canEstimateMax(SetEntry set) {
        return hasCountableLoad(set) && set.getRir() >= 0 && Double.isFinite(set.estimatedMax())
                && set.estimatedMax() > 0;
    }

    /** A bodyweight result is compared only with other sets without added weight. */
    private static boolean isPlainBodyweight(SetEntry set) {
        return set.countsAsWork() && !set.isSyncConflict() && set.getReps() > 0 && set.getWeight() == 0;
    }

    /** The metrics that are valid for this kind of exercise. */
    public static List<Metric> metricsFor(Exercise exercise) {
        List<Metric> metrics = new ArrayList<>();
        if (exercise.isWeighted()) {
            Collections.addAll(metrics, Metric.ESTIMATED_MAX, Metric.TOP_WEIGHT, Metric.VOLUME);
        } else {
            Collections.addAll(metrics, Metric.BEST_REPS, Metric.SETS);
        }
        return metrics;
    }

    /** Sets and tonnage of some workouts, with how much of it has a known load. */
    public static final class Tonnage {
        public int sets;
        public int countedSets;
        public int unknownTypeSets;
        public double kilograms;

        public int uncountedSets() {
            return sets - countedSets;
        }

        /** True when at least one working set has no load that could be counted. */
        public boolean isPartial() {
            return countedSets < sets;
        }
    }

    public static Tonnage tonnage(Iterable<Workout> sessions) {
        return tonnage(sessions, null);
    }

    /** @param exerciseId only this exercise, or null for all of them */
    public static Tonnage tonnage(Iterable<Workout> sessions, String exerciseId) {
        Tonnage result = new Tonnage();
        for (Workout workout : sessions) {
            for (SetEntry set : workout.workSets()) {
                if (exerciseId != null && !exerciseId.equals(set.getExerciseId())) {
                    continue;
                }
                result.sets++;
                if (!set.hasRecordedType()) {
                    result.unknownTypeSets++;
                }
                if (hasCountableLoad(set)) {
                    result.countedSets++;
                    result.kilograms += set.getWeight() * set.getReps();
                }
            }
        }
        return result;
    }

    /** The result of one finished workout for one exercise and one metric. */
    public static final class SessionResult {
        public final Workout workout;
        public final long day;
        public final double value;
        /** The set that gave the value. Null for totals (volume and set count). */
        public final SetEntry set;
        public final boolean partial;

        SessionResult(Workout workout, long day, double value, SetEntry set, boolean partial) {
            this.workout = workout;
            this.day = day;
            this.value = value;
            this.set = set;
            this.partial = partial;
        }
    }

    /**
     * One result per workout, oldest first. Workouts with no valid value are left out.
     * Give the whole history: the estimated max uses reps left only when every set has them.
     */
    public static List<SessionResult> sessions(List<Workout> completed, Exercise exercise,
                                               Metric metric, ZoneId zone) {
        List<SessionResult> results = new ArrayList<>();
        ToDoubleFunction<SetEntry> value = valueOf(metric, ExerciseHistory.effortKnown(exercise.getId(), completed));
        for (Workout workout : completed) {
            if (!workout.isFinished()) {
                continue;
            }
            SessionResult result = resultOf(workout, exercise, metric, value, ProgressData.day(workout, zone));
            if (result != null) {
                results.add(result);
            }
        }
        results.sort(Comparator.<SessionResult>comparingLong(result -> result.day)
                .thenComparingLong(result -> result.workout.getDateMillis()));
        return results;
    }

    private static SessionResult resultOf(Workout workout, Exercise exercise, Metric metric,
                                          ToDoubleFunction<SetEntry> value, long day) {
        List<SetEntry> sets = workout.setsOf(exercise.getId());
        if (sets.isEmpty()) {
            return null;
        }
        switch (metric) {
            case SETS:
                return new SessionResult(workout, day, sets.size(), null, false);
            case VOLUME:
                Tonnage tonnage = tonnage(Collections.singletonList(workout), exercise.getId());
                return tonnage.countedSets == 0 ? null
                        : new SessionResult(workout, day, tonnage.kilograms, null, tonnage.isPartial());
            default:
                SetEntry best = bestSet(sets, metric, value);
                return best == null ? null
                        : new SessionResult(workout, day, value.applyAsDouble(best), best, false);
        }
    }

    private static SetEntry bestSet(List<SetEntry> sets, Metric metric, ToDoubleFunction<SetEntry> value) {
        SetEntry best = null;
        for (SetEntry set : sets) {
            boolean valid = metric == Metric.ESTIMATED_MAX ? canEstimateMax(set)
                    : metric == Metric.TOP_WEIGHT ? hasCountableLoad(set) : isPlainBodyweight(set);
            if (valid && (best == null || isBetter(set, best, value))) {
                best = set;
            }
        }
        return best;
    }

    /** On equal values the set with more weight, then more reps, represents the session. */
    private static boolean isBetter(SetEntry set, SetEntry best, ToDoubleFunction<SetEntry> value) {
        int byValue = Double.compare(value.applyAsDouble(set), value.applyAsDouble(best));
        if (byValue != 0) {
            return byValue > 0;
        }
        int byWeight = Double.compare(set.getWeight(), best.getWeight());
        return byWeight != 0 ? byWeight > 0 : set.getReps() > best.getReps();
    }

    private static ToDoubleFunction<SetEntry> valueOf(Metric metric, boolean effortKnown) {
        switch (metric) {
            case ESTIMATED_MAX:
                return effortKnown ? SetEntry::estimatedMax : SetEntry::scoreByReps;
            case TOP_WEIGHT:
                return SetEntry::getWeight;
            default:
                return SetEntry::getReps;
        }
    }

    /** One point of a line chart. It may stand for several workouts of the same period. */
    public static final class ChartPoint {
        public final long day;
        public final long lastDay;
        public final double value;
        public final List<SessionResult> sessions;
        /** The workout that gave the value of the point. */
        public final SessionResult source;
        /** False after a long pause: the line must not suggest measurements in between. */
        public final boolean connected;

        ChartPoint(long day, long lastDay, double value, List<SessionResult> sessions,
                   SessionResult source, boolean connected) {
            this.day = day;
            this.lastDay = lastDay;
            this.value = value;
            this.sessions = sessions;
            this.source = source;
            this.connected = connected;
        }
    }

    /** Groups the results by day, week or month. Totals are added, best values stay the best. */
    public static List<ChartPoint> points(List<SessionResult> results, Metric metric, Range range,
                                          Granularity granularity, DayOfWeek firstDay) {
        Map<Long, List<SessionResult>> groups = new LinkedHashMap<>();
        for (SessionResult result : results) {
            if (range.contains(result.day)) {
                long key = bucketStart(result.day, granularity, firstDay);
                if (!groups.containsKey(key)) {
                    groups.put(key, new ArrayList<SessionResult>());
                }
                groups.get(key).add(result);
            }
        }
        boolean additive = metric == Metric.VOLUME || metric == Metric.SETS;
        long maxGap = granularity == Granularity.DAY ? MAX_GAP_DAILY
                : granularity == Granularity.WEEK ? MAX_GAP_WEEKLY : MAX_GAP_MONTHLY;
        List<ChartPoint> points = new ArrayList<>();
        Long previous = null;
        for (Map.Entry<Long, List<SessionResult>> group : groups.entrySet()) {
            double value = 0;
            SessionResult source = null;
            for (SessionResult result : group.getValue()) {
                value = additive ? value + result.value : Math.max(value, result.value);
                if (source == null || result.value > source.value) {
                    source = result;
                }
            }
            long end = group.getValue().get(group.getValue().size() - 1).day;
            boolean connected = previous != null && group.getKey() - previous <= maxGap;
            points.add(new ChartPoint(group.getKey(), end, value, group.getValue(), source, connected));
            previous = group.getKey();
        }
        return points;
    }

    private static long bucketStart(long day, Granularity granularity, DayOfWeek firstDay) {
        LocalDate date = LocalDate.ofEpochDay(day);
        switch (granularity) {
            case WEEK:
                return date.with(TemporalAdjusters.previousOrSame(firstDay)).toEpochDay();
            case MONTH:
                return date.withDayOfMonth(1).toEpochDay();
            default:
                return day;
        }
    }

    /** The best result of the list, or null when it is empty. On a tie the earliest one stays. */
    public static SessionResult best(List<SessionResult> oldestFirst) {
        SessionResult best = null;
        for (SessionResult result : oldestFirst) {
            if (best == null || result.value > best.value) {
                best = result;
            }
        }
        return best;
    }

    /**
     * The workouts that beat every earlier result of the exercise.
     * The first result is only a baseline, so it is never a record.
     */
    public static Set<String> recordWorkoutIds(List<SessionResult> oldestFirst) {
        Set<String> ids = new HashSet<>();
        Double best = null;
        for (SessionResult result : oldestFirst) {
            if (best != null && result.value > best) {
                ids.add(result.workout.getId());
            }
            best = best == null ? result.value : Math.max(best, result.value);
        }
        return ids;
    }

    /** The newest result minus the one before it, or null with fewer than two results. */
    public static Double changeFromPrevious(List<SessionResult> oldestFirst) {
        int count = oldestFirst.size();
        return count < 2 ? null : oldestFirst.get(count - 1).value - oldestFirst.get(count - 2).value;
    }

    /** The comparable result just before this workout, or null. */
    public static SessionResult previousOf(List<SessionResult> oldestFirst, Workout workout) {
        for (int i = 1; i < oldestFirst.size(); i++) {
            if (oldestFirst.get(i).workout.getId().equals(workout.getId())) {
                return oldestFirst.get(i - 1);
            }
        }
        return null;
    }

    /** One bar of the volume chart. A period with no workouts is a confirmed zero. */
    public static final class Bucket {
        public final long from;
        public final long to;
        /** True while the week or month is still running. */
        public final boolean toDate;
        public final List<Workout> workouts = new ArrayList<>();

        Bucket(long from, long to, boolean toDate) {
            this.from = from;
            this.to = to;
            this.toDate = toDate;
        }

        public Tonnage tonnage() {
            return ProgressAnalytics.tonnage(workouts);
        }
    }

    /** The bars of a range, oldest first. The first and the last are cut to the range. */
    public static List<Bucket> buckets(List<Workout> all, Range range, Granularity granularity,
                                       DayOfWeek firstDay, long today, ZoneId zone) {
        List<Bucket> buckets = new ArrayList<>();
        long start = bucketStart(range.from, granularity, firstDay);
        while (start <= range.to) {
            long next = granularity == Granularity.MONTH
                    ? LocalDate.ofEpochDay(start).plusMonths(1).toEpochDay() : start + 7;
            long naturalEnd = next - 1;
            buckets.add(new Bucket(Math.max(start, range.from), Math.min(naturalEnd, range.to),
                    naturalEnd > today));
            start = next;
        }
        for (Workout workout : all) {
            if (!workout.isFinished()) {
                continue;
            }
            long day = ProgressData.day(workout, zone);
            for (Bucket bucket : buckets) {
                if (day >= bucket.from && day <= bucket.to) {
                    bucket.workouts.add(workout);
                    break;
                }
            }
        }
        return buckets;
    }

    /**
     * The same number of days at the start of the week before, so a running
     * week is never compared with a full one.
     */
    public static Tonnage sameDaysLastWeek(List<Workout> all, long weekStart, long today, ZoneId zone) {
        long from = weekStart - 7;
        long to = from + (today - weekStart);
        return tonnage(ProgressData.completed(all, from, to, zone));
    }

    /** One exercise inside a muscle breakdown. */
    public static final class Contribution {
        public final Exercise exercise;
        public final int sets;
        public final double share;
        public final List<Workout> workouts = new ArrayList<>();

        Contribution(Exercise exercise, int sets, double share) {
            this.exercise = exercise;
            this.sets = sets;
            this.share = share;
        }

        /** The number that goes into the muscle total: 1 per set, or 0.5 for a helping muscle. */
        public double countedSets() {
            return sets * share;
        }
    }

    /** The exercises behind a muscle total, biggest first. Uses the shares of the exercise catalog. */
    public static List<Contribution> contributions(List<Workout> workouts, MuscleGroup muscle) {
        Map<String, Contribution> byExercise = new LinkedHashMap<>();
        for (Workout workout : workouts) {
            for (String id : workout.exerciseIds()) {
                Exercise exercise = ExerciseCatalog.byId(id);
                if (exercise == null || exercise.muscleShare(muscle) <= 0) {
                    continue;
                }
                int sets = workout.setsOf(id).size();
                Contribution known = byExercise.get(id);
                Contribution updated = new Contribution(exercise, sets + (known == null ? 0 : known.sets),
                        exercise.muscleShare(muscle));
                if (known != null) {
                    updated.workouts.addAll(known.workouts);
                }
                updated.workouts.add(workout);
                byExercise.put(id, updated);
            }
        }
        List<Contribution> result = new ArrayList<>(byExercise.values());
        Collections.sort(result, new Comparator<Contribution>() {
            @Override
            public int compare(Contribution first, Contribution second) {
                return Double.compare(second.countedSets(), first.countedSets());
            }
        });
        return result;
    }

    /** One exercise the user has logged, for the searchable list. */
    public static final class LoggedExercise {
        public final Exercise exercise;
        public final long lastDay;
        public final int sessions;

        LoggedExercise(Exercise exercise, long lastDay, int sessions) {
            this.exercise = exercise;
            this.lastDay = lastDay;
            this.sessions = sessions;
        }
    }

    /** Every exercise with at least one working set in a finished workout, most recent first. */
    public static List<LoggedExercise> loggedExercises(List<Workout> all, ZoneId zone) {
        Map<String, long[]> seen = new LinkedHashMap<>();
        for (Workout workout : all) {
            if (!workout.isFinished()) {
                continue;
            }
            long day = ProgressData.day(workout, zone);
            for (String id : workout.exerciseIds()) {
                long[] entry = seen.get(id);
                if (entry == null) {
                    seen.put(id, new long[]{day, 1});
                } else {
                    entry[0] = Math.max(entry[0], day);
                    entry[1]++;
                }
            }
        }
        List<LoggedExercise> result = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : seen.entrySet()) {
            Exercise exercise = ExerciseCatalog.byId(entry.getKey());
            if (exercise != null) {
                result.add(new LoggedExercise(exercise, entry.getValue()[0], (int) entry.getValue()[1]));
            }
        }
        Collections.sort(result, new Comparator<LoggedExercise>() {
            @Override
            public int compare(LoggedExercise first, LoggedExercise second) {
                return Long.compare(second.lastDay, first.lastDay);
            }
        });
        return result;
    }
}
