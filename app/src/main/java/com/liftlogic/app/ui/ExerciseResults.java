package com.liftlogic.app.ui;

import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ExerciseSummary;
import com.liftlogic.app.core.engine.ProgressAnalytics.Metric;
import com.liftlogic.app.core.engine.ProgressAnalytics.SessionResult;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProgressFilters;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * "My results" on the screen of an exercise: one row with the best set, and behind it the chart,
 * the comparison with an earlier workout and the list of workouts.
 */
final class ExerciseResults {
    private static final int SESSIONS_SHOWN = 10;

    private final BaseActivity screen;
    private final Exercise exercise;
    private final ProgressFilters filters;
    private final ExerciseChartPanel panel;
    private boolean showAllSessions;
    private boolean open;

    ExerciseResults(BaseActivity screen, Exercise exercise, boolean open) {
        this.screen = screen;
        this.exercise = exercise;
        this.open = open;
        filters = new ProgressFilters(screen);
        panel = new ExerciseChartPanel(screen, screen.findViewById(R.id.metricChart), filters, this::render);
        panel.setExerciseChooser(null);
    }

    boolean isOpen() {
        return open;
    }

    /** Brings the row to the top of the screen, once the layout knows where it is. */
    void scrollTo() {
        View results = screen.findViewById(R.id.statsSection);
        results.post(() -> {
            NestedScrollView scroll = screen.findViewById(R.id.detailScroll);
            View sections = screen.findViewById(R.id.detailSections);
            scroll.scrollTo(0, sections.getTop() + results.getTop());
        });
    }

    void render() {
        ZoneId zone = ZoneId.systemDefault();
        List<Workout> finished = AppData.get().finishedWorkouts();
        List<SessionResult> sessions = ProgressAnalytics.sessions(finished, exercise, Metric.SETS, zone);
        boolean hasHistory = !sessions.isEmpty();
        renderResultsRow(finished, hasHistory, zone);
        screen.findViewById(R.id.statsBody).setVisibility(hasHistory && open ? View.VISIBLE : View.GONE);
        if (!hasHistory || !open) {
            return;
        }
        panel.bind(exercise);

        LinearLayout holder = screen.findViewById(R.id.statsRows);
        holder.removeAllViews();
        renderSummary(holder, finished, zone);
        Metric main = ProgressAnalytics.metricsFor(exercise).get(0);
        List<SessionResult> results = ProgressAnalytics.sessions(finished, exercise, main, zone);
        if (!results.isEmpty()) {
            SessionResult best = ProgressAnalytics.best(results);
            SessionResult latest = results.get(results.size() - 1);
            Rows.section(holder, screen.getString(R.string.rd_key_sets));
            LinearLayout group = Rows.group(holder);
            addSetRow(group, R.string.rd_best_set, best, main);
            addSetRow(group, R.string.rd_latest_set, latest, main);
        }

        Rows.section(holder, screen.getString(R.string.rd_sessions));
        LinearLayout list = Rows.group(holder);
        List<SessionResult> newestFirst = new ArrayList<>(sessions);
        Collections.reverse(newestFirst);
        int shown = showAllSessions ? newestFirst.size() : Math.min(SESSIONS_SHOWN, newestFirst.size());
        for (int i = 0; i < shown; i++) {
            addSessionRow(list, newestFirst.get(i));
        }
        if (shown < newestFirst.size()) {
            Rows.add(list, 0, screen.getString(R.string.rd_show_all_sessions, newestFirst.size()), null, null, () -> {
                showAllSessions = true;
                render();
            });
        }
    }

    /** "My results, best 100 kg x 5". A tap opens the chart, the comparison and the workouts below it. */
    private void renderResultsRow(List<Workout> finished, boolean hasHistory, ZoneId zone) {
        FrameLayout holder = screen.findViewById(R.id.resultsRow);
        holder.removeAllViews();
        List<SessionResult> results = ProgressAnalytics.sessions(finished, exercise,
                ProgressAnalytics.metricsFor(exercise).get(0), zone);
        SessionResult best = results.isEmpty() ? null : ProgressAnalytics.best(results);
        String value = best == null || best.set == null ? null
                : screen.getString(R.string.ux_best_value, ProgressText.setValue(screen, best.set));
        View row = Rows.add(Rows.group(holder), 0, screen.getString(R.string.ux_my_results), null,
                hasHistory ? value : screen.getString(R.string.ux_no_results), !hasHistory ? null : () -> {
                    open = !open;
                    render();
                    if (open) {
                        scrollTo();
                    }
                });
        if (hasHistory) {
            row.findViewById(R.id.rowChevron).setRotation(open ? -90 : 90);
            ViewCompat.setStateDescription(row, screen.getString(open ? R.string.gx_expanded : R.string.gx_collapsed));
        }
    }

    /**
     * What changed for this exact exercise in the chosen period, from logged working sets
     * only, each line traceable to a real workout. A change is claimed only at the same reps.
     */
    private void renderSummary(LinearLayout holder, List<Workout> finished, ZoneId zone) {
        long today = LocalDate.now().toEpochDay();
        ProgressAnalytics.Range range = ProgressAnalytics.range(filters.period(), today, finished, zone);
        boolean weighted = exercise.isWeighted();
        ExerciseSummary summary = ExerciseSummary.of(
                finished, exercise.getId(), weighted, range.from, range.to, zone);
        Rows.section(holder, screen.getString(R.string.gx_stats_summary, ProgressText.range(range.from, range.to)));
        LinearLayout group = Rows.group(holder);
        Rows.add(group, 0, screen.getString(R.string.gx_stats_sessions),
                screen.getString(R.string.gx_stats_sessions_hint), String.valueOf(summary.sessions), null);
        if (summary.state == ExerciseSummary.State.NONE) {
            Rows.add(group, 0, screen.getString(R.string.gx_stats_none_in_period), null, null, null);
        } else {
            Workout latestWorkout = summary.latestWorkout;
            final View[] latestRow = new View[1];
            latestRow[0] = Rows.add(group, 0, screen.getString(R.string.gx_stats_latest),
                    ProgressText.dayWithYear(summary.latestDay), ProgressText.setValue(screen, summary.latestTop),
                    () -> SessionSheet.show(screen, latestWorkout, this::render, latestRow[0]));
            addChange(group, summary, weighted);
            if (summary.best != null && summary.sessions > 1) {
                Rows.add(group, 0, screen.getString(R.string.gx_stats_best_in_period), ProgressText.dayWithYear(summary.bestDay),
                        ProgressText.setValue(screen, summary.best), null);
            }
        }
        addSource(holder);
    }

    /** The latest workout against an earlier one, only when the reps are the same. */
    private void addChange(LinearLayout group, ExerciseSummary summary, boolean weighted) {
        Metric changeMetric = weighted ? Metric.TOP_WEIGHT : Metric.BEST_REPS;
        switch (summary.state) {
            case FIRST:
                Rows.add(group, 0, screen.getString(R.string.gx_stats_first),
                        screen.getString(R.string.gx_stats_first_hint), null, null);
                break;
            case COMPARED:
                Workout previousWorkout = summary.previousWorkout;
                String title = weighted
                        ? screen.getString(R.string.gx_stats_change_at_reps, summary.latestTop.getReps())
                        : screen.getString(R.string.gx_stats_change_reps);
                String detail = screen.getString(R.string.gx_stats_vs, ProgressText.setValue(screen, summary.latestTop),
                        ProgressText.day(summary.latestDay), ProgressText.setValue(screen, summary.previousTop),
                        ProgressText.day(summary.previousDay));
                String value = summary.change == 0 ? screen.getString(R.string.gx_stats_same)
                        : ProgressText.metricChange(screen, changeMetric, summary.change);
                final View[] changeRow = new View[1];
                changeRow[0] = Rows.add(group, 0, title, detail, value,
                        () -> SessionSheet.show(screen, previousWorkout, this::render, changeRow[0]));
                break;
            default:
                Rows.add(group, 0, weighted
                                ? screen.getString(R.string.gx_stats_no_same_reps, summary.latestTop.getReps())
                                : screen.getString(R.string.gx_stats_no_comparison),
                        screen.getString(R.string.gx_stats_no_same_reps_hint), null, null);
                break;
        }
    }

    /** Where the numbers come from, and what the logged load means for this exercise. */
    private void addSource(LinearLayout holder) {
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        String source = screen.getString(R.string.gx_stats_source);
        if (info != null && info.load != null) {
            source += " " + screen.getString(R.string.gx_stats_load, Labels.of(screen, info.load));
        }
        AppData.SyncState sync = AppData.get().syncState();
        if (sync != AppData.SyncState.SYNCED) {
            source += " " + screen.getString(sync == AppData.SyncState.REFRESHING
                    ? R.string.rd_sync_updating : R.string.rd_sync_saved);
        }
        TextView note = PageUi.text(screen, source, R.style.Text_Secondary);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(screen, 8);
        holder.addView(note, params);
    }

    private void addSetRow(LinearLayout group, int label, SessionResult result, Metric metric) {
        String value = result.set != null ? ProgressText.setValue(screen, result.set)
                : ProgressText.metricValue(screen, metric, result.value);
        final View[] row = new View[1];
        row[0] = Rows.add(group, 0, screen.getString(label),
                ProgressText.metricName(screen, metric) + " " + ProgressText.metricValue(screen, metric, result.value)
                        + " · " + ProgressText.dayWithYear(result.day),
                value, () -> SessionSheet.show(screen, result.workout, this::render, row[0]));
    }

    private void addSessionRow(LinearLayout group, SessionResult session) {
        int sets = (int) session.value;
        String top = topSet(session.workout);
        final View[] row = new View[1];
        row[0] = Rows.add(group, 0, Formats.date(session.workout.getDateMillis()),
                screen.getResources().getQuantityString(R.plurals.planned_sets, sets, sets), top,
                () -> SessionSheet.show(screen, session.workout, this::render, row[0]));
    }

    /** The heaviest set of this exercise in the workout, or the one with the most reps. */
    private String topSet(Workout workout) {
        Metric metric = exercise.isWeighted() ? Metric.TOP_WEIGHT : Metric.BEST_REPS;
        List<SessionResult> one = ProgressAnalytics.sessions(Collections.singletonList(workout), exercise, metric,
                ZoneId.systemDefault());
        return one.isEmpty() || one.get(0).set == null ? null : ProgressText.setValue(screen, one.get(0).set);
    }
}
