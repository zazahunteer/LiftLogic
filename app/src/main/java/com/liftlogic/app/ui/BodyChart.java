package com.liftlogic.app.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyLedger;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.BodyUnits;
import com.liftlogic.app.core.engine.ProgressAnalytics.Period;
import com.liftlogic.app.ui.views.BodyChartView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** The chart of one measurement: a dot for every measured day and a line of the weekly means. */
final class BodyChart {
    private static final int HEIGHT_DP = 200;
    private static final int SHORTEST_DAYS = 6;

    private BodyChart() {
    }

    /** The period of the body chart is kept in days, 0 for all. */
    static Period period(int days) {
        for (Period period : Period.values()) {
            if (period.days == days) {
                return period;
            }
        }
        return Period.W12;
    }

    static void add(BaseActivity activity, LinearLayout card, List<BodyLedger.DayValue> daily, BodyMetric metric, int days) {
        long today = LocalDate.now().toEpochDay();
        long from = days > 0 ? today - days + 1 : daily.isEmpty() ? today - Period.W4.days
                : Math.min(daily.get(0).day, today - SHORTEST_DAYS);
        List<BodyLedger.DayValue> shown = new ArrayList<>();
        List<BodyChartView.Dot> dots = new ArrayList<>();
        for (BodyLedger.DayValue day : daily) {
            if (day.day >= from && day.day <= today) {
                shown.add(day);
                dots.add(new BodyChartView.Dot(day.day, displayed(metric, day.value), BodyText.day(day.day) + ", "
                        + BodyText.value(activity, metric, day.value) + ", " + BodyText.source(activity, day.measurement)));
            }
        }
        List<BodyChartView.Mean> means = new ArrayList<>();
        for (BodyLedger.Window window : BodyLedger.weeklyTrend(daily, from, today)) {
            means.add(new BodyChartView.Mean(window.fromDay + 3, window.mean == null ? null
                    : displayed(metric, window.mean)));
        }

        BodyChartView chart = new BodyChartView(activity);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, PageUi.dp(activity, HEIGHT_DP));
        params.topMargin = PageUi.dp(activity, 12);
        card.addView(chart, params);
        chart.setData(dots, means, from, today, new BodyChartView.Labels() {
            @Override
            public String value(float value) {
                return AppLanguage.number("0.#", value);
            }

            @Override
            public String day(long day) {
                return ProgressText.day(day);
            }
        });
        chart.setContentDescription(activity.getString(R.string.bx_chart_a11y, BodyText.name(activity, metric),
                shown.size(), BodyText.day(from), BodyText.day(today), shown.isEmpty() ? ""
                        : BodyText.value(activity, metric, shown.get(shown.size() - 1).value)));

        // The card already says the latest reading, so this line appears only for a tapped dot.
        TextView detail = PageUi.text(activity, "", R.style.Text_Secondary);
        detail.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        detail.setVisibility(View.GONE);
        card.addView(detail);
        chart.setListener(index -> {
            detail.setText(words(activity, shown.get(index), metric));
            detail.setVisibility(View.VISIBLE);
        });
    }

    private static float displayed(BodyMetric metric, double value) {
        return (float) BodyUnits.toDisplay(metric, value, BodyText.pounds(), BodyText.inches());
    }

    /** The value, the moment and the source of one dot, and which reading stands for a day with several. */
    private static String words(BaseActivity activity, BodyLedger.DayValue day, BodyMetric metric) {
        String text = activity.getString(R.string.bx_point_detail, BodyText.when(activity, day.measurement),
                BodyText.value(activity, metric, day.value)) + "\n" + BodyText.source(activity, day.measurement);
        if (day.readings > 1) {
            int rule = day.rule == BodyLedger.Rule.PREFERRED_BY_USER ? R.string.bx_rule_preferred
                    : day.rule == BodyLedger.Rule.FIRST_FROM_PREFERRED_SOURCE ? R.string.bx_rule_source
                    : R.string.bx_rule_first;
            text += "\n" + activity.getString(R.string.bx_point_readings, day.readings, activity.getString(rule));
        }
        return text;
    }
}
