package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan.Kind;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * What kind of day every training day is. Few days with rest between them train the whole
 * body; more days, or days next to each other, share the muscles out, so that a muscle never
 * works hard two days in a row.
 */
public final class TrainingSplit {

    private TrainingSplit() {
    }

    /** @param trainingDays days of the week, 1 is Monday */
    public static List<Kind> kinds(Collection<Integer> trainingDays) {
        TreeSet<Integer> days = new TreeSet<>(trainingDays);
        boolean neighbours = neighbours(days);
        switch (days.size()) {
            case 0:
            case 1:
                return Arrays.asList(Kind.FULL);
            case 2:
                return neighbours ? Arrays.asList(Kind.UPPER, Kind.LOWER) : Arrays.asList(Kind.FULL, Kind.FULL);
            case 3:
                return neighbours ? Arrays.asList(Kind.PUSH, Kind.PULL, Kind.LEGS)
                        : Arrays.asList(Kind.FULL, Kind.FULL, Kind.FULL);
            case 4:
                return Arrays.asList(Kind.UPPER, Kind.LOWER, Kind.UPPER, Kind.LOWER);
            case 5:
                return Arrays.asList(Kind.UPPER, Kind.LOWER, Kind.PUSH, Kind.PULL, Kind.LEGS);
            default:
                List<Kind> kinds = new ArrayList<>(Arrays.asList(Kind.PUSH, Kind.PULL, Kind.LEGS,
                        Kind.PUSH, Kind.PULL, Kind.LEGS));
                if (days.size() > 6) {
                    kinds.add(Kind.ARMS); // the seventh day is a light one
                }
                return kinds;
        }
    }

    /**
     * The same split for somebody with a lift to get strong in. Three days in a row would give that lift one
     * day a week; upper, lower, upper gives it two with a day between them.
     */
    static List<Kind> kinds(UserProfile profile) {
        List<Kind> usual = kinds(profile.getTrainingDays());
        if (!usual.equals(Arrays.asList(Kind.PUSH, Kind.PULL, Kind.LEGS))) {
            return usual;
        }
        boolean upper = false;
        boolean lower = false;
        for (Exercise exercise : ExerciseCatalog.all()) {
            if (ProfileRules.strengthLift(profile, exercise.getId())) {
                upper |= muscles(Kind.UPPER).contains(exercise.getPrimary());
                lower |= muscles(Kind.LOWER).contains(exercise.getPrimary());
            }
        }
        return upper ? Arrays.asList(Kind.UPPER, Kind.LOWER, Kind.UPPER)
                : lower ? Arrays.asList(Kind.LOWER, Kind.UPPER, Kind.LOWER) : usual;
    }

    /** The week goes round: Sunday and Monday are neighbours too. */
    private static boolean neighbours(Set<Integer> days) {
        for (int day : days) {
            if (days.size() > 1 && days.contains(day % 7 + 1)) {
                return true;
            }
        }
        return false;
    }

    /** The muscles that may be the main muscle of an exercise on this day. */
    static Set<MuscleGroup> muscles(Kind kind) {
        switch (kind) {
            case UPPER:
                return EnumSet.of(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS,
                        MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.FOREARMS);
            case PUSH:
                return EnumSet.of(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS);
            case PULL:
                return EnumSet.of(MuscleGroup.BACK, MuscleGroup.BICEPS, MuscleGroup.FOREARMS);
            case LOWER:
            case LEGS:
                return EnumSet.of(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES,
                        MuscleGroup.CALVES, MuscleGroup.ABS);
            case ARMS:
                return EnumSet.of(MuscleGroup.BICEPS, MuscleGroup.FOREARMS, MuscleGroup.ABS);
            default:
                return EnumSet.allOf(MuscleGroup.class);
        }
    }

    /**
     * The movements the day is built around, in training order.
     *
     * @param turn 0 for the first day of this kind in the week, 1 for the second, 2 for the third
     */
    static List<Set<MovementPattern>> base(Kind kind, int turn) {
        List<Set<MovementPattern>> base = new ArrayList<>();
        switch (kind) {
            case UPPER:
                add(base, turn % 2 == 0 ? MovementPattern.HORIZONTAL_PUSH : MovementPattern.VERTICAL_PUSH);
                add(base, turn % 2 == 0 ? MovementPattern.HORIZONTAL_PULL : MovementPattern.VERTICAL_PULL);
                add(base, turn % 2 == 0 ? MovementPattern.VERTICAL_PUSH : MovementPattern.HORIZONTAL_PUSH);
                add(base, turn % 2 == 0 ? MovementPattern.VERTICAL_PULL : MovementPattern.HORIZONTAL_PULL);
                break;
            case PUSH:
                add(base, turn % 2 == 0 ? MovementPattern.HORIZONTAL_PUSH : MovementPattern.VERTICAL_PUSH);
                add(base, turn % 2 == 0 ? MovementPattern.VERTICAL_PUSH : MovementPattern.HORIZONTAL_PUSH);
                break;
            case PULL:
                add(base, turn % 2 == 0 ? MovementPattern.HORIZONTAL_PULL : MovementPattern.VERTICAL_PULL);
                add(base, turn % 2 == 0 ? MovementPattern.VERTICAL_PULL : MovementPattern.HORIZONTAL_PULL);
                break;
            case LOWER:
            case LEGS:
                if (turn % 2 == 0) {
                    add(base, MovementPattern.SQUAT);
                    add(base, MovementPattern.HINGE);
                } else {
                    add(base, MovementPattern.HINGE);
                    add(base, MovementPattern.SQUAT, MovementPattern.LUNGE);
                }
                break;
            case ARMS:
                add(base, MovementPattern.ELBOW_FLEXION);
                add(base, MovementPattern.TRUNK_FLEXION, MovementPattern.TRUNK_STABILITY);
                break;
            default:
                if (turn % 2 == 0) {
                    add(base, MovementPattern.SQUAT, MovementPattern.LUNGE);
                    add(base, MovementPattern.HORIZONTAL_PUSH);
                    add(base, MovementPattern.HORIZONTAL_PULL);
                } else {
                    add(base, MovementPattern.HINGE);
                    add(base, MovementPattern.VERTICAL_PUSH);
                    add(base, MovementPattern.VERTICAL_PULL);
                }
                break;
        }
        return base;
    }

    private static void add(List<Set<MovementPattern>> base, MovementPattern first, MovementPattern... rest) {
        base.add(EnumSet.of(first, rest));
    }
}
