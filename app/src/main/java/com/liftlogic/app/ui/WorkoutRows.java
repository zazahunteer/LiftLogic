package com.liftlogic.app.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.liftlogic.app.core.model.Workout;

/** A finished workout as a row. The history, the charts and Today all use this one. */
final class WorkoutRows {

    private WorkoutRows() {
    }

    /** @param changed runs after the workout was changed or deleted */
    static View add(BaseActivity activity, LinearLayout group, Workout workout, Runnable changed) {
        View[] row = new View[1];
        return row[0];
    }
}
