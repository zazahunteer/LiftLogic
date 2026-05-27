package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.List;

/** Looks at the weight of a set before it is saved. */
public final class SetCheck {

    public enum Kind {
        FINE,
        /** An exercise with weight and 0 kg: the set can not be saved like this. */
        NO_WEIGHT,
        /** Possible, but very far from the usual weight: ask first. */
        UNUSUAL
    }

    public static final class Result {
        public final Kind kind;
        /** The usual weight in kilograms, for the question. 0 when it is not needed. */
        public final double usual;

        private Result(Kind kind, double usual) {
            this.kind = kind;
            this.usual = usual;
        }
    }

    /** More than twice as heavy or as light as usual is asked about. */
    private static final double FAR = 2;

    private SetCheck() {
    }

    /**
     * @param history the workouts of the user; the last one with this exercise is the measure
     * @param today   the running workout; a weight used in it already is no surprise
     * @param edited  the set that is being changed, or null for a new one
     * @param target  the suggested weight, or 0
     */
    public static Result of(Exercise exercise, String type, double weight, List<Workout> history,
                            Workout today, SetEntry edited, double target) {
        if (!exercise.isWeighted()) {
            return new Result(Kind.FINE, 0);
        }
        if (weight <= 0) {
            return new Result(Kind.NO_WEIGHT, 0);
        }
        String id = exercise.getId();
        List<Double> known = new ArrayList<>();
        List<Workout> past = new ArrayList<>();
        for (Workout workout : history) {
            if (workout.isFinished()) {
                past.add(workout);
            }
        }
        List<Workout> sessions = ExerciseHistory.sessions(exercise, past);
        if (!sessions.isEmpty()) {
            known.add(sessions.get(sessions.size() - 1).progressWeight(id));
        }
        if (target > 0) {
            known.add(target);
        }
        for (SetEntry set : today.progressSets(id)) {
            if (set != edited && set.getWeight() > 0) {
                known.add(set.getWeight());
            }
        }
        boolean mayBeLight = SetEntry.TYPE_WARMUP.equals(type) || SetEntry.TYPE_DROP.equals(type);
        for (double usual : known) {
            if (weight <= usual * FAR && (mayBeLight || weight * FAR >= usual)) {
                return new Result(Kind.FINE, 0);
            }
        }
        return known.isEmpty() ? new Result(Kind.FINE, 0) : new Result(Kind.UNUSUAL, known.get(0));
    }
}
