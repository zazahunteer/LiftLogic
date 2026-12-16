package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One logged set: which exercise, how heavy, how many reps
 * and how many reps were left in reserve (RIR).
 * Saved in Firestore inside a {@link Workout}.
 * <p>
 */
public class SetEntry {

    private String versionId;
    private boolean syncConflict;
    private List<SetRevision> previousValues = new ArrayList<>();

    public String getVersionId() {
        return versionId;
    }

    public void setVersionId(String value) {
        versionId = value;
    }

    public boolean isSyncConflict() {
        return syncConflict;
    }

    public void setSyncConflict(boolean value) {
        syncConflict = value;
    }

    public List<SetRevision> getPreviousValues() {
        return previousValues;
    }

    public void setPreviousValues(List<SetRevision> value) {
        previousValues = value == null ? new ArrayList<>() : value;
    }

    private String exerciseId;
    private double weight;
    private int reps;
    /** Reps in reserve. Only means something when {@link #effortKnown()}; otherwise 0 is stored. */
    private int rir;
    private long timeMillis;
    /** A unique id, so the same set is never saved twice. Old sets have none. */
    private String id;
    /** One of the TYPE_ names below. Empty in old sets, which were all working sets. */
    private String type;
    private String note;
    private Boolean effortRecorded;

    public Boolean getEffortRecorded() {
        return effortRecorded;
    }

    public void setEffortRecorded(Boolean value) {
        effortRecorded = value;
    }

    public static final String TYPE_WORK = "WORK";
    public static final String TYPE_WARMUP = "WARMUP";
    /** Lighter reps right after a working set. Real work, but not one of the planned sets. */
    public static final String TYPE_DROP = "DROP";
    /** A working set until no more reps were possible. */
    public static final String TYPE_FAILURE = "FAILURE";

    /** Empty constructor, Firestore needs it to build the object. */
    public SetEntry() {
    }

    public SetEntry(String exerciseId, double weight, int reps, int rir, long timeMillis) {
        this.exerciseId = exerciseId;
        this.weight = weight;
        this.reps = reps;
        this.rir = rir;
        this.timeMillis = timeMillis;
        this.id = UUID.randomUUID().toString();
        this.type = TYPE_WORK;
    }

    /**
     * True when the user said how hard the set was. In sets saved before the flag
     * existed (null) the number was always entered, so it still counts.
     */
    public boolean effortKnown() {
        return !Boolean.FALSE.equals(effortRecorded);
    }

    /** The reps in reserve that may be used in formulas: 0 when the user did not answer. */
    public int repsInReserve() {
        return effortKnown() ? rir : 0;
    }

    /** False for a warm-up set. Warm-ups are shown, but never counted as training volume. */
    public boolean countsAsWork() {
        return !TYPE_WARMUP.equals(type);
    }

    /** True for a set the plan asks for: a working set that is not a drop set. */
    public boolean fillsPlan() {
        return countsAsWork() && !TYPE_DROP.equals(type);
    }

    /** False for an old set saved before set types existed. It still counts as a working set. */
    public boolean hasRecordedType() {
        return type != null;
    }

    /**
     * Estimated one-rep max of this set. The reps in reserve are added,
     * as if the set was taken to failure, so easy and hard sets can be compared.
     */
    public double estimatedMax() {
        return OneRepMax.epley(weight, reps + repsInReserve());
    }

    /** The number used to compare sets: estimated max, or reps when there is no weight. */
    public double score() {
        return weight > 0 ? estimatedMax() : reps;
    }

    /** The same number without the reps in reserve: only what was really lifted. */
    public double scoreByReps() {
        return weight > 0 ? OneRepMax.epley(weight, reps) : reps;
    }

    public String getExerciseId() {
        return exerciseId;
    }

    public void setExerciseId(String exerciseId) {
        this.exerciseId = exerciseId;
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = weight;
    }

    public int getReps() {
        return reps;
    }

    public void setReps(int reps) {
        this.reps = reps;
    }

    public int getRir() {
        return rir;
    }

    public void setRir(int rir) {
        this.rir = rir;
    }

    public long getTimeMillis() {
        return timeMillis;
    }

    public void setTimeMillis(long timeMillis) {
        this.timeMillis = timeMillis;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getType() {
        return type == null ? TYPE_WORK : type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
