package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Says honestly which muscles a plan does not train enough, and which change would help. */
public final class PlanCoverage {

    /** One change of the answers. It is only a preview until the user accepts it. */
    public static final class Option {
        public final int extraExercises;
        public final int extraMinutes;
        /** The day of the week to add, 1 is Monday, or 0. */
        public final int extraDay;
        /** How many muscles stay below their target with this change. */
        public final int missing;

        private Option(int extraExercises, int extraMinutes, int extraDay, int missing) {
            this.extraExercises = extraExercises;
            this.extraMinutes = extraMinutes;
            this.extraDay = extraDay;
            this.missing = missing;
        }

        /** A copy of the answers with this change. The given profile stays as it is. */
        public UserProfile applyTo(UserProfile profile) {
            UserProfile changed = PlanAnswers.copyOf(profile);
            changed.setExercisesPerSession(profile.getExercisesPerSession() + extraExercises);
            changed.setSessionMinutes(profile.getSessionMinutes() + extraMinutes);
            if (extraDay > 0) {
                changed.getTrainingDays().add(extraDay);
                Collections.sort(changed.getTrainingDays());
            }
            return changed;
        }
    }

    private static final int MAX_MINUTES = 120;
    /** Half a set of rounding is not a problem worth showing. */
    private static final double TOLERANCE = 0.01;

    private final Map<MuscleGroup, Double> sets = new EnumMap<>(MuscleGroup.class);
    private final List<MuscleGroup> missing = new ArrayList<>();

    private PlanCoverage() {
    }

    public static PlanCoverage of(List<DayPlan> plan, UserProfile profile) {
        PlanCoverage result = new PlanCoverage();
        for (MuscleGroup muscle : MuscleGroup.values()) {
            double sum = 0;
            for (DayPlan day : plan) {
                for (PlannedExercise line : day.getExercises()) {
                    Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
                    sum += exercise == null ? 0 : line.getSets() * exercise.muscleShare(muscle);
                }
            }
            result.sets.put(muscle, sum);
            if (sum < VolumeCalculator.targetFor(muscle, profile).min - TOLERANCE) {
                result.missing.add(muscle);
            }
        }
        return result;
    }

    /** Weekly sets of a muscle: a helping muscle counts half. */
    public double sets(MuscleGroup muscle) {
        return sets.get(muscle);
    }

    /** The muscles below their weekly target. */
    public List<MuscleGroup> missing() {
        return Collections.unmodifiableList(missing);
    }

    /** The changes that really help, best first. Every one is checked by building the plan. */
    public static List<Option> options(UserProfile profile, Gym gym, PlanCoverage now) {
        List<Option> options = new ArrayList<>();
        if (now.missing.isEmpty()) {
            return options;
        }
        int day = freeDay(profile.getTrainingDays());
        int[][] changes = {{1, 0, 0}, {0, 15, 0}, {1, 15, 0}, {2, 30, 0}, {0, 0, day}};
        for (int[] change : changes) {
            boolean possible = change[0] + change[1] + change[2] > 0
                    && profile.getExercisesPerSession() + change[0] <= PlanGenerator.MAX_EXERCISES
                    && profile.getSessionMinutes() + change[1] <= MAX_MINUTES;
            if (!possible) {
                continue;
            }
            UserProfile changed = new Option(change[0], change[1], change[2], 0).applyTo(profile);
            int missing = of(new PlanGenerator().generate(changed, gym), changed).missing.size();
            boolean better = missing < now.missing.size();
            for (Option option : options) {
                // A bigger change must bring more than a smaller one that is already in the list.
                better &= change[2] > 0 || missing < option.missing;
            }
            if (better) {
                options.add(new Option(change[0], change[1], change[2], missing));
            }
        }
        Collections.sort(options, (first, second) -> Integer.compare(first.missing, second.missing));
        return options;
    }

    /** The free day that is furthest from the training days, or 0 when every day is taken. */
    private static int freeDay(List<Integer> taken) {
        int best = 0;
        int bestDistance = 0;
        for (int day = 1; day <= 7; day++) {
            int distance = 7;
            for (int other : taken) {
                int gap = Math.floorMod(day - other, 7);
                distance = Math.min(distance, Math.min(gap, 7 - gap));
            }
            if (distance > bestDistance) {
                best = day;
                bestDistance = distance;
            }
        }
        return best;
    }
}
