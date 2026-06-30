package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.ProgressAnalytics.LoggedExercise;
import com.liftlogic.app.core.engine.ProgressAnalytics.Metric;
import com.liftlogic.app.core.engine.ProgressAnalytics.SessionResult;
import com.liftlogic.app.data.AppData;

import java.time.ZoneId;
import java.util.List;

/** The last result of an exercise in words, the same in every list of trained exercises. */
final class LastResult {
    /** "100 kg × 5 · 22 Dec". */
    final String line;
    /** "New record", "+2.5 kg since the workout before", or null when there is nothing to compare. */
    final String change;
    final List<SessionResult> results;

    private LastResult(String line, String change, List<SessionResult> results) {
        this.line = line;
        this.change = change;
        this.results = results;
    }

    static LastResult of(Context context, LoggedExercise item) {
        Metric metric = ProgressAnalytics.metricsFor(item.exercise).get(0);
        List<SessionResult> results = ProgressAnalytics.sessions(AppData.get().finishedWorkouts(), item.exercise, metric,
                ZoneId.systemDefault());
        if (results.isEmpty()) {
            return new LastResult(ProgressText.dayWithYear(item.lastDay), null, results);
        }
        SessionResult last = results.get(results.size() - 1);
        String value = last.set != null ? ProgressText.setValue(context, last.set)
                : ProgressText.metricValue(context, metric, last.value);
        return new LastResult(value + " · " + ProgressText.day(last.day), change(context, metric, results), results);
    }

    private static String change(Context context, Metric metric, List<SessionResult> results) {
        boolean record = !AppData.get().historyMayBeIncomplete() && ProgressAnalytics.recordWorkoutIds(results)
                .contains(results.get(results.size() - 1).workout.getId());
        if (record) {
            return context.getString(R.string.set_record);
        }
        Double change = ProgressAnalytics.changeFromPrevious(results);
        return change == null || change == 0 ? null : context.getString(R.string.result_change,
                ProgressText.metricName(context, metric), ProgressText.metricChange(context, metric, change));
    }
}
