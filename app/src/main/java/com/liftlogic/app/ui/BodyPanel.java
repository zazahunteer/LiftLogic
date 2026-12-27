package com.liftlogic.app.ui;

import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyLedger;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.insight.InsightRules;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProgressFilters;
import com.liftlogic.app.data.body.BodyRepository;
import com.liftlogic.app.data.health.HealthAccess;
import com.liftlogic.app.data.body.ScaleImporter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Progress > Body: the latest reading as a large number, its chart, one button to log the next one and the
 * history. What is measured and how waits under More. Typed, imported and older readings are labelled apart.
 * A gain or a loss is never colored as good or bad.
 */
public final class BodyPanel {
    private static final int HISTORY_ROWS = 8;
    /** Opening Body syncs at most once a minute; "Sync now" in Connections is always immediate. */
    private static final long SYNC_EVERY_MILLIS = 60_000L;

    private final BaseActivity activity;
    private final LinearLayout root;
    private final ProgressFilters filters;
    private final BodySettings settings;
    private boolean allHistory;
    private boolean syncStarted;
    private long lastSyncMillis;

    public BodyPanel(BaseActivity activity, LinearLayout root, ProgressFilters filters) {
        this.activity = activity;
        this.root = root;
        this.filters = filters;
        settings = new BodySettings(activity, this::render);
    }

    /** Foreground sync of scale readings when Body opens; the screen redraws when rows arrive. */
    public void onShown() {
        BodyRepository repository = BodyRepository.get(activity);
        long now = SystemClock.elapsedRealtime();
        if (repository == null || syncStarted || !HealthAccess.isSupported() || !repository.scaleImportEnabled()
                || (lastSyncMillis > 0 && now - lastSyncMillis < SYNC_EVERY_MILLIS)) {
            return;
        }
        syncStarted = true;
        lastSyncMillis = now;
        ScaleImporter.sync(activity, repository, (outcome, count) -> syncStarted = false);
    }

    public void render() {
        root.removeAllViews();
        BodyRepository repository = BodyRepository.get(activity);
        if (repository == null || AppData.get().getProfile() == null) {
            return;
        }
        List<String> all = seriesNames(repository);
        // A series that is not followed any more and has no reading falls back to the weight.
        String series = all.contains(filters.bodySeries()) ? filters.bodySeries() : "WEIGHT";
        BodyMetric metric = metricOf(series);
        List<Measurement> readings = repository.series(series);
        Measurement latest = readings.isEmpty() ? null : BodyLedger.latest(readings, series);

        LinearLayout card = PageUi.column(activity);
        card.setBackgroundResource(R.drawable.bg_group);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.card_padding);
        card.setPadding(pad, pad, pad, pad);
        root.addView(card);
        head(card, all, series, latest);
        if (latest == null) {
            card.addView(PageUi.text(activity, activity.getString(R.string.bx_empty_text), R.style.Text_Secondary));
        } else {
            chart(card, repository, series, metric, readings.size());
        }
        MaterialButton log = PageUi.action(activity, activity.getString(metric == BodyMetric.WEIGHT
                ? R.string.body_log_weight : R.string.bx_log_measurement), true,
                () -> MeasurementSheet.open(activity, metric, this::render));
        log.setIconResource(R.drawable.ic_add);
        ((LinearLayout.LayoutParams) log.getLayoutParams()).topMargin = PageUi.dp(activity, 12);
        root.addView(log);
        if (latest != null) {
            history(readings, repository);
        }
        settings.add(root, repository, metric == BodyMetric.WEIGHT ? latest : null);
    }

    /** What the user follows, and everything that has a reading. */
    private static List<String> seriesNames(BodyRepository repository) {
        List<String> keys = new ArrayList<>();
        for (BodyMetric followed : repository.followed()) {
            if (followed.sided) {
                keys.add(followed.name() + ":L");
                keys.add(followed.name() + ":R");
            } else {
                keys.add(followed.name());
            }
        }
        for (Measurement reading : repository.all()) {
            if (!keys.contains(reading.seriesKey())) {
                keys.add(reading.seriesKey());
            }
        }
        if (!keys.contains("WEIGHT")) {
            keys.add(0, "WEIGHT");
        }
        return keys;
    }

    private static BodyMetric metricOf(String series) {
        BodyMetric metric = BodyMetric.parse(series.split(":")[0]);
        return metric == null ? BodyMetric.WEIGHT : metric;
    }

    private String label(String series) {
        String[] parts = series.split(":");
        BodyMetric metric = BodyMetric.parse(parts[0]);
        return metric == null ? series : BodyText.name(activity, metric, parts.length > 1 ? parts[1] : null);
    }

    /** The name and the large number. With more than one measurement a tap chooses another. */
    private void head(LinearLayout card, List<String> all, String series, Measurement latest) {
        View head = activity.getLayoutInflater().inflate(R.layout.view_body_head, card, false);
        ((TextView) head.findViewById(R.id.bodyName)).setText(label(series));
        ((TextView) head.findViewById(R.id.bodyValue)).setText(latest == null ? activity.getString(R.string.rd_no_value)
                : BodyText.value(activity, latest.metric, latest.value));
        head.findViewById(R.id.bodyChoose).setVisibility(all.size() > 1 ? View.VISIBLE : View.GONE);
        if (all.size() > 1) {
            head.setBackgroundResource(PageUi.ripple(activity));
            head.setOnClickListener(tapped -> choose(all, series));
            Spoken.clickLabel(head, R.string.body_choose_spoken);
        }
        card.addView(head);
        if (latest != null) {
            card.addView(line(BodyText.when(activity, latest) + " · " + BodyText.source(activity, latest),
                    R.style.Text_Secondary));
        }
    }

    private void choose(List<String> all, String series) {
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = label(all.get(i));
        }
        ChoiceSheet.show(activity, activity.getString(R.string.bx_measurements), null, names, null, all.indexOf(series), 0,
                which -> {
                    filters.bodySeries(all.get(which));
                    render();
                });
    }

    private TextView line(CharSequence text, int style) {
        TextView line = PageUi.text(activity, text, style);
        line.setPadding(0, PageUi.dp(activity, 2), 0, 0);
        return line;
    }

    private void chart(LinearLayout card, BodyRepository repository, String series, BodyMetric metric, int readings) {
        List<BodyLedger.DayValue> daily = repository.daily(series);
        boolean comparable = metric == BodyMetric.WEIGHT || metric.dimension == BodyMetric.Dimension.LENGTH;
        BodyLedger.Comparison weeks = comparable
                ? BodyLedger.compareWeeks(daily, LocalDate.now().toEpochDay()) : null;
        if (weeks != null && weeks.change != null) {
            card.addView(line(changeInWords(metric, weeks.change), R.style.Text_Body), 1);
        }
        BodyChart.add(activity, card, daily, metric, filters.bodyDays());
        if (readings == 1) {
            card.addView(line(activity.getString(R.string.bx_one_point, InsightRules.WEIGHT_MIN_DAYS_PER_WINDOW),
                    R.style.Text_Caption));
        }
        View buttons = activity.getLayoutInflater().inflate(R.layout.view_body_chart_buttons, card, false);
        PeriodChoice.bind(buttons.findViewById(R.id.bodyPeriod), BodyChart.period(filters.bodyDays()), period -> {
            filters.bodyDays(period.days);
            render();
        });
        buttons.findViewById(R.id.bodyHow).setOnClickListener(view -> new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.rd_how_calculated)
                .setMessage(explanation(repository, metric, weeks))
                .setPositiveButton(R.string.ok, null).show());
        card.addView(buttons);
    }

    /** "0.4 kg less than the week before", from the means of the two weeks. */
    private String changeInWords(BodyMetric metric, double change) {
        String size = BodyText.value(activity, metric, Math.abs(change));
        return size.equals(BodyText.value(activity, metric, 0)) ? activity.getString(R.string.body_week_same)
                : activity.getString(change > 0 ? R.string.body_week_more : R.string.body_week_less, size);
    }

    /** What the dots and the line are, and the two weeks behind the sentence under the number. */
    private String explanation(BodyRepository repository, BodyMetric metric, BodyLedger.Comparison weeks) {
        String text = activity.getString(R.string.bx_chart_details_text,
                InsightViews.source(activity, repository.preferredSource()), InsightRules.WEIGHT_MIN_DAYS_PER_WINDOW);
        if (weeks == null) {
            return text;
        }
        return text + "\n\n" + (weeks.change == null
                ? activity.getString(R.string.bx_week_unavailable, InsightRules.WEIGHT_MIN_DAYS_PER_WINDOW,
                weeks.later.measuredDays, weeks.earlier.measuredDays)
                : activity.getString(R.string.bx_week_compare, BodyText.value(activity, metric, weeks.later.mean),
                weeks.later.measuredDays, weeks.later.lengthDays(), BodyText.value(activity, metric, weeks.earlier.mean),
                weeks.earlier.measuredDays, weeks.earlier.lengthDays(), BodyText.change(activity, metric, weeks.change)));
    }

    private void history(List<Measurement> readings, BodyRepository repository) {
        Rows.section(root, activity.getString(R.string.bx_history));
        LinearLayout group = Rows.group(root);
        List<Measurement> newestFirst = new ArrayList<>(readings);
        Collections.reverse(newestFirst);
        Map<Long, String> preferred = repository.preferredFor(newestFirst.get(0).seriesKey());
        int shown = allHistory ? newestFirst.size() : Math.min(HISTORY_ROWS, newestFirst.size());
        for (Measurement reading : newestFirst.subList(0, shown)) {
            String details = BodyText.when(activity, reading) + " · " + BodyText.source(activity, reading)
                    + (reading.id.equals(preferred.get(reading.localDay))
                    ? " · " + activity.getString(R.string.bx_preferred) : "");
            Rows.add(group, 0, BodyText.value(activity, reading.metric, reading.value), details, null,
                    () -> MeasurementSheet.edit(activity, reading, this::render));
        }
        if (shown < newestFirst.size()) {
            Rows.add(group, 0, activity.getString(R.string.bx_show_more, newestFirst.size()), null, null, () -> {
                allHistory = true;
                render();
            });
        }
    }
}
