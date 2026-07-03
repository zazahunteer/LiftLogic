package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Helper that pulls the history of one exercise out of the list of workouts.
 */
public final class ExerciseHistory {

    private ExerciseHistory() {
    }

    /**
     * The workouts the next target can be planned from, oldest first. A session of a weighted
     * exercise that was saved with 0 kg says nothing about the strength and is left out.
     */
    public static List<Workout> sessions(Exercise exercise, List<Workout> history) {
        String id = exercise.getId();
        List<Workout> result = new ArrayList<>();
        for (Workout workout : history) {
            if (!workout.progressSets(id).isEmpty()
                    && (!exercise.isWeighted() || workout.progressWeight(id) > 0)) {
                result.add(workout);
            }
        }
        Collections.sort(result, new Comparator<Workout>() {
            @Override
            public int compare(Workout first, Workout second) {
                int byDate = Long.compare(first.getDateMillis(), second.getDateMillis());
                // The order of the list must not decide, so the answer is always the same.
                return byDate != 0 ? byDate : String.valueOf(first.getId()).compareTo(String.valueOf(second.getId()));
            }
        });
        return result;
    }

    /**
     * The sessions without the light days. On a light day the app itself took weight off, so it
     * is not the strength of the user. A light day done with the full weight counts.
     *
     * @param sessions sessions of one rep range, oldest first
     */
    public static List<Workout> withoutLightDays(String exerciseId, List<Workout> sessions) {
        List<Workout> result = new ArrayList<>();
        double before = 0;
        double full = 0;
        for (Workout session : sessions) {
            double top = session.progressWeight(exerciseId);
            String reason = session.reasonOf(exerciseId);
            boolean light = Prescription.Reason.LIGHT_DAY.name().equals(reason)
                    || Prescription.Reason.PLANNED_EASY_WEEK.name().equals(reason);
            if (light && top < full) {
                continue;
            }
            result.add(session);
            // After a deload the full weight is still the one from before it.
            full = Prescription.Reason.DELOAD.name().equals(reason) ? Math.max(top, before) : top;
            before = full;
        }
        return result;
    }

    /** The sessions in the same or a close rep range as this exercise, in the same order. */
    public static List<Workout> inRange(Exercise exercise, List<Workout> sessions) {
        return inRange(RepRange.of(exercise), exercise, sessions);
    }

    /** The sessions in the same or a close rep range as the last one. */
    public static List<Workout> sameRangeAsLast(Exercise exercise, List<Workout> sessions) {
        Workout last = sessions.get(sessions.size() - 1);
        RepRange range = RepRange.ofSession(last, exercise);
        return range == null ? new ArrayList<>(Collections.singletonList(last)) : inRange(range, exercise, sessions);
    }

    private static List<Workout> inRange(RepRange wanted, Exercise exercise, List<Workout> sessions) {
        List<Workout> result = new ArrayList<>();
        for (Workout session : sessions) {
            RepRange range = RepRange.ofSession(session, exercise);
            if (range != null && range.closeTo(wanted)) {
                result.add(session);
            }
        }
        return result;
    }

    /** The best set score of the exercise in each session. */
    public static List<Double> bestScores(String exerciseId, List<Workout> sessions) {
        List<Double> scores = new ArrayList<>();
        for (Workout session : sessions) {
            scores.add(session.bestScore(exerciseId));
        }
        return scores;
    }

    /**
     * The best result of each session, comparable between the sessions. When some sets have
     * no recorded effort, the effort is left out everywhere: otherwise answering the question
     * only sometimes would look like losing or gaining strength.
     */
    public static List<Double> comparableScores(String exerciseId, List<Workout> sessions) {
        return effortKnown(exerciseId, sessions) ? bestScores(exerciseId, sessions) : scoresByReps(exerciseId, sessions);
    }

    /** True when every set of the exercise says how many reps were left. */
    public static boolean effortKnown(String exerciseId, List<Workout> sessions) {
        for (Workout session : sessions) {
            for (SetEntry set : session.setsOf(exerciseId)) {
                if (!set.effortKnown()) {
                    return false;
                }
            }
        }
        return true;
    }

    private static List<Double> scoresByReps(String exerciseId, List<Workout> sessions) {
        List<Double> scores = new ArrayList<>();
        for (Workout session : sessions) {
            double best = 0;
            for (SetEntry set : session.setsOf(exerciseId)) {
                if (!set.isSyncConflict()) {
                    best = Math.max(best, set.scoreByReps());
                }
            }
            scores.add(best);
        }
        return scores;
    }

    /** The heaviest weight of the exercise in each session. */
    public static List<Double> topWeights(String exerciseId, List<Workout> sessions) {
        List<Double> weights = new ArrayList<>();
        for (Workout session : sessions) {
            weights.add(session.progressWeight(exerciseId));
        }
        return weights;
    }

    /** The last items of a list. Returns the whole list when it is shorter than count. */
    public static <T> List<T> tail(List<T> list, int count) {
        return new ArrayList<>(list.subList(Math.max(0, list.size() - count), list.size()));
    }
}
