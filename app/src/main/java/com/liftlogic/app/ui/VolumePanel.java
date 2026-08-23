package com.liftlogic.app.ui;

import android.view.View;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics.Bucket;
import com.liftlogic.app.core.engine.ProgressAnalytics.Granularity;
import com.liftlogic.app.core.engine.ProgressAnalytics.Range;
import com.liftlogic.app.core.engine.ProgressAnalytics.Tonnage;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.Week;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProgressFilters;
import com.liftlogic.app.ui.views.BarChartView;
import com.liftlogic.app.ui.views.SegmentedView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Bars per week or month, and the muscles of the chosen bar. */
final class VolumePanel {
    private final BaseActivity activity;
    private final View root;
    private final ProgressFilters filters;
    private final BarChartView volumeChart;
    private final MuscleSets muscles;
    private List<Bucket> buckets = new ArrayList<>();
    private int selected = -1;
    private String shownBarsKey = "";

    VolumePanel(BaseActivity activity, View root, ProgressFilters filters) {
        this.activity = activity;
        this.root = root;
        this.filters = filters;
        SegmentedView mode = root.findViewById(R.id.volumeMode);
        mode.setOptions(Arrays.asList(activity.getString(R.string.rd_metric_sets), activity.getString(R.string.rd_tonnage)));
        mode.select(filters.tonnageMode() ? 1 : 0);
        mode.setListener(index -> {
            filters.tonnageMode(index == 1);
            render();
        });
        volumeChart = root.findViewById(R.id.volumeChart);
        volumeChart.setListener(index -> {
            selected = index;
            showBucket();
        });
        muscles = new MuscleSets(activity, root.findViewById(R.id.muscleBars), root.findViewById(R.id.muscleEmpty),
                this::render);
        root.findViewById(R.id.volumeHow).setOnClickListener(view -> explainVolume());
    }

    private Range range() {
        return ProgressAnalytics.range(filters.period(), LocalDate.now().toEpochDay(), AppData.get().finishedWorkouts(),
                ZoneId.systemDefault());
    }

    void render() {
        PeriodChoice.bind(root.findViewById(R.id.volumePeriod), filters, () -> {
            // Another period: the newest bar is chosen again.
            selected = -1;
            render();
        });
        ZoneId zone = ZoneId.systemDefault();
        Range range = range();
        Granularity granularity = ProgressAnalytics.volumeGranularity(range);
        long today = LocalDate.now().toEpochDay();
        buckets = ProgressAnalytics.buckets(AppData.get().finishedWorkouts(), range, granularity,
                AppLanguage.firstDay(), today, zone);
        if (selected < 0 || selected >= buckets.size()) {
            selected = buckets.size() - 1;
        }
        boolean tonnage = filters.tonnageMode();
        boolean crossesYears = LocalDate.ofEpochDay(range.from).getYear() != LocalDate.ofEpochDay(range.to).getYear();
        List<BarChartView.Bar> bars = new ArrayList<>();
        for (Bucket bucket : buckets) {
            Tonnage totals = bucket.tonnage();
            double value = tonnage ? WeightUnits.display(totals.kilograms) : totals.sets;
            String spoken = bucketName(bucket, granularity) + ", " + (tonnage
                    ? ProgressText.tonnageValue(activity, totals.kilograms)
                    : activity.getResources().getQuantityString(R.plurals.planned_sets, totals.sets, totals.sets));
            bars.add(new BarChartView.Bar((float) value,
                    ProgressText.axis(bucket.from, granularity, crossesYears && buckets.size() <= 6),
                    bucket.toDate, spoken));
        }
        String key = filters.period() + (tonnage ? "t" : "s");
        volumeChart.setData(bars, value -> tonnage ? compact(value) : ProgressText.oneDecimal(value),
                selected, key.equals(shownBarsKey));
        shownBarsKey = key;
        showBucket();
    }

    /** "12k" for a tight axis. */
    private static String compact(float value) {
        return value >= 1000 ? ProgressText.oneDecimal(value / 1000f) + "k" : ProgressText.whole(value);
    }

    private String bucketName(Bucket bucket, Granularity granularity) {
        String dates = ProgressText.range(bucket.from, bucket.to);
        if (bucket.toDate) {
            return activity.getString(granularity == Granularity.WEEK ? R.string.rd_week_to_date : R.string.rd_month_to_date)
                    + " · " + dates;
        }
        return dates;
    }

    private void showBucket() {
        if (selected < 0 || selected >= buckets.size()) {
            return;
        }
        Bucket bucket = buckets.get(selected);
        Tonnage totals = bucket.tonnage();
        Granularity granularity = ProgressAnalytics.volumeGranularity(range());
        boolean tonnage = filters.tonnageMode();
        ((TextView) root.findViewById(R.id.volumeValue)).setText(tonnage
                ? ProgressText.tonnage(activity, totals)
                : activity.getResources().getQuantityString(R.plurals.planned_sets, totals.sets, totals.sets));
        ((TextView) root.findViewById(R.id.volumeCaption)).setText(bucketName(bucket, granularity));

        TextView note = root.findViewById(R.id.volumeNote);
        String text = null;
        if (tonnage && totals.isPartial()) {
            text = activity.getResources().getQuantityString(R.plurals.rd_sets_without_load,
                    totals.uncountedSets(), totals.uncountedSets());
        } else if (bucket.toDate && granularity == Granularity.WEEK) {
            Tonnage earlier = ProgressAnalytics.sameDaysLastWeek(AppData.get().getWorkouts(), weekStart(bucket),
                    bucket.to, ZoneId.systemDefault());
            text = tonnage
                    ? activity.getString(R.string.rd_same_days_last_week, ProgressText.tonnage(activity, earlier))
                    : activity.getString(R.string.rd_same_days_last_week,
                    activity.getResources().getQuantityString(R.plurals.planned_sets, earlier.sets, earlier.sets));
        }
        note.setVisibility(text == null ? View.GONE : View.VISIBLE);
        note.setText(text);
        boolean weekly = granularity == Granularity.WEEK;
        muscles.show(bucket.workouts, weekly, ProgressText.range(bucket.from, bucket.to));
        ((TextView) root.findViewById(R.id.muscleHint)).setText(weekly
                ? R.string.rd_muscle_hint_week : R.string.rd_muscle_hint);
    }

    /** The real first day of the running week, also when the period cuts it. */
    private long weekStart(Bucket bucket) {
        return Week.start(LocalDate.ofEpochDay(bucket.to), AppLanguage.firstDay()).toEpochDay();
    }

    private void explainVolume() {
        int unknown = 0;
        if (selected >= 0 && selected < buckets.size()) {
            unknown = buckets.get(selected).tonnage().unknownTypeSets;
        }
        String body = activity.getString(R.string.rd_volume_rules);
        if (unknown > 0) {
            body += "\n\n" + activity.getResources().getQuantityString(R.plurals.rd_unknown_type, unknown, unknown);
        }
        MetricSheet.show(activity, activity.getString(R.string.rd_how_calculated), body, null, null);
    }
}
