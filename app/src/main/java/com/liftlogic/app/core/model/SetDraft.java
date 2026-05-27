package com.liftlogic.app.core.model;

import java.util.UUID;

/** A set that is still open on the workout screen. A number is kept here only when the user changed it. */
public final class SetDraft {
    /** The reps left were not answered. */
    public static final int NO_RIR = -1;

    /** The id the logged set gets, so a second tap or a rebuilt screen never saves it twice. */
    private String id = UUID.randomUUID().toString();
    private Double weight;
    private Integer reps;
    private int rir = NO_RIR;
    private String type = SetEntry.TYPE_WORK;
    private boolean added;

    public String getId() {
        return id;
    }

    /** In kilograms, or null while the suggestion counts. */
    public Double getWeight() {
        return weight;
    }

    public void setWeight(Double weight) {
        this.weight = weight;
    }

    /** Null while the suggestion counts. */
    public Integer getReps() {
        return reps;
    }

    public void setReps(Integer reps) {
        this.reps = reps;
    }

    public int getRir() {
        return rir;
    }

    public void setRir(int rir) {
        this.rir = rir;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    /** True when the user asked for one more set than the plan has. */
    public boolean isAdded() {
        return added;
    }

    public void setAdded(boolean added) {
        this.added = added;
    }

    /** True for a set the plan counts: not a warm-up and not a drop set. */
    public boolean fillsPlan() {
        return !SetEntry.TYPE_WARMUP.equals(type) && !SetEntry.TYPE_DROP.equals(type);
    }

    /** True when it still is exactly what the plan suggests. */
    public boolean isUntouched() {
        return weight == null && reps == null && rir == NO_RIR && SetEntry.TYPE_WORK.equals(type);
    }
}
