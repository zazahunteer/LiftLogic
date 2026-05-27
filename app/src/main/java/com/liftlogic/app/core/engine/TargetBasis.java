package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.RangedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The last comparable result a target was made from, so the screen can say why the weight changed. */
public final class TargetBasis {
    public final long dateMillis;
    /** The working weight of that session in kilograms, 0 for a bodyweight exercise. */
    public final double weight;
    /** The reps of the sets with that weight, in the order they were done. */
    public final List<Integer> reps;
    /** How much heavier the target is than that session, in kilograms. Negative when it is lighter. */
    public final double change;
    private final int topOfRange;

    private TargetBasis(Workout session, String exerciseId, double targetWeight, int topOfRange) {
        dateMillis = session.getDateMillis();
        weight = session.progressWeight(exerciseId);
        List<Integer> done = new ArrayList<>();
        for (SetEntry set : session.progressSets(exerciseId)) {
            if (set.getWeight() == weight) {
                done.add(set.getReps());
            }
        }
        reps = Collections.unmodifiableList(done);
        change = targetWeight - weight;
        this.topOfRange = topOfRange;
    }

    /**
     * @param history finished workouts before this one, in any order
     * @return null when there is no session of this rep range to compare with
     */
    public static TargetBasis of(Exercise exercise, Prescription target, List<Workout> history) {
        Exercise ranged = target.getRangeMax() <= 0 ? exercise
                : new RangedExercise(exercise, target.getRangeMin(), target.getRangeMax());
        // The same choice of sessions as in ProgressionEngine.
        List<Workout> all = ExerciseHistory.sessions(ranged, history);
        List<Workout> sessions =
                ExerciseHistory.withoutLightDays(exercise.getId(), ExerciseHistory.inRange(ranged, all));
        if (sessions.isEmpty() && !exercise.isWeighted()) {
            sessions = all;
        }
        return sessions.isEmpty() ? null : new TargetBasis(sessions.get(sessions.size() - 1), exercise.getId(),
                target.getWeight(), ranged.getMaxReps());
    }

    /** True when every set reached the top of the rep range. */
    public boolean reachedTop() {
        return Collections.min(reps) >= topOfRange;
    }
}
