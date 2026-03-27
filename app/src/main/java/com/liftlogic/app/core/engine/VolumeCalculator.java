package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Counts how many sets each muscle got and compares it with a target range.
 * A set counts fully for the main muscle of the exercise and half for helping muscles.
 */
public final class VolumeCalculator {

    public enum Status {
        BELOW,
        IN_RANGE,
        ABOVE
    }

    /** The weekly range of sets for one muscle. */
    public static final class Target {
        public final int min;
        public final int max;

        Target(int min, int max) {
            this.min = min;
            this.max = max;
        }

        /** The middle of the range, the number the plan aims for. */
        public double middle() {
            return (min + max) / 2.0;
        }
    }

    /** Weekly sets by experience: a beginner grows from less, an advanced user needs more. */
    private static final int[] BIG_MIN = {6, 8, 10};
    private static final int[] BIG_MAX = {14, 18, 20};
    private static final int[] SMALL_MIN = {3, 4, 5};
    private static final int[] SMALL_MAX = {10, 12, 14};
    /** Muscle growth needs the most sets. The other goals need about three quarters of them. */
    private static final double OTHER_GOALS = 0.75;
    private static final int PRIORITY_BONUS = 4;
    private static final int LOWEST_MIN = 2;
    private static final int RANGE_WIDTH = 4;

    private VolumeCalculator() {
    }

    /**
     * Sets per muscle in the workouts between two days, both days included.
     * Every muscle is in the result, with 0 when it was not trained.
     */
    public static Map<MuscleGroup, Double> setsPerMuscle(List<Workout> workouts,
                                                         long fromEpochDay, long toEpochDay) {
        Map<MuscleGroup, Double> sets = new EnumMap<>(MuscleGroup.class);
        for (MuscleGroup muscle : MuscleGroup.values()) {
            sets.put(muscle, 0.0);
        }
        for (Workout workout : workouts) {
            if (workout.getEpochDay() < fromEpochDay || workout.getEpochDay() > toEpochDay) {
                continue;
            }
            for (SetEntry set : workout.workSets()) {
                Exercise exercise = ExerciseCatalog.byId(set.getExerciseId());
                if (exercise == null) {
                    continue;
                }
                for (MuscleGroup muscle : MuscleGroup.values()) {
                    double share = exercise.muscleShare(muscle);
                    if (share > 0) {
                        sets.put(muscle, sets.get(muscle) + share);
                    }
                }
            }
        }
        return sets;
    }

    /** The weekly target of one muscle for this user. Priority muscles get a higher range. */
    public static Target targetFor(MuscleGroup muscle, UserProfile profile) {
        int level = (profile == null ? UserProfile.Experience.INTERMEDIATE : profile.experienceValue()).ordinal();
        int min = (muscle.isSmall() ? SMALL_MIN : BIG_MIN)[level];
        int max = (muscle.isSmall() ? SMALL_MAX : BIG_MAX)[level];
        if (profile != null) {
            if (profile.goalValue() != UserProfile.Goal.HYPERTROPHY) {
                min = (int) Math.round(min * OTHER_GOALS);
                max = (int) Math.round(max * OTHER_GOALS);
            }
            int shift = profile.extraSetsFor(muscle);
            if (profile.isPriority(muscle)) {
                shift += PRIORITY_BONUS;
            }
            min += shift;
            max += shift;
        }
        min = Math.max(LOWEST_MIN, min);
        max = Math.max(min + RANGE_WIDTH, max);
        return new Target(min, max);
    }

    public static Status status(double sets, Target target) {
        if (sets < target.min) {
            return Status.BELOW;
        }
        return sets > target.max ? Status.ABOVE : Status.IN_RANGE;
    }
}
