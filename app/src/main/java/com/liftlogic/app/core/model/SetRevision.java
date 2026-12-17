package com.liftlogic.app.core.model;

import com.liftlogic.app.core.engine.WorkoutMerge;

/** Audit value only: earlier edits never count as performed sets. */
public class SetRevision {
    public String key, versionId, type, note;
    public double weight;
    public int reps, rir;
    public long timeMillis;
    public Boolean effortRecorded;

    public SetRevision() {
    }

    public static SetRevision of(SetEntry s) {
        SetRevision r = new SetRevision();
        r.key = WorkoutMerge.key(s);
        r.versionId = s.getVersionId();
        r.weight = s.getWeight();
        r.reps = s.getReps();
        r.rir = s.getRir();
        r.timeMillis = s.getTimeMillis();
        r.effortRecorded = s.getEffortRecorded();
        r.type = s.getType();
        r.note = s.getNote();
        return r;
    }
}
