package com.liftlogic.app.core.model;

/**
 * Days without training that the user planned: a trip, exams, an illness. Saved inside the profile. The reason
 * is not asked and not saved. The names of the fields are saved and must not change.
 */
public class TrainingPause {
    /** The first and the last day, both belong to the pause. Days since 1970-01-01. */
    private long fromEpochDay;
    private long toEpochDay;

    /** Empty constructor, Firestore needs it to build the object. */
    public TrainingPause() {
    }

    public TrainingPause(long fromEpochDay, long toEpochDay) {
        this.fromEpochDay = fromEpochDay;
        this.toEpochDay = toEpochDay;
    }

    public long getFromEpochDay() {
        return fromEpochDay;
    }

    public void setFromEpochDay(long fromEpochDay) {
        this.fromEpochDay = fromEpochDay;
    }

    public long getToEpochDay() {
        return toEpochDay;
    }

    public void setToEpochDay(long toEpochDay) {
        this.toEpochDay = toEpochDay;
    }
}
