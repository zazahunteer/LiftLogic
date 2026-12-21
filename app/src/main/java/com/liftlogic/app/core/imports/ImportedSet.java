package com.liftlogic.app.core.imports;

import java.time.LocalDateTime;

/** One set as the file of another app has it. */
public final class ImportedSet {
    /** Noon when the file has only the day. */
    LocalDateTime start;
    boolean timeKnown;
    String workout;
    int workoutSeconds;
    /** The name in the file, or the id when the file was made by LiftLogic. */
    String exercise;
    /** Only in a file of LiftLogic. */
    String exerciseId;
    /** One of the TYPE_ names of SetEntry. */
    String type;
    /** In the unit of the file, 0 for bodyweight. */
    double weight;
    /** Null when the file does not say it. */
    Boolean pounds;
    int reps;
    /** Reps in reserve, or -1 when the file does not have them. */
    int inReserve = -1;
    String note;

    ImportedSet() {
    }

    public String getExercise() {
        return exercise;
    }
}
