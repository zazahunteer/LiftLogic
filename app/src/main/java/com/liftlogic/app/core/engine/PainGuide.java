package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.BodyArea;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.MuscleGroup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Says which exercises put a clear load on a painful place, so the screens can
 * offer to replace or skip them.
 *
 * The rules are wide on purpose: marking one exercise too many costs a tap,
 * missing one can cost more. They are a product rule, not medical advice, and
 * an exercise without a mark is not promised to be safe.
 */
public final class PainGuide {

    /** Loads the neck directly or through the upper back. */
    private static final Set<String> NECK = ids("squat", "front_squat", "db_shrug", "deadlift",
            "trap_bar_deadlift", "crunch", "cable_crunch", "pike_push_up");
    /** Shoulder work that the muscle list alone does not show. */
    private static final Set<String> SHOULDER = ids("squat", "front_squat", "chin_up", "skull_crusher",
            "overhead_db_extension", "overhead_cable_extension", "close_grip_push_up", "hanging_leg_raise",
            "ab_wheel_rollout", "kettlebell_swing");
    private static final Set<String> WRIST = ids("front_squat", "ab_wheel_rollout", "goblet_squat", "kettlebell_swing");
    /** The back holds the body or the load in these, although it is not the trained muscle. */
    private static final Set<String> LOWER_BACK = ids("overhead_press", "db_shoulder_press", "landmine_press",
            "rear_delt_fly", "seated_cable_row", "barbell_row", "db_row", "inverted_row", "crunch", "cable_crunch",
            "hanging_leg_raise", "ab_wheel_rollout", "barbell_curl");
    private static final Set<String> HIP = ids("hanging_leg_raise", "nordic_curl");
    private static final Set<String> KNEE = ids("leg_curl", "nordic_curl", "glute_bridge", "hip_thrust",
            "landmine_press", "trap_bar_deadlift");
    private static final Set<String> ANKLE = ids("single_leg_rdl", "trap_bar_deadlift");

    private PainGuide() {
    }

    private static Set<String> ids(String... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }

    /** The painful places this exercise loads, in the order of the enum. */
    public static List<BodyArea> loaded(Exercise exercise, List<BodyArea> painful) {
        List<BodyArea> result = new ArrayList<>();
        for (BodyArea area : painful) {
            if (loads(exercise, area)) {
                result.add(area);
            }
        }
        return result;
    }

    public static boolean loads(Exercise exercise, BodyArea area) {
        String id = exercise.getId();
        MuscleGroup main = exercise.getPrimary();
        boolean legs = main == MuscleGroup.QUADS || main == MuscleGroup.HAMSTRINGS || main == MuscleGroup.GLUTES;
        switch (area) {
            case NECK:
                return NECK.contains(id) || (main == MuscleGroup.SHOULDERS && exercise.isCompound());
            case SHOULDER:
                return SHOULDER.contains(id) || works(exercise, MuscleGroup.SHOULDERS)
                        || main == MuscleGroup.CHEST || main == MuscleGroup.BACK;
            case ELBOW:
                return works(exercise, MuscleGroup.BICEPS) || works(exercise, MuscleGroup.TRICEPS)
                        || works(exercise, MuscleGroup.FOREARMS);
            case WRIST:
                return WRIST.contains(id) || works(exercise, MuscleGroup.FOREARMS)
                        || (freeHands(exercise) && !legs && main != MuscleGroup.CALVES && main != MuscleGroup.ABS);
            case LOWER_BACK:
                return LOWER_BACK.contains(id) || (legs && exercise.isCompound());
            case HIP:
                return HIP.contains(id) || main == MuscleGroup.GLUTES || (legs && exercise.isCompound());
            case KNEE:
                return KNEE.contains(id) || works(exercise, MuscleGroup.QUADS);
            default:
                return ANKLE.contains(id) || main == MuscleGroup.CALVES
                        || (main == MuscleGroup.QUADS && exercise.isCompound());
        }
    }

    private static boolean works(Exercise exercise, MuscleGroup muscle) {
        return exercise.muscleShare(muscle) > 0;
    }

    /** The wrists hold the load or the body, instead of a machine or a cable guiding it. */
    private static boolean freeHands(Exercise exercise) {
        Equipment equipment = exercise.getEquipment();
        return equipment != Equipment.MACHINES && equipment != Equipment.CABLE && equipment != Equipment.BANDS;
    }
}
