package com.liftlogic.app.ui;

import com.google.gson.Gson;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.RecordTracker;
import com.liftlogic.app.core.engine.SetLedger;
import com.liftlogic.app.core.engine.WorkoutMerge;
import com.liftlogic.app.core.model.SetDraft;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.RestStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Writes the sets to the workout and knows which of them are records. */
final class SetSaver {
    private static final Gson JSON = new Gson();

    private final WorkoutActivity screen;
    /** Sets of this session that beat an earlier result. Each gets one small PR mark. */
    private Set<String> recordSets = Collections.emptySet();

    SetSaver(WorkoutActivity screen) {
        this.screen = screen;
    }

    /** Marks the records again after every change of the sets. Without the whole history nothing is called a record. */
    void findRecords() {
        recordSets = AppData.get().historyMayBeIncomplete() ? Collections.emptySet()
                : RecordTracker.recordsOf(screen.workout(), AppData.get().getWorkouts());
    }

    boolean isRecord(SetEntry set) {
        return set.getId() != null && recordSets.contains(set.getId());
    }

    /**
     * Saves a new set. The rest starts in {@link WorkoutActivity#setLogged}.
     * @param id the id of the open row, so a second tap can not save the same set twice
     * @return false when the phone could not store it; the workout is then as before
     */
    boolean add(WorkoutRow row, String id, String type, double weight, int reps, int rir) {
        SetEntry set = new SetEntry(row.exercise.getId(), weight, reps, 0, System.currentTimeMillis());
        recordEffort(set, rir);
        set.setType(type);
        set.setId(id);
        Workout workout = screen.workout();
        List<SetEntry> backup = copyOf(workout.getSets());
        if (!SetLedger.addOnce(workout, set)) {
            screen.showMessage(R.string.ux_already_saved);
            return true;
        }
        return store(workout, backup);
    }

    /** Gives a logged set new numbers, another kind or an answer about the reps left. */
    boolean update(SetEntry set, String type, double weight, int reps, int rir) {
        Workout workout = screen.workout();
        List<SetEntry> backup = copyOf(workout.getSets());
        SetEntry edited = currentOf(workout, set);
        WorkoutMerge.edited(edited);
        edited.setWeight(weight);
        edited.setReps(reps);
        edited.setType(type);
        recordEffort(edited, rir);
        return store(workout, backup);
    }

    private boolean store(Workout workout, List<SetEntry> backup) {
        try {
            AppData.get().saveWorkout(workout);
            return true;
        } catch (RuntimeException failure) {
            workout.setSets(backup);
            screen.showFeedback(Feedback.Kind.ERROR, screen.getString(R.string.ux_set_not_saved), 0, null);
            return false;
        }
    }

    private static List<SetEntry> copyOf(List<SetEntry> sets) {
        List<SetEntry> copy = new ArrayList<>();
        for (SetEntry set : sets) {
            copy.add(JSON.fromJson(JSON.toJson(set), SetEntry.class));
        }
        return copy;
    }

    /** The same set in the workout of now: a sync may have replaced the object while the sheet was open. */
    private static SetEntry currentOf(Workout workout, SetEntry set) {
        if (set.getId() != null) {
            for (SetEntry candidate : workout.getSets()) {
                if (set.getId().equals(candidate.getId())) {
                    return candidate;
                }
            }
        }
        return set;
    }

    private static void recordEffort(SetEntry set, int rir) {
        set.setEffortRecorded(rir != SetDraft.NO_RIR);
        set.setRir(rir == SetDraft.NO_RIR ? 0 : rir);
    }

    /** The only message after a tick: a new record. Everything else is visible in the row itself. */
    void praise(SetEntry set) {
        if (isRecord(set)) {
            screen.showFeedback(Feedback.Kind.SAVED, screen.getString(R.string.gx_set_logged_record), 0, null);
        }
    }

    /** Puts a removed set back. The rest it started stays off, that moment is over. */
    void restore(SetEntry set) {
        WorkoutMerge.restore(screen.workout(), set);
        AppData.get().saveWorkout(screen.workout());
        screen.setsChanged();
    }

    /** Takes a set out of the workout, with the rest it started. */
    void remove(SetEntry set) {
        WorkoutMerge.remove(screen.workout(), set);
        AppData.get().saveWorkout(screen.workout());
        new RestStore(screen).undo(set.getId());
    }
}
