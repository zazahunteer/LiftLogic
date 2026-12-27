package com.liftlogic.app.ui;

import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ChartFall;
import com.liftlogic.app.core.engine.ProgressAnalytics.ChartPoint;
import com.liftlogic.app.core.engine.ProgressAnalytics.Granularity;
import com.liftlogic.app.core.engine.ProgressAnalytics.Metric;
import com.liftlogic.app.core.engine.ProgressAnalytics.Period;
import com.liftlogic.app.core.engine.ProgressAnalytics.Range;
import com.liftlogic.app.core.engine.ProgressAnalytics.SessionResult;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.TimeAgo;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProgressFilters;
import com.liftlogic.app.ui.views.LineChartView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Fills the chart of one exercise: a large number, what became of it in plain
 * words, the set behind it, and two small buttons for the period and for what is
 * measured. Progress and the exercise details share this code.
 */
public final class ExerciseChartPanel {

    /** Tells the screen that another period was chosen here. */
    public interface Host {
        void onPeriodChanged();
    }

    private final BaseActivity activity;
    private final ProgressFilters filters;
    private final Host host;
    private final View root;
    private final TextView name;
    private final Button period;
    private final Button metricButton;
    private final TextView value;
    private final TextView record;
    private final TextView caption;
    private final TextView change;
    private final LineChartView chart;
    private final TextView empty;
    private final Button widen;
    private final Button how;
    private final Button open;

    private Exercise exercise;
    private Metric metric;
    private List<Metric> metrics = new ArrayList<>();
    private List<SessionResult> results = new ArrayList<>();
    private List<ChartPoint> points = new ArrayList<>();
    private Set<String> records;
    private Granularity granularity = Granularity.DAY;

    public ExerciseChartPanel(BaseActivity activity, View root, ProgressFilters filters, Host host) {
        this.activity = activity;
        this.root = root;
        this.filters = filters;
        this.host = host;
        name = root.findViewById(R.id.chartExerciseName);
        period = root.findViewById(R.id.chartPeriod);
        metricButton = root.findViewById(R.id.chartMetric);
        value = root.findViewById(R.id.chartValue);
        record = root.findViewById(R.id.chartRecord);
        caption = root.findViewById(R.id.chartCaption);
        change = root.findViewById(R.id.chartChange);
        chart = root.findViewById(R.id.chart);
        empty = root.findViewById(R.id.chartEmpty);
        widen = root.findViewById(R.id.chartWiden);
        how = root.findViewById(R.id.chartHow);
        open = root.findViewById(R.id.chartOpen);

        metricButton.setOnClickListener(view -> chooseMetric());
        chart.setListener(index -> showPoint(index, true));
        how.setOnClickListener(view -> MetricSheet.show(activity,
                ProgressText.metricName(activity, metric), ProgressText.metricRule(activity, metric), null, null));
        open.setOnClickListener(view -> openSelected());
        widen.setOnClickListener(view -> {
            filters.period(Period.ALL);
            host.onPeriodChanged();
        });
    }

    /** A tap on the name and the number opens the list of exercises. Null when the screen is about one exercise. */
    public void setExerciseChooser(@Nullable Runnable chooser) {
        name.setVisibility(chooser == null ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.chartChoose).setVisibility(chooser == null ? View.GONE : View.VISIBLE);
        View head = root.findViewById(R.id.chartExercise);
        if (chooser != null) {
            head.setBackgroundResource(PageUi.ripple(activity));
            head.setOnClickListener(view -> chooser.run());
            Spoken.clickLabel(head, R.string.chart_choose_spoken);
        }
    }

    public void bind(Exercise newExercise) {
        boolean changed = exercise == null || !exercise.getId().equals(newExercise.getId());
        exercise = newExercise;
        name.setText(ExerciseWords.name(activity, exercise));
        metrics = ProgressAnalytics.metricsFor(exercise);
        Metric saved = filters.metric();
        metric = saved != null && metrics.contains(saved) ? saved : metrics.get(0);
        PeriodChoice.bind(period, filters, host::onPeriodChanged);
        render(changed);
    }

    private void chooseMetric() {
        String[] names = new String[metrics.size()];
        String[] rules = new String[metrics.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = ProgressText.metricName(activity, metrics.get(i));
            rules[i] = ProgressText.metricRule(activity, metrics.get(i));
        }
        ChoiceSheet.show(activity, activity.getString(R.string.chart_metric_title), null, names, rules,
                metrics.indexOf(metric), 0, choice -> {
                    metric = metrics.get(choice);
                    filters.metric(metric);
                    render(true);
                });
    }

    private void render(boolean fade) {
        ZoneId zone = ZoneId.systemDefault();
        List<Workout> finished = AppData.get().finishedWorkouts();
        long today = LocalDate.now().toEpochDay();
        String metricName = ProgressText.metricName(activity, metric);
        metricButton.setText(metricName);
        metricButton.setContentDescription(activity.getString(R.string.chart_metric_choose, metricName));
        Range range = ProgressAnalytics.range(filters.period(), today, finished, zone);
        DayOfWeek firstDay = AppLanguage.firstDay();
        granularity = ProgressAnalytics.granularity(range);
        results = ProgressAnalytics.sessions(finished, exercise, metric, zone);
        records = AppData.get().historyMayBeIncomplete() ? null : ProgressAnalytics.recordWorkoutIds(results);
        points = ProgressAnalytics.points(results, metric, range, granularity, firstDay);

        boolean hasPoints = !points.isEmpty();
        chart.setVisibility(hasPoints ? View.VISIBLE : View.GONE);
        open.setVisibility(hasPoints ? View.VISIBLE : View.GONE);
        empty.setVisibility(hasPoints ? View.GONE : View.VISIBLE);
        widen.setVisibility(!hasPoints && !results.isEmpty() && filters.period() != Period.ALL ? View.VISIBLE : View.GONE);
        if (!hasPoints) {
            renderEmpty();
            return;
        }

        List<LineChartView.Point> chartPoints = new ArrayList<>();
        for (ChartPoint point : points) {
            chartPoints.add(new LineChartView.Point(point.day, point.sessions.get(0).day, point.lastDay,
                    (float) displayed(point.value), point.connected, describe(point)));
        }
        chart.setData(chartPoints, new LineChartView.Labels() {
            @Override
            public String value(float axisValue) {
                return ProgressText.oneDecimal(axisValue);
            }

            @Override
            public String day(long day) {
                return ProgressText.day(day);
            }
        });
        if (fade) {
            Motion.fadeIn(chart);
        }
        showPoint(points.size() - 1, false);
    }

    private void renderEmpty() {
        record.setVisibility(View.GONE);
        change.setVisibility(View.GONE);
        if (results.isEmpty()) {
            value.setText(R.string.rd_no_value);
            caption.setText(ProgressText.metricName(activity, metric));
            empty.setText(metric == Metric.ESTIMATED_MAX || metric == Metric.TOP_WEIGHT || metric == Metric.VOLUME
                    ? R.string.rd_no_load_records : R.string.rd_no_valid_records);
        } else {
            SessionResult latest = results.get(results.size() - 1);
            value.setText(ProgressText.metricValue(activity, metric, latest.value));
            caption.setText(activity.getString(R.string.rd_latest_on, ProgressText.dayWithYear(latest.day)));
            empty.setText(R.string.rd_none_in_period);
        }
    }

    /** Kilograms become the unit on screen only here. Reps and set counts have no unit to convert. */
    private double displayed(double raw) {
        return metric == Metric.ESTIMATED_MAX || metric == Metric.TOP_WEIGHT || metric == Metric.VOLUME
                ? WeightUnits.display(raw) : raw;
    }

    private String describe(ChartPoint point) {
        String text = when(point) + ", " + ProgressText.metricName(activity, metric) + " "
                + ProgressText.metricValue(activity, metric, point.value);
        if (point.source.set != null) {
            text += ", " + ProgressText.setValue(activity, point.source.set);
        }
        return text;
    }

    private String when(ChartPoint point) {
        if (granularity == Granularity.DAY) {
            return ProgressText.range(point.day, point.day);
        }
        return ProgressText.range(point.sessions.get(0).day, point.lastDay);
    }

    /** @param tapped true for a point the user chose: it is compared with the workout before it */
    private void showPoint(int index, boolean tapped) {
        if (index < 0 || index >= points.size()) {
            return;
        }
        ChartPoint point = points.get(index);
        value.setText(ProgressText.metricValue(activity, metric, point.value));
        boolean isRecord = records != null && granularity == Granularity.DAY
                && records.contains(point.source.workout.getId());
        record.setVisibility(isRecord ? View.VISIBLE : View.GONE);

        String line = when(point);
        if (point.source.set != null) {
            line += " · " + ProgressText.setValue(activity, point.source.set);
        }
        if (point.sessions.size() > 1) {
            line += " · " + activity.getResources().getQuantityString(R.plurals.ux_completed_workouts,
                    point.sessions.size(), point.sessions.size());
        }
        if (point.source.partial) {
            line += " · " + activity.getString(R.string.rd_partial);
        }
        caption.setText(line);

        String fall = tapped ? null : fallAtTheEnd();
        String words = tapped ? sincePrevious(point) : fall != null ? fall : sinceStart();
        change.setVisibility(words == null ? View.GONE : View.VISIBLE);
        change.setText(words);
    }

    /** "29 kg less than on 21 Dec", or null when the last point is not clearly lower than the one before it. */
    @Nullable
    private String fallAtTheEnd() {
        ChartPoint before = ChartFall.from(points, metric, granularity, LocalDate.now().toEpochDay());
        if (before == null) {
            return null;
        }
        String size = ProgressText.metricValue(activity, metric, before.value - points.get(points.size() - 1).value);
        return ChartFall.isTotal(metric, granularity) ? activity.getString(R.string.chart_less_in, size, when(before))
                : activity.getString(R.string.chart_less_on, size, ProgressText.day(before.source.day));
    }

    /** "5 kg more than 12 weeks ago": the last point against the first one of the period. */
    @Nullable
    private String sinceStart() {
        ChartPoint first = points.get(0);
        ChartPoint last = points.get(points.size() - 1);
        long days = last.source.day - first.source.day;
        if (points.size() < 2 || days < 1) {
            return null;
        }
        // Counted from today, because that is what "ago" means.
        String ago = ago(TimeAgo.of(LocalDate.now().toEpochDay() - first.source.day));
        double more = last.value - first.value;
        String size = ProgressText.metricValue(activity, metric, Math.abs(more));
        if (size.equals(ProgressText.metricValue(activity, metric, 0))) {
            return activity.getString(R.string.chart_same, ago);
        }
        return activity.getString(more > 0 ? R.string.chart_more : R.string.chart_less, size, ago);
    }

    private String ago(TimeAgo time) {
        int[] words = {R.plurals.days_ago, R.plurals.weeks_ago, R.plurals.months_ago, R.plurals.years_ago};
        return Formats.count(activity, words[time.unit.ordinal()], time.count);
    }

    /** A week or month of totals has no single "previous workout" to compare with. */
    @Nullable
    private String sincePrevious(ChartPoint point) {
        SessionResult previous = granularity == Granularity.DAY
                ? ProgressAnalytics.previousOf(results, point.source.workout) : null;
        if (previous == null) {
            return null;
        }
        String was = previous.set != null ? ProgressText.setValue(activity, previous.set)
                : ProgressText.metricValue(activity, metric, previous.value);
        return activity.getString(R.string.rd_vs_previous,
                ProgressText.metricChange(activity, metric, point.source.value - previous.value),
                ProgressText.day(previous.day), was);
    }

    /** Opens the record. Several workouts on one point are listed first, each stays reachable. */
    private void openSelected() {
        int index = chart.getSelectedIndex();
        if (index < 0 || index >= points.size()) {
            return;
        }
        ChartPoint point = points.get(index);
        Runnable refresh = () -> bind(exercise);
        if (point.sessions.size() == 1) {
            SessionSheet.show(activity, point.sessions.get(0).workout, refresh, open);
            return;
        }
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        TextView title = PageUi.text(activity, when(point), R.style.Text_CardTitle);
        ViewCompat.setAccessibilityHeading(title, true);
        content.addView(title);
        LinearLayout group = Rows.group(content);
        for (SessionResult session : point.sessions) {
            WorkoutRows.add(activity, group, session.workout, refresh);
        }
        Sheets.show(activity, content, open);
    }
}
