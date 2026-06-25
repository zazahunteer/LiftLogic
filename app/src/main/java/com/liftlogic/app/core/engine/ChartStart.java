package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.engine.ProgressAnalytics.LoggedExercise;
import com.liftlogic.app.core.engine.ProgressAnalytics.Range;

import java.util.List;

/** Which exercise the strength chart opens with. */
public final class ChartStart {
    private ChartStart() {
    }

    /**
     * @param logged  the exercises with working sets, most recent first
     * @param savedId the exercise chosen last time, or null
     * @return the saved one, else the most recent one with a result in the period, else the most recent one.
     *         Null when there is no working set at all, for example only warm-up sets
     */
    public static LoggedExercise of(List<LoggedExercise> logged, String savedId, Range range) {
        for (LoggedExercise item : logged) {
            if (item.exercise.getId().equals(savedId)) {
                return item;
            }
        }
        for (LoggedExercise item : logged) {
            if (range.contains(item.lastDay)) {
                return item;
            }
        }
        return logged.isEmpty() ? null : logged.get(0);
    }
}
