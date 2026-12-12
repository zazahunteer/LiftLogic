package com.liftlogic.app.data;

import com.liftlogic.app.core.engine.ExerciseNotes;
import com.liftlogic.app.core.model.UserProfile;

import java.util.Objects;

/** Reads and saves the notes on exercises. Every note is written alone, so two phones do not undo each other. */
public final class NoteStore {

    private NoteStore() {
    }

    /** The note on this exercise, or null. */
    public static String of(String exerciseId) {
        UserProfile profile = AppData.get().getProfile();
        return profile == null ? null : ExerciseNotes.of(profile, exerciseId);
    }

    /**
     * @param typed    the new text. An empty one takes the note away
     * @param rejected called when the account did not accept it: the old note is back then
     */
    public static void save(String exerciseId, String typed, Runnable rejected) {
        AppData data = AppData.get();
        UserProfile profile = data.getProfile();
        String before = ExerciseNotes.of(profile, exerciseId);
        String note = ExerciseNotes.clean(typed);
        if (Objects.equals(before, note)) {
            return;
        }
        ExerciseNotes.put(profile, exerciseId, note);
        data.changed();
        data.users().saveNote(profile, exerciseId, note, () -> {
            // A newer change of the same note has its own answer.
            if (data.getProfile() == profile && Objects.equals(ExerciseNotes.of(profile, exerciseId), note)) {
                ExerciseNotes.put(profile, exerciseId, before);
                rejected.run();
            }
        });
    }
}
