package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Turns one day of the plan into a real session for a real gym.
 * The plan is written once, but the user may train in different places.
 * An exercise that the gym of today does not allow is replaced by the
 * closest one from the substitution graph, and every exercise gets its
 * target from the progression engine.
 */
public class SessionBuilder {

    /** One exercise of the session with its target. */
    public static final class Item {
        public final Exercise exercise;
        public final Prescription target;
        /** True when the plan asked for another exercise and this one replaced it. */
        public final boolean substituted;
        /** The line of the plan this exercise came from. */
        public final PlannedExercise planned;

        Item(Exercise exercise, Prescription target, boolean substituted, PlannedExercise planned) {
            this.exercise = exercise;
            this.target = target;
            this.substituted = substituted;
            this.planned = planned;
        }
    }

    private final SubstitutionGraph graph = new SubstitutionGraph();
    private final ProgressionEngine engine = new ProgressionEngine();

    /**
     * @param history finished workouts in any order
     * @param advice  the readiness advice of today, or null to ignore readiness
     */
    public List<Item> build(DayPlan day, Gym gym, UserProfile profile,
                            List<Workout> history, TrainingAdvice advice) {
        List<Item> items = new ArrayList<>();
        Set<String> used = new HashSet<>();

        for (PlannedExercise planned : day.getExercises()) {
            Exercise exercise = ExerciseCatalog.byId(planned.getExerciseId());
            if (exercise == null) {
                continue;
            }
            boolean substituted = false;
            // In a locked own program nothing is swapped: the user wrote it, the user decides.
            boolean locked = profile.planLocked();
            if (!locked && (!gym.has(exercise.getEquipment()) || profile.isExcluded(exercise.getId()))) {
                Set<String> blocked = new HashSet<>(profile.getExcludedExercises());
                blocked.addAll(used);
                exercise = graph.findSubstitute(exercise, gym, blocked);
                substituted = true;
            }
            if (exercise == null || !used.add(exercise.getId())) {
                continue; // no replacement in this gym, or it is in the session already
            }
            items.add(new Item(exercise,
                    engine.prescribe(exercise, planned, locked, history, gym, advice), substituted, planned));
        }
        return items;
    }
}
