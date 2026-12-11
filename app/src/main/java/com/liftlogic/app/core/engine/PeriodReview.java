package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.strength.BenchBlock;
import com.liftlogic.app.core.strength.MuscleStrength;
import com.liftlogic.app.core.strength.StrengthConfig;
import com.liftlogic.app.core.strength.StrengthContext;
import com.liftlogic.app.core.strength.StrengthTrend;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The review of a week or of a longer block: the sets of every muscle against the goal, what grows,
 * what stands still, and exactly one suggestion for the next week.
 */
public final class PeriodReview {
    private static final int WEEK = 7;
    /** Below this share of the planned workouts, the missed workouts are the reason and not the plan. */
    private static final double ENOUGH_WORKOUTS = 0.75;
    /** A muscle never gets or loses more sets than this from one week to the next. */
    private static final int BIGGEST_STEP = 2;

    /** The weekly sets of one muscle and its goal. */
    public static final class Volume {
        public final MuscleGroup muscle;
        public final double sets;
        /** What the plan gives this muscle in a week when every set is done. */
        public final double planned;
        public final VolumeCalculator.Target target;

        private Volume(MuscleGroup muscle, double sets, double planned, VolumeCalculator.Target target) {
            this.muscle = muscle;
            this.sets = sets;
            this.planned = planned;
            this.target = target;
        }

        public VolumeCalculator.Status status() {
            return VolumeCalculator.status(sets, target);
        }

        /** Sets missing up to the goal, or above it. */
        private double distance() {
            return sets < target.min ? target.min - sets : Math.max(0, sets - target.max);
        }

        private int step() {
            return (int) Math.min(BIGGEST_STEP, Math.ceil(distance()));
        }
    }

    public enum Kind {
        /** The plan was changed a few days ago. One change at a time, or nobody knows what helped. */
        TRY_THE_NEW_PLAN,
        /** The easy week of a block: less work is right, so nothing is judged. */
        EASY_WEEK,
        /** Too many planned workouts were missed, so nothing else can be judged. */
        TRAIN_AS_PLANNED,
        ADD_SETS,
        REMOVE_SETS,
        /** The plan has enough sets for the muscle, but they were not all done. */
        DO_PLANNED_SETS,
        /** A big or a priority muscle gets too little, and the plan has no line where a set could be added. */
        ADD_EXERCISE,
        /** An exercise does not grow although its muscle gets enough sets. */
        STANDS_STILL,
        KEEP_GOING
    }

    /** The one suggestion. The fields that do not belong to its kind are empty. */
    public static final class Suggestion {
        public final Kind kind;
        public final Volume volume;
        /** Sets a week to add, or to take away when negative. */
        public final int change;
        public final Exercise exercise;

        private Suggestion(Kind kind, Volume volume, int change, Exercise exercise) {
            this.kind = kind;
            this.volume = volume;
            this.change = change;
            this.exercise = exercise;
        }
    }

    public final long from;
    public final long to;
    public final List<Workout> workouts;
    /** How many workouts the schedule asks for in this time. */
    public final int planned;
    /** The big muscles always, a small one when it was trained or the plan trains it. */
    public final List<Volume> volumes = new ArrayList<>();
    public final List<Exercise> growing = new ArrayList<>();
    public final List<Exercise> standing = new ArrayList<>();
    public final Suggestion suggestion;

    private PeriodReview(List<Workout> finished, UserProfile profile, long from, long to, StrengthContext strength) {
        this.from = from;
        this.to = to;
        workouts = inside(finished, from, to);
        double weeks = weeks(finished, profile, from, to);
        planned = planned(finished, profile, from, to);
        Map<MuscleGroup, Double> sets = VolumeCalculator.setsPerMuscle(workouts, from, to);
        Map<MuscleGroup, Double> plannedSets = PlanAdjuster.weeklySets(profile);
        for (MuscleGroup muscle : MuscleGroup.values()) {
            if (!muscle.isSmall() || sets.get(muscle) > 0 || plannedSets.get(muscle) > 0) {
                volumes.add(new Volume(muscle, sets.get(muscle) / weeks, plannedSets.get(muscle),
                        VolumeCalculator.targetFor(muscle, profile)));
            }
        }
        judgeExercises(finished, strength == null ? new ProgressionEngine() : new ProgressionEngine(strength));
        suggestion = suggest(profile, strength == null ? volumes : unsettled(finished, strength),
                strength == null ? Integer.MAX_VALUE : PlanDay.MOST_SETS_A_MUSCLE);
    }

    /** The muscles whose number of sets may still be judged: a muscle that gets stronger is left alone. */
    private List<Volume> unsettled(List<Workout> finished, StrengthContext strength) {
        List<Volume> result = new ArrayList<>();
        for (Volume item : volumes) {
            StrengthTrend trend = MuscleStrength.of(item.muscle, finished, strength).trend;
            if (trend != StrengthTrend.GROWING || item.sets < StrengthConfig.FEW_SETS) {
                result.add(item);
            }
        }
        return result;
    }

    /**
     * @param finished every finished workout of the person: the trend of an exercise needs the older ones too
     * @param from     the first day of the period
     * @param to       the last day, it belongs to the period too
     */
    public static PeriodReview of(List<Workout> finished, UserProfile profile, long from, long to) {
        return new PeriodReview(finished, profile, from, to, null);
    }

    /** The same review with the estimated strength: a muscle that gets stronger needs no other number of sets. */
    static PeriodReview of(List<Workout> finished, UserProfile profile, long from, long to, StrengthContext strength) {
        return new PeriodReview(finished, profile, from, to, strength);
    }

    private static List<Workout> inside(List<Workout> finished, long from, long to) {
        List<Workout> result = new ArrayList<>();
        for (Workout workout : finished) {
            if (workout.isFinished() && !workout.workSets().isEmpty()
                    && workout.getEpochDay() >= from && workout.getEpochDay() <= to) {
                result.add(workout);
            }
        }
        return result;
    }

    /** Someone who started ten days ago did not miss the weeks before. */
    private static long firstDay(List<Workout> finished, long from, long to) {
        long first = to;
        for (Workout workout : finished) {
            first = Math.min(first, workout.getEpochDay());
        }
        return Math.max(from, first);
    }

    /** The time the sets are divided by. Paused days are not a part of it, or the sets of a week would look few. */
    private static double weeks(List<Workout> finished, UserProfile profile, long from, long to) {
        long first = firstDay(finished, from, to);
        int paused = PauseCalendar.of(profile.getPauses()).pausedDays(first, to);
        return Math.max(WEEK, to - first + 1 - paused) / (double) WEEK;
    }

    private static int planned(List<Workout> finished, UserProfile profile, long from, long to) {
        long first = firstDay(finished, from, to);
        long begin = Math.min(first, to - WEEK + 1);
        int paused = PauseCalendar.of(profile.getPauses()).pausedDays(begin, to);
        return (int) Math.round(profile.getTrainingDays().size() * ((to - begin + 1 - paused) / (double) WEEK));
    }

    private void judgeExercises(List<Workout> finished, ProgressionEngine engine) {
        List<String> seen = new ArrayList<>();
        for (Workout workout : workouts) {
            for (SetEntry set : workout.workSets()) {
                Exercise exercise = ExerciseCatalog.byId(set.getExerciseId());
                if (exercise == null || !exercise.isWeighted() || seen.contains(exercise.getId())) {
                    continue;
                }
                seen.add(exercise.getId());
                if (engine.isGrowing(exercise, finished)) {
                    growing.add(exercise);
                } else if (engine.isStuck(exercise, finished)) {
                    standing.add(exercise);
                }
            }
        }
    }

    private Suggestion suggest(UserProfile profile, List<Volume> open, int mostADay) {
        TrainingBlock now = TrainingBlock.of(profile, to);
        TrainingBlock weekAgo = TrainingBlock.of(profile, to - WEEK + 1);
        if (now != null && now.isEasyWeek() || weekAgo != null && weekAgo.isEasyWeek()
                || BenchBlock.isTestWeek(profile, to)) {
            return new Suggestion(Kind.EASY_WEEK, null, 0, null);
        }
        if (profile.getPlanStartEpochDay() > to - WEEK && profile.getPlanStartEpochDay() <= to) {
            return new Suggestion(Kind.TRY_THE_NEW_PLAN, null, 0, null);
        }
        if (workouts.size() < planned * ENOUGH_WORKOUTS) {
            return new Suggestion(Kind.TRAIN_AS_PLANNED, null, 0, null);
        }
        Volume low = furthest(open, profile, item -> item.status() == VolumeCalculator.Status.BELOW
                && item.planned < item.target.min && PlanAdjuster.canChange(profile.getPlan(), item.muscle, 1, mostADay));
        if (low != null) {
            return new Suggestion(Kind.ADD_SETS, low, low.step(), null);
        }
        Volume high = furthest(open, profile, item -> item.status() == VolumeCalculator.Status.ABOVE
                && item.planned > item.target.max && PlanAdjuster.canChange(profile.getPlan(), item.muscle, -1));
        if (high != null) {
            return new Suggestion(Kind.REMOVE_SETS, high, -high.step(), null);
        }
        Volume missing = furthest(open, profile, item -> item.status() == VolumeCalculator.Status.BELOW
                && (!item.muscle.isSmall() || profile.isPriority(item.muscle)));
        if (missing != null) {
            boolean inPlan = missing.planned >= missing.target.min;
            return new Suggestion(inPlan ? Kind.DO_PLANNED_SETS : Kind.ADD_EXERCISE, missing, 0, null);
        }
        return standing.isEmpty() ? new Suggestion(Kind.KEEP_GOING, null, 0, null)
                : new Suggestion(Kind.STANDS_STILL, null, 0, standing.get(0));
    }

    /** The muscle that is furthest from its goal. The priority muscles come first. */
    private static Volume furthest(List<Volume> open, UserProfile profile, Predicate<Volume> wanted) {
        return open.stream().filter(wanted)
                .min(Comparator.comparing((Volume item) -> !profile.isPriority(item.muscle))
                        .thenComparing(item -> -item.distance()))
                .orElse(null);
    }
}
