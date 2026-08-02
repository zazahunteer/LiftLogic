package com.liftlogic.app.core.model;

import static com.liftlogic.app.core.model.LoadConvention.BAND;
import static com.liftlogic.app.core.model.LoadConvention.BAR_TOTAL;
import static com.liftlogic.app.core.model.LoadConvention.BODYWEIGHT;
import static com.liftlogic.app.core.model.LoadConvention.LANDMINE;
import static com.liftlogic.app.core.model.LoadConvention.MACHINE;
import static com.liftlogic.app.core.model.LoadConvention.PER_DUMBBELL;
import static com.liftlogic.app.core.model.LoadConvention.SINGLE_IMPLEMENT;
import static com.liftlogic.app.core.model.MovementPattern.CALF;
import static com.liftlogic.app.core.model.MovementPattern.CHEST_FLY;
import static com.liftlogic.app.core.model.MovementPattern.DIP;
import static com.liftlogic.app.core.model.MovementPattern.ELBOW_EXTENSION;
import static com.liftlogic.app.core.model.MovementPattern.ELBOW_FLEXION;
import static com.liftlogic.app.core.model.MovementPattern.HINGE;
import static com.liftlogic.app.core.model.MovementPattern.HIP_ABDUCTION;
import static com.liftlogic.app.core.model.MovementPattern.HIP_EXTENSION;
import static com.liftlogic.app.core.model.MovementPattern.HORIZONTAL_PULL;
import static com.liftlogic.app.core.model.MovementPattern.HORIZONTAL_PUSH;
import static com.liftlogic.app.core.model.MovementPattern.KNEE_EXTENSION;
import static com.liftlogic.app.core.model.MovementPattern.KNEE_FLEXION;
import static com.liftlogic.app.core.model.MovementPattern.LUNGE;
import static com.liftlogic.app.core.model.MovementPattern.REAR_DELT;
import static com.liftlogic.app.core.model.MovementPattern.SHOULDER_ABDUCTION;
import static com.liftlogic.app.core.model.MovementPattern.SHOULDER_EXTENSION;
import static com.liftlogic.app.core.model.MovementPattern.SHRUG;
import static com.liftlogic.app.core.model.MovementPattern.SQUAT;
import static com.liftlogic.app.core.model.MovementPattern.TRUNK_FLEXION;
import static com.liftlogic.app.core.model.MovementPattern.TRUNK_STABILITY;
import static com.liftlogic.app.core.model.MovementPattern.VERTICAL_PULL;
import static com.liftlogic.app.core.model.MovementPattern.VERTICAL_PUSH;
import static com.liftlogic.app.core.model.MovementPattern.WRIST;
import static com.liftlogic.app.core.model.MuscleRegion.ABS;
import static com.liftlogic.app.core.model.MuscleRegion.ADDUCTORS;
import static com.liftlogic.app.core.model.MuscleRegion.BICEPS;
import static com.liftlogic.app.core.model.MuscleRegion.CALVES;
import static com.liftlogic.app.core.model.MuscleRegion.CHEST;
import static com.liftlogic.app.core.model.MuscleRegion.FOREARMS;
import static com.liftlogic.app.core.model.MuscleRegion.FRONT_DELTS;
import static com.liftlogic.app.core.model.MuscleRegion.GLUTES;
import static com.liftlogic.app.core.model.MuscleRegion.HAMSTRINGS;
import static com.liftlogic.app.core.model.MuscleRegion.LATS;
import static com.liftlogic.app.core.model.MuscleRegion.LOWER_BACK;
import static com.liftlogic.app.core.model.MuscleRegion.OBLIQUES;
import static com.liftlogic.app.core.model.MuscleRegion.QUADS;
import static com.liftlogic.app.core.model.MuscleRegion.REAR_DELTS;
import static com.liftlogic.app.core.model.MuscleRegion.SIDE_DELTS;
import static com.liftlogic.app.core.model.MuscleRegion.TRICEPS;
import static com.liftlogic.app.core.model.MuscleRegion.UPPER_BACK;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Anatomy and loading facts of the built-in exercises, keyed by the stable
 * catalog id of {@link ExerciseCatalog}. One source of truth for the library, the quick
 * technique sheet, exercise details, the body map and the replacement ranking.
 *
 * The technique texts are resources, one file for each language: {@link ExerciseTexts}.
 *
 * Content status: written for LiftLogic from common, widely taught coaching
 * instruction and basic functional anatomy. No cue, region or emphasis note has been
 * reviewed by a qualified coach or anatomist yet (every entry is Review.PENDING), and no
 * entry claims an activation percentage, a hypertrophy ranking or a study result.
 * Regions show approximate involvement for teaching only.
 *
 * Growing the library means adding the exercise to ExerciseCatalog, one entry here and its texts;
 * ExerciseLibraryTest checks that both stay complete and consistent. Workout history only
 * stores catalog ids, so it never changes when entries are added.
 */
public final class ExerciseLibrary {
    private static final Map<String, ExerciseInfo> INFO = new LinkedHashMap<>();

    static {
        add("bench_press", HORIZONTAL_PUSH, BAR_TOTAL).primary(CHEST).secondary(FRONT_DELTS, TRICEPS)
                .aka("bench", "flat bench", "bb bench");
        add("paused_bench_press", HORIZONTAL_PUSH, BAR_TOTAL).primary(CHEST).secondary(FRONT_DELTS, TRICEPS)
                .aka("pause bench", "paused bench");
        add("db_bench_press", HORIZONTAL_PUSH, PER_DUMBBELL).primary(CHEST).secondary(FRONT_DELTS, TRICEPS)
                .aka("db bench", "dumbbell press");
        add("incline_db_press", HORIZONTAL_PUSH, PER_DUMBBELL).primary(CHEST).secondary(FRONT_DELTS, TRICEPS)
                .aka("incline dumbbell bench", "incline dumbbell bench press");
        add("machine_chest_press", HORIZONTAL_PUSH, MACHINE).primary(CHEST).secondary(FRONT_DELTS, TRICEPS)
                .aka("chest press machine");
        add("dip", DIP, BODYWEIGHT).primary(CHEST, TRICEPS).secondary(FRONT_DELTS)
                .aka("parallel bar dip", "chest dip");
        add("push_up", HORIZONTAL_PUSH, BODYWEIGHT).primary(CHEST).secondary(TRICEPS, FRONT_DELTS, ABS)
                .aka("pushup", "press-up");
        add("cable_fly", CHEST_FLY, MACHINE).primary(CHEST).secondary(FRONT_DELTS)
                .aka("cable crossover", "cable flye", "cable chest fly");
        add("incline_bench_press", HORIZONTAL_PUSH, BAR_TOTAL).primary(CHEST).secondary(FRONT_DELTS, TRICEPS)
                .aka("incline bench", "incline barbell press");
        add("db_fly", CHEST_FLY, PER_DUMBBELL).primary(CHEST).secondary(FRONT_DELTS)
                .aka("dumbbell flye", "flat fly", "dumbbell chest fly");
        add("pec_deck", CHEST_FLY, MACHINE).primary(CHEST).secondary(FRONT_DELTS)
                .aka("machine fly", "butterfly", "machine chest fly");
        add("incline_push_up", HORIZONTAL_PUSH, BODYWEIGHT).primary(CHEST).secondary(TRICEPS, FRONT_DELTS, ABS)
                .aka("hands-elevated push-up");

        add("barbell_row", HORIZONTAL_PULL, BAR_TOTAL).primary(UPPER_BACK, LATS).secondary(REAR_DELTS, BICEPS, LOWER_BACK)
                .aka("bent-over row", "bb row");
        add("lat_pulldown", VERTICAL_PULL, MACHINE).primary(LATS).secondary(UPPER_BACK, BICEPS, REAR_DELTS)
                .aka("pulldown", "lat pull down");
        add("pull_up", VERTICAL_PULL, BODYWEIGHT).primary(LATS).secondary(UPPER_BACK, BICEPS, FOREARMS)
                .aka("pullup", "overhand pull-up");
        add("db_row", HORIZONTAL_PULL, PER_DUMBBELL, true).primary(LATS, UPPER_BACK).secondary(REAR_DELTS, BICEPS)
                .aka("one-arm row", "single-arm dumbbell row");
        add("seated_cable_row", HORIZONTAL_PULL, MACHINE).primary(UPPER_BACK, LATS).secondary(BICEPS, REAR_DELTS)
                .aka("cable row", "low row");
        add("chest_supported_row", HORIZONTAL_PULL, PER_DUMBBELL).primary(UPPER_BACK, LATS).secondary(REAR_DELTS, BICEPS)
                .aka("incline dumbbell row", "seal row");
        add("machine_row", HORIZONTAL_PULL, MACHINE).primary(UPPER_BACK, LATS).secondary(REAR_DELTS, BICEPS)
                .aka("seated row machine");
        add("inverted_row", HORIZONTAL_PULL, BODYWEIGHT).primary(UPPER_BACK, LATS).secondary(REAR_DELTS, BICEPS, ABS)
                .aka("body row", "australian pull-up");
        add("straight_arm_pulldown", SHOULDER_EXTENSION, MACHINE).primary(LATS).secondary(TRICEPS, REAR_DELTS)
                .aka("straight-arm lat pulldown");
        add("db_shrug", SHRUG, PER_DUMBBELL).primary(UPPER_BACK).secondary(FOREARMS)
                .aka("shrug");

        add("overhead_press", VERTICAL_PUSH, BAR_TOTAL).primary(FRONT_DELTS).secondary(SIDE_DELTS, TRICEPS, UPPER_BACK)
                .aka("ohp", "military press", "standing press");
        add("db_shoulder_press", VERTICAL_PUSH, PER_DUMBBELL).primary(FRONT_DELTS).secondary(SIDE_DELTS, TRICEPS)
                .aka("dumbbell overhead press");
        add("machine_shoulder_press", VERTICAL_PUSH, MACHINE).primary(FRONT_DELTS).secondary(SIDE_DELTS, TRICEPS)
                .aka("shoulder press machine");
        add("landmine_press", VERTICAL_PUSH, LANDMINE, true).primary(FRONT_DELTS).secondary(CHEST, TRICEPS, ABS)
                .aka("half-kneeling landmine press", "angled press");
        add("lateral_raise", SHOULDER_ABDUCTION, PER_DUMBBELL).primary(SIDE_DELTS).secondary(UPPER_BACK)
                .aka("side raise", "dumbbell lateral raise");
        add("cable_lateral_raise", SHOULDER_ABDUCTION, MACHINE, true).primary(SIDE_DELTS).secondary(UPPER_BACK)
                .aka("single-arm cable raise");
        add("machine_lateral_raise", SHOULDER_ABDUCTION, MACHINE).primary(SIDE_DELTS).secondary(UPPER_BACK)
                .aka("lateral raise machine");
        add("face_pull", REAR_DELT, MACHINE).primary(REAR_DELTS).secondary(UPPER_BACK)
                .aka("rope face pull");
        add("rear_delt_fly", REAR_DELT, PER_DUMBBELL).primary(REAR_DELTS).secondary(UPPER_BACK)
                .aka("reverse fly", "bent-over raise");
        add("reverse_pec_deck", REAR_DELT, MACHINE).primary(REAR_DELTS).secondary(UPPER_BACK)
                .aka("rear delt machine", "reverse fly machine");
        add("band_pull_apart", REAR_DELT, BAND).primary(REAR_DELTS).secondary(UPPER_BACK)
                .aka("pull apart");
        add("pike_push_up", VERTICAL_PUSH, BODYWEIGHT).primary(FRONT_DELTS).secondary(TRICEPS, UPPER_BACK)
                .aka("pike press");

        add("barbell_curl", ELBOW_FLEXION, BAR_TOTAL).primary(BICEPS).secondary(FOREARMS)
                .aka("bb curl", "standing curl");
        add("db_curl", ELBOW_FLEXION, PER_DUMBBELL).primary(BICEPS).secondary(FOREARMS)
                .aka("dumbbell biceps curl");
        add("hammer_curl", ELBOW_FLEXION, PER_DUMBBELL).primary(BICEPS, FOREARMS)
                .aka("neutral-grip curl");
        add("cable_curl", ELBOW_FLEXION, MACHINE).primary(BICEPS).secondary(FOREARMS)
                .aka("cable biceps curl");
        add("incline_db_curl", ELBOW_FLEXION, PER_DUMBBELL).primary(BICEPS).secondary(FOREARMS)
                .aka("incline curl");
        add("preacher_curl", ELBOW_FLEXION, BAR_TOTAL).primary(BICEPS).secondary(FOREARMS)
                .aka("ez bar preacher curl", "scott curl", "barbell preacher curl");
        add("chin_up", VERTICAL_PULL, BODYWEIGHT).primary(LATS, BICEPS).secondary(UPPER_BACK, FOREARMS)
                .aka("chinup", "underhand pull-up");
        add("triceps_pushdown", ELBOW_EXTENSION, MACHINE).primary(TRICEPS)
                .aka("pushdown", "cable pushdown", "rope pushdown", "triceps rope pushdown");
        add("skull_crusher", ELBOW_EXTENSION, BAR_TOTAL).primary(TRICEPS)
                .aka("lying triceps extension");
        add("overhead_db_extension", ELBOW_EXTENSION, SINGLE_IMPLEMENT).primary(TRICEPS)
                .aka("overhead triceps extension", "french press");
        add("overhead_cable_extension", ELBOW_EXTENSION, MACHINE).primary(TRICEPS)
                .aka("cable overhead extension");
        add("close_grip_push_up", HORIZONTAL_PUSH, BODYWEIGHT).primary(TRICEPS).secondary(CHEST, FRONT_DELTS)
                .aka("diamond push-up", "narrow push-up");
        add("close_grip_bench_press", HORIZONTAL_PUSH, BAR_TOTAL).primary(TRICEPS, CHEST).secondary(FRONT_DELTS)
                .aka("cgbp", "narrow bench");
        add("db_kickback", ELBOW_EXTENSION, PER_DUMBBELL, true).primary(TRICEPS)
                .aka("triceps kickback");
        add("wrist_curl", WRIST, PER_DUMBBELL).primary(FOREARMS)
                .aka("forearm curl");
        add("reverse_wrist_curl", WRIST, PER_DUMBBELL).primary(FOREARMS)
                .aka("wrist extension");
        add("reverse_curl", ELBOW_FLEXION, BAR_TOTAL).primary(FOREARMS).secondary(BICEPS)
                .aka("overhand curl");

        add("squat", SQUAT, BAR_TOTAL).primary(QUADS, GLUTES).secondary(ADDUCTORS, LOWER_BACK)
                .aka("back squat", "barbell back squat");
        add("front_squat", SQUAT, BAR_TOTAL).primary(QUADS, GLUTES).secondary(UPPER_BACK, ABS)
                .aka("barbell front squat");
        add("leg_press", SQUAT, MACHINE).primary(QUADS, GLUTES).secondary(ADDUCTORS)
                .aka("leg press machine");
        add("hack_squat", SQUAT, MACHINE).primary(QUADS, GLUTES).secondary(ADDUCTORS)
                .aka("hack squat machine");
        add("goblet_squat", SQUAT, SINGLE_IMPLEMENT).primary(QUADS, GLUTES).secondary(ADDUCTORS, ABS)
                .aka("goblet");
        add("split_squat", LUNGE, PER_DUMBBELL, true).primary(QUADS, GLUTES).secondary(ADDUCTORS)
                .aka("bulgarian split squat", "rear-foot-elevated split squat", "bss");
        add("walking_lunge", LUNGE, PER_DUMBBELL, true).primary(QUADS, GLUTES).secondary(ADDUCTORS, HAMSTRINGS)
                .aka("lunge", "dumbbell lunge");
        add("reverse_lunge", LUNGE, PER_DUMBBELL, true).primary(QUADS, GLUTES).secondary(ADDUCTORS)
                .aka("backward lunge");
        add("step_up", LUNGE, PER_DUMBBELL, true).primary(QUADS, GLUTES)
                .aka("box step-up");
        add("leg_extension", KNEE_EXTENSION, MACHINE).primary(QUADS)
                .aka("knee extension");
        add("bodyweight_squat", SQUAT, BODYWEIGHT).primary(QUADS, GLUTES)
                .aka("air squat");

        add("deadlift", HINGE, BAR_TOTAL).primary(GLUTES, HAMSTRINGS, LOWER_BACK).secondary(QUADS, UPPER_BACK, FOREARMS)
                .aka("conventional deadlift", "dl", "barbell deadlift");
        add("trap_bar_deadlift", HINGE, BAR_TOTAL).primary(GLUTES, QUADS, HAMSTRINGS).secondary(LOWER_BACK, UPPER_BACK, FOREARMS)
                .aka("hex bar deadlift");
        add("romanian_deadlift", HINGE, BAR_TOTAL).primary(HAMSTRINGS, GLUTES).secondary(LOWER_BACK, FOREARMS)
                .aka("rdl", "romanian");
        add("db_romanian_deadlift", HINGE, PER_DUMBBELL).primary(HAMSTRINGS, GLUTES).secondary(LOWER_BACK, FOREARMS)
                .aka("dumbbell rdl");
        add("single_leg_rdl", HINGE, PER_DUMBBELL, true).primary(HAMSTRINGS, GLUTES).secondary(LOWER_BACK)
                .aka("single-leg rdl", "one-leg deadlift");
        add("kettlebell_swing", HINGE, SINGLE_IMPLEMENT).primary(GLUTES, HAMSTRINGS).secondary(LOWER_BACK, ABS)
                .aka("kb swing", "russian swing");
        add("cable_pull_through", HINGE, MACHINE).primary(GLUTES, HAMSTRINGS)
                .aka("pull-through");
        add("back_extension", HINGE, BODYWEIGHT).primary(GLUTES, HAMSTRINGS, LOWER_BACK)
                .aka("hyperextension", "45 degree hyper", "back extension");
        add("hip_thrust", HIP_EXTENSION, BAR_TOTAL).primary(GLUTES).secondary(HAMSTRINGS)
                .aka("barbell hip thrust");
        add("glute_bridge", HIP_EXTENSION, BODYWEIGHT).primary(GLUTES).secondary(HAMSTRINGS)
                .aka("bridge");
        add("cable_kickback", HIP_EXTENSION, MACHINE, true).primary(GLUTES).secondary(HAMSTRINGS)
                .aka("glute kickback");
        add("hip_abduction_machine", HIP_ABDUCTION, MACHINE).primary(GLUTES)
                .aka("abductor machine", "seated abduction", "hip abductor machine");
        add("leg_curl", KNEE_FLEXION, MACHINE).primary(HAMSTRINGS).secondary(CALVES)
                .aka("hamstring curl", "lying leg curl", "seated leg curl");
        add("nordic_curl", KNEE_FLEXION, BODYWEIGHT).primary(HAMSTRINGS).secondary(CALVES)
                .aka("nordic", "nordic hamstring");

        add("machine_calf_raise", CALF, MACHINE).primary(CALVES)
                .aka("standing calf raise");
        add("db_calf_raise", CALF, PER_DUMBBELL).primary(CALVES)
                .aka("dumbbell calf raise");
        add("calf_raise", CALF, BODYWEIGHT).primary(CALVES)
                .aka("bodyweight calf raise");
        add("seated_calf_raise", CALF, MACHINE).primary(CALVES)
                .aka("seated calf");

        add("cable_crunch", TRUNK_FLEXION, MACHINE).primary(ABS)
                .aka("kneeling cable crunch");
        add("hanging_leg_raise", TRUNK_FLEXION, BODYWEIGHT).primary(ABS).secondary(FOREARMS)
                .aka("leg raise");
        add("crunch", TRUNK_FLEXION, BODYWEIGHT).primary(ABS)
                .aka("sit-up");
        add("dead_bug", TRUNK_STABILITY, BODYWEIGHT).primary(ABS)
                .aka("deadbug");
        add("pallof_press", TRUNK_STABILITY, MACHINE).primary(OBLIQUES, ABS)
                .aka("anti-rotation press");
        add("ab_wheel_rollout", TRUNK_STABILITY, BODYWEIGHT).primary(ABS).secondary(LATS)
                .aka("rollout", "ab roller");
    }

    private ExerciseLibrary() {
    }

    private static ExerciseInfo add(String id, MovementPattern pattern, LoadConvention load) {
        return add(id, pattern, load, false);
    }

    private static ExerciseInfo add(String id, MovementPattern pattern, LoadConvention load, boolean unilateral) {
        ExerciseInfo info = new ExerciseInfo(id, pattern, load, unilateral);
        INFO.put(id, info);
        return info;
    }

    /** The facts of a built-in exercise, or null for an unknown or the user's own exercise. */
    public static ExerciseInfo of(String id) {
        return id == null ? null : INFO.get(id);
    }

    /** Every documented entry, in library order. */
    public static List<ExerciseInfo> all() {
        return Collections.unmodifiableList(new ArrayList<>(INFO.values()));
    }

    /**
     * True when the query matches the name or an alias from the start of a word. Case and
     * spaces/hyphens are ignored, so "pull up", "pull-up" and "pullup" find the same exercise,
     * and "row" finds Barbell Row but not "narrow-grip" variants.
     */
    public static boolean matches(Exercise exercise, String query) {
        String wanted = normalise(query);
        if (wanted.isEmpty()) {
            return true;
        }
        if (startsAWord(exercise.getName(), wanted)) {
            return true;
        }
        ExerciseInfo info = of(exercise.getId());
        if (info != null) {
            for (String alias : info.aliases) {
                if (startsAWord(alias, wanted)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when the text, read from the start of one of its words, begins with the query. */
    static boolean startsAWord(String text, String wanted) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); i++) {
            boolean wordStart = i == 0 || !Character.isLetterOrDigit(lower.charAt(i - 1));
            if (wordStart && Character.isLetterOrDigit(lower.charAt(i)) && normalise(lower.substring(i)).startsWith(wanted)) {
                return true;
            }
        }
        return false;
    }

    /** Spaces, hyphens and quotes do not matter, also the Hebrew ones, and most Russians type "е" for "ё". */
    static String normalise(String text) {
        return text == null ? ""
                : text.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[\\s\\-_'\"\u2019\u05BE\u05F3\u05F4]", "");
    }
}
