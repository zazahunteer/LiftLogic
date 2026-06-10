package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Remembers the best result of every exercise and fires an event
 * when a new set beats it.
 *
 * A set is a record when more was really lifted than ever before. The reps in reserve may make
 * a set a record too, but only when every set of the exercise has them: the question is optional,
 * and an answer given only sometimes would hide real records and invent others.
 */
public class RecordTracker {

    /** The best numbers of one exercise. */
    private static final class Best {
        private double score;
        private double byReps;
        private boolean effortKnown = true;
    }

    private final Map<String, Best> best = new HashMap<>();
    private PersonalRecordListener listener;

    /** Starts with the best results from the past workouts. */
    public RecordTracker(List<Workout> history) {
        for (Workout workout : history) {
            for (SetEntry set : workout.workSets()) {
                if (!set.isSyncConflict()) {
                    remember(set);
                }
            }
        }
    }

    /**
     * Ids of the sets of this workout that beat everything before them. Found from the saved sets
     * every time, so an undo, a correction, a sync or a restart of the app can not make it wrong.
     * @param all the workouts of the person, with or without this one
     */
    public static Set<String> recordsOf(Workout workout, List<Workout> all) {
        List<Workout> others = new ArrayList<>();
        for (Workout other : all) {
            if (!Objects.equals(other.getId(), workout.getId())) {
                others.add(other);
            }
        }
        Set<String> records = new HashSet<>();
        RecordTracker tracker = new RecordTracker(others);
        for (SetEntry set : workout.getSets()) {
            tracker.setListener((exercise, oldBest, newBest) -> records.add(set.getId()));
            tracker.onSetLogged(set);
        }
        return records;
    }

    public void setListener(PersonalRecordListener listener) {
        this.listener = listener;
    }

    /** Call this for every new set. Fires the event when the set is a record. */
    public void onSetLogged(SetEntry set) {
        if (!set.countsAsWork() || set.isSyncConflict()) {
            return;
        }
        Best known = best.get(set.getExerciseId());
        // The very first set of an exercise is not announced as a record.
        if (known != null && listener != null) {
            if (known.effortKnown && set.effortKnown() && set.score() > known.score) {
                listener.onPersonalRecord(set.getExerciseId(), known.score, set.score());
            } else if (set.scoreByReps() > known.byReps) {
                listener.onPersonalRecord(set.getExerciseId(), known.byReps, set.scoreByReps());
            }
        }
        remember(set);
    }

    private void remember(SetEntry set) {
        Best known = best.get(set.getExerciseId());
        if (known == null) {
            known = new Best();
            best.put(set.getExerciseId(), known);
        }
        known.score = Math.max(known.score, set.score());
        known.byReps = Math.max(known.byReps, set.scoreByReps());
        known.effortKnown &= set.effortKnown();
    }
}
