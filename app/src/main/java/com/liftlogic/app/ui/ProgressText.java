package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.ProgressAnalytics.Metric;
import com.liftlogic.app.core.model.SetEntry;

import java.time.LocalDate;

/**
 * The texts of weights, tonnage, metrics and date ranges. Values stay in
 * kilograms until this last step, so changing units never adds a rounding error.
 */
public final class ProgressText {

    private static final String DAY_MONTH = "d MMM";
    private static final String DAY_MONTH_YEAR = "d MMM yyyy";
    private static final String MONTH = "LLL";
    private static final String MONTH_YEAR = "LLL yyyy";

    private ProgressText() {
    }

    /** 1180 becomes "1,180". */
    public static String whole(double value) {
        return AppLanguage.number("#,##0", value);
    }

    /** 102.5 stays "102.5", 100.0 becomes "100". */
    public static String oneDecimal(double value) {
        return AppLanguage.number("#,##0.#", value);
    }

    /** A weight in the user's unit, for example "102.5 kg". */
    public static String weight(Context context, double kilograms) {
        return context.getString(R.string.rd_value_unit, oneDecimal(WeightUnits.display(kilograms)), WeightUnits.unit());
    }

    /** A tonnage in the user's unit, for example "1,180 kg". */
    public static String tonnage(Context context, ProgressAnalytics.Tonnage tonnage) {
        if (tonnage.countedSets == 0 && tonnage.sets > 0) {
            return context.getString(R.string.rd_no_value);
        }
        return tonnageValue(context, tonnage.kilograms);
    }

    public static String tonnageValue(Context context, double kilograms) {
        return context.getString(R.string.rd_value_unit, whole(WeightUnits.display(kilograms)), WeightUnits.unit());
    }

    /** One set as it was logged: "100 kg × 5", or "12 reps" without a load. */
    public static String setValue(Context context, SetEntry set) {
        if (set.getWeight() > 0) {
            return context.getString(R.string.rd_weight_reps, weight(context, set.getWeight()), set.getReps());
        }
        return context.getResources().getQuantityString(R.plurals.rd_reps, set.getReps(), set.getReps());
    }

    /** The value of a metric with its unit. */
    public static String metricValue(Context context, Metric metric, double value) {
        switch (metric) {
            case ESTIMATED_MAX:
            case TOP_WEIGHT:
                return weight(context, value);
            case VOLUME:
                return tonnageValue(context, value);
            case BEST_REPS:
                return context.getResources().getQuantityString(R.plurals.rd_reps, (int) value, (int) value);
            default:
                return context.getResources().getQuantityString(R.plurals.planned_sets, (int) value, (int) value);
        }
    }

    /** A change with its sign, for example "+2.5 kg". */
    public static String metricChange(Context context, Metric metric, double change) {
        return AppLanguage.sign(change) + metricValue(context, metric, Math.abs(change));
    }

    public static String metricName(Context context, Metric metric) {
        switch (metric) {
            case ESTIMATED_MAX:
                return context.getString(R.string.rd_metric_e1rm);
            case TOP_WEIGHT:
                return context.getString(R.string.rd_metric_top);
            case VOLUME:
                return context.getString(R.string.rd_metric_volume);
            case BEST_REPS:
                return context.getString(R.string.rd_metric_reps);
            default:
                return context.getString(R.string.rd_metric_sets);
        }
    }

    /** The rule that picks the value of a workout, shown next to the metric. */
    public static String metricRule(Context context, Metric metric) {
        switch (metric) {
            case ESTIMATED_MAX:
                return context.getString(R.string.rd_rule_e1rm);
            case TOP_WEIGHT:
                return context.getString(R.string.rd_rule_top);
            case VOLUME:
                return context.getString(R.string.rd_rule_volume);
            case BEST_REPS:
                return context.getString(R.string.rd_rule_reps);
            default:
                return context.getString(R.string.rd_rule_sets);
        }
    }

    public static String day(long epochDay) {
        return AppLanguage.date(DAY_MONTH).format(LocalDate.ofEpochDay(epochDay));
    }

    public static String dayWithYear(long epochDay) {
        return AppLanguage.date(DAY_MONTH_YEAR).format(LocalDate.ofEpochDay(epochDay));
    }

    /** "16 – 22 Nov", with the year only when the range leaves the current one. */
    public static String range(long from, long to) {
        LocalDate start = LocalDate.ofEpochDay(from);
        LocalDate end = LocalDate.ofEpochDay(to);
        boolean otherYear = start.getYear() != LocalDate.now().getYear() || end.getYear() != LocalDate.now().getYear();
        if (from == to) {
            return otherYear ? dayWithYear(from) : day(from);
        }
        String first = start.getMonth() == end.getMonth() && start.getYear() == end.getYear()
                ? String.valueOf(start.getDayOfMonth())
                : otherYear ? dayWithYear(from) : day(from);
        return first + " – " + (otherYear ? dayWithYear(to) : day(to));
    }

    /** A short axis label for a week or a month. */
    public static String axis(long day, ProgressAnalytics.Granularity granularity, boolean longRange) {
        LocalDate date = LocalDate.ofEpochDay(day);
        if (granularity == ProgressAnalytics.Granularity.MONTH) {
            return AppLanguage.date(longRange ? MONTH_YEAR : MONTH).format(date);
        }
        return AppLanguage.date(DAY_MONTH).format(date);
    }
}
