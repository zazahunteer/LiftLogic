package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.UserProfile;

/** The user's own short note on an exercise, "Rack on 6, pinky on the ring". The profile keeps one for each. */
public final class ExerciseNotes {
    public static final int LONGEST = 200;

    private ExerciseNotes() {
    }

    /** The note of exactly this exercise, or null. A replacement never shows the note of what it stands in for. */
    public static String of(UserProfile profile, String exerciseId) {
        return clean(profile.getExerciseNotes().get(exerciseId));
    }

    /** What is kept of a typed text: lines stay, empty edges go. Null when nothing is left. */
    public static String clean(String typed) {
        String text = typed == null ? "" : typed.replace("\r\n", "\n").trim();
        if (text.length() > LONGEST) {
            // A sign like an emoji takes two places. Half of it is no sign.
            int end = Character.isHighSurrogate(text.charAt(LONGEST - 1)) ? LONGEST - 1 : LONGEST;
            text = text.substring(0, end).trim();
        }
        return text.isEmpty() ? null : text;
    }

    /** Changes the profile in memory. Null takes the note away. */
    public static void put(UserProfile profile, String exerciseId, String note) {
        if (note == null) {
            profile.getExerciseNotes().remove(exerciseId);
        } else {
            profile.getExerciseNotes().put(exerciseId, note);
        }
    }
}
