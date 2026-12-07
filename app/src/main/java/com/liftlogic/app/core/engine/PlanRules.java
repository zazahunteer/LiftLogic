package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.strength.StrengthConfig;
import com.liftlogic.app.core.strength.StrengthPlanner;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** What the goal and the experience of the user mean for reps, sets, rest and the choice of exercises. */
final class PlanRules {

    /** The lifts strength is usually measured with. They stay in the plan the whole week. */
    private static final Set<String> MAIN_LIFTS = new HashSet<>(Arrays.asList(
            "squat", "bench_press", "deadlift", "overhead_press", "barbell_row"));

    /** Needs strength or skill that a beginner builds first. Used for a beginner only without a choice. */
    private static final Set<String> HARD = new HashSet<>(Arrays.asList(
            "deadlift", "front_squat", "pull_up", "chin_up", "dip", "pike_push_up", "close_grip_push_up",
            "nordic_curl", "single_leg_rdl", "split_squat", "kettlebell_swing", "landmine_press",
            "skull_crusher", "hanging_leg_raise", "ab_wheel_rollout"));

    private static final int WANTED = -2000;
    private static final int TOO_HARD = 1000;
    private static final int USED_THIS_WEEK = 300;
    private static final int GOAL_FIT = 200;
    private static final int LIGHT_RESERVE = 4;

    private final UserProfile profile;
    private final UserProfile.Goal goal;
    private final UserProfile.Experience experience;

    PlanRules(UserProfile profile) {
        this.profile = profile;
        this.goal = profile.goalValue();
        this.experience = profile.experienceValue();
    }

    /**
     * Lower is better. The order of the catalog decides between equal exercises.
     *
     * @param base true for a big movement of the day. Strength needs practice, so its main lifts
     *             may come back there. The deadlift tires the most, once a week is enough.
     */
    int cost(Exercise exercise, int catalogIndex, boolean used, boolean base) {
        int cost = catalogIndex;
        if (ProfileRules.strengthLift(profile, exercise.getId())) {
            return cost + WANTED + (used ? USED_THIS_WEEK : 0);
        }
        if (experience == UserProfile.Experience.BEGINNER && HARD.contains(exercise.getId())) {
            cost += TOO_HARD;
        }
        boolean main = goal == UserProfile.Goal.STRENGTH && MAIN_LIFTS.contains(exercise.getId());
        if (main && base) {
            cost -= GOAL_FIT;
        }
        if (used && !(main && base && !"deadlift".equals(exercise.getId()))) {
            cost += USED_THIS_WEEK;
        }
        if ((goal == UserProfile.Goal.GENERAL || goal == UserProfile.Goal.MUSCULAR_ENDURANCE)
                && exercise.getEquipment() == Equipment.BARBELL) {
            cost += GOAL_FIT; // many reps and short rest are safer with dumbbells and machines
        }
        return cost;
    }

    private boolean heavy(Exercise exercise) {
        if (!exercise.isWeighted() || !exercise.isCompound()) {
            return ProfileRules.strengthLift(profile, exercise.getId());
        }
        String own = profile.getLiftGoals() == null ? null : profile.getLiftGoals().get(exercise.getId());
        return ProfileRules.strengthLift(profile, exercise.getId())
                || goal == UserProfile.Goal.STRENGTH && own == null && MAIN_LIFTS.contains(exercise.getId());
    }

    /** The lowest and the highest number of reps. */
    int[] reps(Exercise exercise) {
        if (heavy(exercise)) {
            switch (experience) {
                case BEGINNER:
                    return new int[]{5, 8};
                case ADVANCED:
                    return new int[]{3, 5};
                default:
                    return new int[]{4, 6};
            }
        }
        if (!exercise.isWeighted()) {
            // The body weight does not change with the goal, so the range of the exercise stays.
            return new int[]{exercise.getMinReps(), exercise.getMaxReps()};
        }
        switch (goal) {
            case STRENGTH:
                return exercise.isCompound() ? new int[]{6, 8} : new int[]{8, 12};
            case GENERAL:
                return exercise.isCompound() ? new int[]{8, 12} : new int[]{12, 15};
            case MUSCULAR_ENDURANCE:
                return exercise.isCompound() ? new int[]{12, 20} : new int[]{15, 25};
            default:
                return new int[]{exercise.getMinReps(), exercise.getMaxReps()};
        }
    }

    /** The range of a focus lift on its heavy, volume or light day. */
    int[] reps(Exercise exercise, PlannedExercise.Role role) {
        switch (role) {
            case VOLUME_PRIORITY:
                return !exercise.isWeighted() ? new int[]{exercise.getMinReps(), exercise.getMaxReps()}
                        : experience == UserProfile.Experience.BEGINNER ? new int[]{8, 12} : new int[]{8, 10};
            case LIGHT_PRACTICE:
                return new int[]{3, 3};
            default:
                return reps(exercise);
        }
    }

    /** A few good heavy sets are enough for strength; the volume day has the rest. */
    int sets(PlannedExercise.Role role) {
        return role == PlannedExercise.Role.VOLUME_PRIORITY && experience != UserProfile.Experience.BEGINNER ? 4 : 3;
    }

    /** Reps in reserve for the big lifts, or -1: small exercises are not asked about. */
    static int reserve(PlanLine line) {
        if (line.role != null) {
            return line.role == PlannedExercise.Role.LIGHT_PRACTICE ? LIGHT_RESERVE : StrengthConfig.DEFAULT_RIR;
        }
        return line.base && StrengthPlanner.handles(line.exercise) && line.reps[1] <= line.exercise.getMaxReps()
                ? StrengthConfig.DEFAULT_RIR : -1;
    }

    /** True when the user has chosen a rest for the whole program. The plan then writes none of its own. */
    boolean ownRest() {
        return profile.getDefaultRestSeconds() != null;
    }

    int rest(Exercise exercise) {
        if (ownRest()) {
            return Math.max(0, profile.getDefaultRestSeconds());
        }
        if (heavy(exercise)) {
            return 180;
        }
        switch (goal) {
            case STRENGTH:
                return exercise.isCompound() ? 150 : 90;
            case GENERAL:
                return exercise.isCompound() ? 90 : 60;
            case MUSCULAR_ENDURANCE:
                return exercise.isCompound() ? 60 : 45;
            default:
                return exercise.isCompound() ? 120 : 90;
        }
    }

    int minSets(Exercise exercise) {
        return heavy(exercise) ? 3 : 2;
    }

    int maxSets(Exercise exercise) {
        int max = experience == UserProfile.Experience.BEGINNER ? 3
                : experience == UserProfile.Experience.INTERMEDIATE ? 4 : 5;
        if (heavy(exercise)) {
            return Math.min(5, max + 1);
        }
        return goal == UserProfile.Goal.HYPERTROPHY ? max : Math.min(4, max);
    }
}
