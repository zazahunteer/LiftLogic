package com.liftlogic.app.ui;

import com.liftlogic.app.core.engine.TargetBasis;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Prescription;

/**
 * One card of the workout screen: an exercise and its target for today.
 */
public class WorkoutRow {

    public final Exercise exercise;
    public final Prescription target;
    /** A replacement note ("Replaces Barbell Squat", "Replaced · 2 sets logged"), or null. */
    public final String note;
    /** The line about a painful place this exercise loads, or null. */
    public final String painMark;

    /** The session the target was made from, or null. */
    public final TargetBasis basis;

    public WorkoutRow(Exercise exercise, Prescription target, TargetBasis basis, String note, String painMark) {
        this.exercise = exercise;
        this.target = target;
        this.basis = basis;
        this.note = note;
        this.painMark = painMark;
    }
}
