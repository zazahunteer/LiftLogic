package com.liftlogic.app.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.model.Workout;

import java.util.Collections;

/** A finished workout as a row. The history, the charts and Today all use this one. */
final class WorkoutRows {

    private WorkoutRows() {
    }

    /** @param changed runs after the workout was changed or deleted */
    static View add(BaseActivity activity, LinearLayout group, Workout workout, Runnable changed) {
        ProgressAnalytics.Tonnage totals = ProgressAnalytics.tonnage(Collections.singletonList(workout));
        String sets = activity.getResources().getQuantityString(R.plurals.planned_sets, totals.sets, totals.sets);
        View[] row = new View[1];
        row[0] = Rows.add(group, 0, Formats.sessionName(activity, workout),
                Formats.date(workout.getDateMillis()) + " · " + sets + ShortSheet.mark(activity, workout),
                ProgressText.tonnage(activity, totals),
                () -> SessionSheet.show(activity, workout, changed, row[0]));
        return row[0];
    }
}
