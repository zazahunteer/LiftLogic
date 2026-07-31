package com.liftlogic.app.core.model;

import static com.liftlogic.app.core.model.Equipment.BANDS;
import static com.liftlogic.app.core.model.Equipment.BARBELL;
import static com.liftlogic.app.core.model.Equipment.BODYWEIGHT;
import static com.liftlogic.app.core.model.Equipment.CABLE;
import static com.liftlogic.app.core.model.Equipment.DIP_BARS;
import static com.liftlogic.app.core.model.Equipment.DUMBBELLS;
import static com.liftlogic.app.core.model.Equipment.KETTLEBELL;
import static com.liftlogic.app.core.model.Equipment.MACHINES;
import static com.liftlogic.app.core.model.Equipment.PULLUP_BAR;
import static com.liftlogic.app.core.model.MuscleGroup.ABS;
import static com.liftlogic.app.core.model.MuscleGroup.BACK;
import static com.liftlogic.app.core.model.MuscleGroup.BICEPS;
import static com.liftlogic.app.core.model.MuscleGroup.CALVES;
import static com.liftlogic.app.core.model.MuscleGroup.CHEST;
import static com.liftlogic.app.core.model.MuscleGroup.FOREARMS;
import static com.liftlogic.app.core.model.MuscleGroup.GLUTES;
import static com.liftlogic.app.core.model.MuscleGroup.HAMSTRINGS;
import static com.liftlogic.app.core.model.MuscleGroup.QUADS;
import static com.liftlogic.app.core.model.MuscleGroup.SHOULDERS;
import static com.liftlogic.app.core.model.MuscleGroup.TRICEPS;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The built-in library of exercises and the "similar to" links between them.
 * For each muscle the exercises are listed from the most important one down.
 */
public final class ExerciseCatalog {

    public static final String BENCH = "bench_press";
    public static final String PAUSED_BENCH = "paused_bench_press";

    /** Two exercises that can replace each other. A smaller distance means more similar. */
    public static final class Link {
        public final String from;
        public final String to;
        public final int distance;

        Link(String from, String to, int distance) {
            this.from = from;
            this.to = to;
            this.distance = distance;
        }
    }

    private static final Map<String, Exercise> EXERCISES = new LinkedHashMap<>();
    private static final List<Link> LINKS = new ArrayList<>();
    /** Exercises of the signed-in user. They are found by id like the built-in ones. */
    private static final Map<String, Exercise> CUSTOM = new LinkedHashMap<>();

    static {
        // Chest
        barbell("bench_press", "Barbell Bench Press", CHEST, 6, 10, true, TRICEPS, SHOULDERS);
        loaded("db_bench_press", "Dumbbell Bench Press", DUMBBELLS, CHEST, 8, 12, true, TRICEPS, SHOULDERS);
        loaded("incline_db_press", "Incline Dumbbell Press", DUMBBELLS, CHEST, 8, 12, true, SHOULDERS, TRICEPS);
        loaded("machine_chest_press", "Machine Chest Press", MACHINES, CHEST, 8, 12, true, TRICEPS, SHOULDERS);
        body("dip", "Dip", DIP_BARS, CHEST, 6, 15, true, TRICEPS, SHOULDERS);
        body("push_up", "Push-up", BODYWEIGHT, CHEST, 8, 20, true, TRICEPS, SHOULDERS);
        loaded("cable_fly", "Cable Fly", CABLE, CHEST, 10, 15, false);
        // Back
        barbell("barbell_row", "Barbell Row", BACK, 6, 10, true, BICEPS, FOREARMS);
        loaded("lat_pulldown", "Lat Pulldown", CABLE, BACK, 8, 12, true, BICEPS);
        body("pull_up", "Pull-up", PULLUP_BAR, BACK, 5, 12, true, BICEPS, FOREARMS);
        loaded("db_row", "Dumbbell Row", DUMBBELLS, BACK, 8, 12, true, BICEPS, FOREARMS);
        loaded("seated_cable_row", "Seated Cable Row", CABLE, BACK, 8, 12, true, BICEPS);
        // Shoulders
        barbell("overhead_press", "Overhead Press", SHOULDERS, 6, 10, true, TRICEPS);
        loaded("db_shoulder_press", "Dumbbell Shoulder Press", DUMBBELLS, SHOULDERS, 8, 12, true, TRICEPS);
        loaded("lateral_raise", "Lateral Raise", DUMBBELLS, SHOULDERS, 10, 15, false);
        loaded("cable_lateral_raise", "Cable Lateral Raise", CABLE, SHOULDERS, 10, 15, false);
        loaded("face_pull", "Face Pull", CABLE, SHOULDERS, 12, 15, false, BACK);
        body("pike_push_up", "Pike Push-up", BODYWEIGHT, SHOULDERS, 6, 15, true, TRICEPS);
        // Biceps
        barbell("barbell_curl", "Barbell Curl", BICEPS, 8, 12, false, FOREARMS);
        loaded("db_curl", "Dumbbell Curl", DUMBBELLS, BICEPS, 8, 12, false, FOREARMS);
        loaded("hammer_curl", "Hammer Curl", DUMBBELLS, BICEPS, 8, 12, false, FOREARMS);
        loaded("cable_curl", "Cable Curl", CABLE, BICEPS, 10, 15, false);
        body("chin_up", "Chin-up", PULLUP_BAR, BICEPS, 5, 12, true, BACK, FOREARMS);
        // Triceps
        loaded("triceps_pushdown", "Triceps Pushdown", CABLE, TRICEPS, 10, 15, false);
        barbell("skull_crusher", "Skull Crusher", TRICEPS, 8, 12, false);
        loaded("overhead_db_extension", "Overhead Dumbbell Extension", DUMBBELLS, TRICEPS, 10, 15, false);
        body("close_grip_push_up", "Close-grip Push-up", BODYWEIGHT, TRICEPS, 8, 20, true, CHEST);
        // Forearms
        loaded("wrist_curl", "Wrist Curl", DUMBBELLS, FOREARMS, 12, 20, false);
        barbell("reverse_curl", "Reverse Curl", FOREARMS, 10, 15, false, BICEPS);
        // Quads
        barbell("squat", "Barbell Squat", QUADS, 6, 10, true, GLUTES, HAMSTRINGS);
        loaded("leg_press", "Leg Press", MACHINES, QUADS, 8, 12, true, GLUTES);
        loaded("goblet_squat", "Goblet Squat", DUMBBELLS, QUADS, 8, 15, true, GLUTES);
        loaded("split_squat", "Bulgarian Split Squat", DUMBBELLS, QUADS, 8, 12, true, GLUTES);
        loaded("leg_extension", "Leg Extension", MACHINES, QUADS, 10, 15, false);
        body("bodyweight_squat", "Bodyweight Squat", BODYWEIGHT, QUADS, 12, 25, true, GLUTES);
        // Hamstrings
        barbell("romanian_deadlift", "Romanian Deadlift", HAMSTRINGS, 6, 10, true, GLUTES, BACK);
        loaded("db_romanian_deadlift", "Dumbbell Romanian Deadlift", DUMBBELLS, HAMSTRINGS, 8, 12, true, GLUTES);
        loaded("leg_curl", "Leg Curl", MACHINES, HAMSTRINGS, 10, 15, false);
        // Glutes
        barbell("hip_thrust", "Hip Thrust", GLUTES, 8, 12, true, HAMSTRINGS);
        loaded("cable_kickback", "Cable Kickback", CABLE, GLUTES, 12, 15, false);
        body("glute_bridge", "Glute Bridge", BODYWEIGHT, GLUTES, 12, 20, false, HAMSTRINGS);
        // Calves
        loaded("machine_calf_raise", "Machine Calf Raise", MACHINES, CALVES, 10, 15, false);
        loaded("db_calf_raise", "Dumbbell Calf Raise", DUMBBELLS, CALVES, 12, 20, false);
        body("calf_raise", "Bodyweight Calf Raise", BODYWEIGHT, CALVES, 15, 25, false);
        // Abs
        loaded("cable_crunch", "Cable Crunch", CABLE, ABS, 10, 15, false);
        body("hanging_leg_raise", "Hanging Leg Raise", PULLUP_BAR, ABS, 8, 15, false);
        body("crunch", "Crunch", BODYWEIGHT, ABS, 12, 25, false);

        // Appended after the original 47 so that, for every muscle,
        // the generator's first choices and the order of older plans stay exactly as before.
        // Chest
        barbell("incline_bench_press", "Incline Barbell Bench Press", CHEST, 6, 10, true, SHOULDERS, TRICEPS);
        loaded("db_fly", "Dumbbell Fly", DUMBBELLS, CHEST, 10, 15, false, SHOULDERS);
        loaded("pec_deck", "Pec Deck", MACHINES, CHEST, 10, 15, false, SHOULDERS);
        body("incline_push_up", "Incline Push-up", BODYWEIGHT, CHEST, 8, 20, true, TRICEPS, SHOULDERS);
        // Back and upper back
        loaded("chest_supported_row", "Chest-supported Dumbbell Row", DUMBBELLS, BACK, 8, 12, true, BICEPS, SHOULDERS);
        loaded("machine_row", "Machine Row", MACHINES, BACK, 8, 12, true, BICEPS, SHOULDERS);
        body("inverted_row", "Inverted Row", BARBELL, BACK, 6, 15, true, BICEPS, SHOULDERS);
        loaded("straight_arm_pulldown", "Straight-arm Pulldown", CABLE, BACK, 10, 15, false, TRICEPS);
        loaded("db_shrug", "Dumbbell Shrug", DUMBBELLS, BACK, 10, 15, false, FOREARMS);
        // Shoulders
        loaded("machine_shoulder_press", "Machine Shoulder Press", MACHINES, SHOULDERS, 8, 12, true, TRICEPS);
        barbell("landmine_press", "Landmine Press", SHOULDERS, 8, 12, true, CHEST, TRICEPS);
        loaded("rear_delt_fly", "Bent-over Rear Delt Fly", DUMBBELLS, SHOULDERS, 12, 20, false, BACK);
        loaded("reverse_pec_deck", "Reverse Pec Deck", MACHINES, SHOULDERS, 12, 20, false, BACK);
        loaded("machine_lateral_raise", "Machine Lateral Raise", MACHINES, SHOULDERS, 10, 15, false);
        body("band_pull_apart", "Band Pull-apart", BANDS, SHOULDERS, 15, 25, false, BACK);
        // Hinges and hip extension
        barbell("deadlift", "Conventional Deadlift", HAMSTRINGS, 3, 6, true, GLUTES, BACK, QUADS, FOREARMS);
        barbell("trap_bar_deadlift", "Trap Bar Deadlift", GLUTES, 4, 8, true, QUADS, HAMSTRINGS, BACK, FOREARMS);
        loaded("single_leg_rdl", "Single-leg Dumbbell Romanian Deadlift", DUMBBELLS, HAMSTRINGS, 8, 12, true, GLUTES);
        loaded("kettlebell_swing", "Kettlebell Swing", KETTLEBELL, GLUTES, 10, 20, true, HAMSTRINGS, BACK);
        loaded("cable_pull_through", "Cable Pull-through", CABLE, GLUTES, 10, 15, true, HAMSTRINGS);
        body("back_extension", "45-degree Back Extension", MACHINES, GLUTES, 10, 20, true, HAMSTRINGS, BACK);
        loaded("hip_abduction_machine", "Hip Abduction Machine", MACHINES, GLUTES, 12, 20, false);
        body("nordic_curl", "Nordic Hamstring Curl", BODYWEIGHT, HAMSTRINGS, 3, 8, false, CALVES);
        // Knee-dominant
        barbell("front_squat", "Barbell Front Squat", QUADS, 5, 8, true, GLUTES, BACK);
        loaded("hack_squat", "Hack Squat", MACHINES, QUADS, 8, 12, true, GLUTES);
        loaded("walking_lunge", "Dumbbell Walking Lunge", DUMBBELLS, QUADS, 8, 12, true, GLUTES, HAMSTRINGS);
        loaded("reverse_lunge", "Dumbbell Reverse Lunge", DUMBBELLS, QUADS, 8, 12, true, GLUTES);
        loaded("step_up", "Dumbbell Step-up", DUMBBELLS, QUADS, 8, 12, true, GLUTES);
        // Calves
        loaded("seated_calf_raise", "Seated Calf Raise", MACHINES, CALVES, 12, 20, false);
        // Arms
        loaded("incline_db_curl", "Incline Dumbbell Curl", DUMBBELLS, BICEPS, 8, 12, false, FOREARMS);
        barbell("preacher_curl", "EZ-bar Preacher Curl", BICEPS, 8, 12, false, FOREARMS);
        loaded("overhead_cable_extension", "Overhead Cable Triceps Extension", CABLE, TRICEPS, 10, 15, false);
        barbell("close_grip_bench_press", "Close-grip Bench Press", TRICEPS, 6, 10, true, CHEST, SHOULDERS);
        loaded("db_kickback", "Dumbbell Triceps Kickback", DUMBBELLS, TRICEPS, 12, 15, false);
        loaded("reverse_wrist_curl", "Reverse Wrist Curl", DUMBBELLS, FOREARMS, 12, 20, false);
        // Trunk
        body("dead_bug", "Dead Bug", BODYWEIGHT, ABS, 8, 15, false);
        loaded("pallof_press", "Pallof Press", CABLE, ABS, 10, 15, false);
        body("ab_wheel_rollout", "Ab Wheel Rollout", BODYWEIGHT, ABS, 6, 15, false, SHOULDERS, BACK);
        // The light day of a bench program. The plan generator picks it only for that day.
        barbell(PAUSED_BENCH, "Paused Bench Press", CHEST, 3, 6, true, TRICEPS, SHOULDERS);

        link("bench_press", "db_bench_press", 1);
        link("bench_press", "machine_chest_press", 1);
        link(PAUSED_BENCH, "bench_press", 1);
        link(PAUSED_BENCH, "db_bench_press", 2);
        link("bench_press", "dip", 2);
        link("db_bench_press", "incline_db_press", 1);
        link("db_bench_press", "push_up", 2);
        link("db_bench_press", "cable_fly", 2);
        link("machine_chest_press", "push_up", 2);
        link("push_up", "dip", 2);
        link("cable_fly", "push_up", 3);

        link("barbell_row", "db_row", 1);
        link("barbell_row", "seated_cable_row", 1);
        link("db_row", "seated_cable_row", 1);
        link("lat_pulldown", "pull_up", 1);
        link("seated_cable_row", "lat_pulldown", 2);
        link("db_row", "pull_up", 2);
        link("pull_up", "chin_up", 1);

        link("overhead_press", "db_shoulder_press", 1);
        link("overhead_press", "pike_push_up", 2);
        link("db_shoulder_press", "pike_push_up", 2);
        link("db_shoulder_press", "lateral_raise", 3);
        link("lateral_raise", "cable_lateral_raise", 1);
        link("cable_lateral_raise", "face_pull", 2);
        link("lateral_raise", "face_pull", 3);

        link("barbell_curl", "db_curl", 1);
        link("barbell_curl", "cable_curl", 1);
        link("db_curl", "hammer_curl", 1);
        link("db_curl", "cable_curl", 1);
        link("db_curl", "chin_up", 3);
        link("cable_curl", "chin_up", 3);

        link("triceps_pushdown", "skull_crusher", 2);
        link("triceps_pushdown", "overhead_db_extension", 2);
        link("skull_crusher", "overhead_db_extension", 1);
        link("overhead_db_extension", "close_grip_push_up", 2);
        link("triceps_pushdown", "close_grip_push_up", 3);

        link("wrist_curl", "reverse_curl", 2);
        link("reverse_curl", "hammer_curl", 2);

        link("squat", "leg_press", 1);
        link("squat", "goblet_squat", 1);
        link("goblet_squat", "split_squat", 1);
        link("leg_press", "goblet_squat", 2);
        link("leg_press", "leg_extension", 2);
        link("goblet_squat", "bodyweight_squat", 2);
        link("split_squat", "bodyweight_squat", 2);

        link("romanian_deadlift", "db_romanian_deadlift", 1);
        link("romanian_deadlift", "leg_curl", 2);
        link("db_romanian_deadlift", "leg_curl", 2);
        link("db_romanian_deadlift", "glute_bridge", 3);

        link("hip_thrust", "glute_bridge", 1);
        link("hip_thrust", "cable_kickback", 2);
        link("glute_bridge", "cable_kickback", 2);

        link("machine_calf_raise", "db_calf_raise", 1);
        link("db_calf_raise", "calf_raise", 1);

        link("cable_crunch", "crunch", 1);
        link("cable_crunch", "hanging_leg_raise", 2);
        link("hanging_leg_raise", "crunch", 2);
        // Links of the later entries. None shortens a path between the original 47.
        link("incline_bench_press", "bench_press", 2);
        link("incline_bench_press", "incline_db_press", 1);
        link("db_fly", "cable_fly", 1);
        link("pec_deck", "cable_fly", 1);
        link("pec_deck", "db_fly", 1);
        link("incline_push_up", "push_up", 1);
        link("chest_supported_row", "db_row", 1);
        link("chest_supported_row", "machine_row", 1);
        link("machine_row", "seated_cable_row", 1);
        link("inverted_row", "db_row", 2);
        link("inverted_row", "seated_cable_row", 2);
        link("straight_arm_pulldown", "lat_pulldown", 3);
        link("db_shrug", "face_pull", 3);
        link("machine_shoulder_press", "db_shoulder_press", 1);
        link("machine_shoulder_press", "overhead_press", 2);
        link("landmine_press", "db_shoulder_press", 2);
        link("landmine_press", "machine_shoulder_press", 2);
        link("rear_delt_fly", "reverse_pec_deck", 1);
        link("rear_delt_fly", "face_pull", 2);
        link("reverse_pec_deck", "face_pull", 2);
        link("band_pull_apart", "rear_delt_fly", 2);
        link("machine_lateral_raise", "lateral_raise", 1);
        link("machine_lateral_raise", "cable_lateral_raise", 1);
        link("deadlift", "romanian_deadlift", 2);
        link("deadlift", "trap_bar_deadlift", 1);
        link("trap_bar_deadlift", "romanian_deadlift", 2);
        link("single_leg_rdl", "db_romanian_deadlift", 1);
        link("kettlebell_swing", "cable_pull_through", 2);
        link("cable_pull_through", "hip_thrust", 2);
        link("cable_pull_through", "db_romanian_deadlift", 2);
        link("back_extension", "db_romanian_deadlift", 2);
        link("back_extension", "glute_bridge", 2);
        link("hip_abduction_machine", "cable_kickback", 3);
        link("nordic_curl", "leg_curl", 1);
        link("front_squat", "squat", 1);
        link("front_squat", "goblet_squat", 2);
        link("hack_squat", "leg_press", 1);
        link("hack_squat", "squat", 2);
        link("walking_lunge", "reverse_lunge", 1);
        link("reverse_lunge", "split_squat", 1);
        link("step_up", "reverse_lunge", 1);
        link("step_up", "split_squat", 2);
        link("seated_calf_raise", "machine_calf_raise", 2);
        link("incline_db_curl", "db_curl", 1);
        link("preacher_curl", "barbell_curl", 1);
        link("preacher_curl", "cable_curl", 1);
        link("overhead_cable_extension", "overhead_db_extension", 1);
        link("overhead_cable_extension", "triceps_pushdown", 2);
        link("close_grip_bench_press", "skull_crusher", 2);
        link("close_grip_bench_press", "close_grip_push_up", 2);
        link("db_kickback", "triceps_pushdown", 2);
        link("reverse_wrist_curl", "wrist_curl", 1);
        link("dead_bug", "crunch", 3);
        link("pallof_press", "dead_bug", 2);
        link("ab_wheel_rollout", "hanging_leg_raise", 2);
        link("ab_wheel_rollout", "dead_bug", 2);
    }

    private ExerciseCatalog() {
    }

    /** All exercises in catalog order. */
    public static List<Exercise> all() {
        List<Exercise> result = new ArrayList<>(EXERCISES.values());
        result.addAll(CUSTOM.values());
        return Collections.unmodifiableList(result);
    }

    /** Finds an exercise by id, built-in or the user's own. Returns null for an unknown id. */
    public static Exercise byId(String id) {
        Exercise builtIn = EXERCISES.get(id);
        return builtIn != null ? builtIn : CUSTOM.get(id);
    }

    /** Replaces the user's own exercises. Called when a profile is loaded and at sign out (null). */
    public static synchronized void setCustom(List<CustomExercise> custom) {
        CUSTOM.clear();
        if (custom != null) {
            for (CustomExercise item : custom) {
                if (item.getId() != null && !EXERCISES.containsKey(item.getId())) {
                    CUSTOM.put(item.getId(), item.toExercise());
                }
            }
        }
    }

    /** True for an exercise from the built-in library. */
    public static boolean isBuiltIn(String id) {
        return EXERCISES.containsKey(id);
    }

    /** The exercises whose main muscle is this one, most important first. */
    public static List<Exercise> forMuscle(MuscleGroup muscle) {
        List<Exercise> result = new ArrayList<>();
        for (Exercise exercise : EXERCISES.values()) {
            if (exercise.getPrimary() == muscle) {
                result.add(exercise);
            }
        }
        return result;
    }

    public static List<Link> links() {
        return Collections.unmodifiableList(LINKS);
    }

    private static void barbell(String id, String name, MuscleGroup primary,
                                int minReps, int maxReps, boolean compound, MuscleGroup... secondary) {
        EXERCISES.put(id, new BarbellExercise(id, name, primary, minReps, maxReps, compound, secondary));
    }

    private static void loaded(String id, String name, Equipment equipment, MuscleGroup primary,
                               int minReps, int maxReps, boolean compound, MuscleGroup... secondary) {
        EXERCISES.put(id, new LoadedExercise(id, name, equipment, primary, minReps, maxReps, compound, secondary));
    }

    private static void body(String id, String name, Equipment equipment, MuscleGroup primary,
                             int minReps, int maxReps, boolean compound, MuscleGroup... secondary) {
        EXERCISES.put(id, new BodyweightExercise(id, name, equipment, primary, minReps, maxReps, compound, secondary));
    }

    private static void link(String from, String to, int distance) {
        LINKS.add(new Link(from, to, distance));
    }
}
