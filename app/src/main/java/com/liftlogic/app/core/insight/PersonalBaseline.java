package com.liftlogic.app.core.insight;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The user's "usual" value of a daily metric such as sleep length: the
 * median of comparable days in the 28 days before the day being assessed.
 *
 * Comparable means the same metric from the same source and method (for
 * example "time asleep from Samsung Health"). When the source of the day being
 * assessed is different from the history, the history is not mixed in: the
 * baseline is withheld until the new source has its own days. The day itself
 * is never part of its own baseline. Pure Java, tested on the computer.
 */
public final class PersonalBaseline {

    /** One observed day. */
    public static final class Day {
        public final long day;
        public final double value;
        /** Source and method, for example "com.sec.android.app.shealth|asleep". */
        public final String methodKey;

        public Day(long day, double value, String methodKey) {
            this.day = day;
            this.value = value;
            this.methodKey = methodKey;
        }
    }

    /** The answer; {@link #median} is null when there are too few comparable days. */
    public static final class Result {
        public Double median;
        public int comparableDays;
        public long fromDay;
        public long toDay;
        public String methodKey;
        /** Days in the window from another source or method, which were left out. */
        public int otherMethodDays;
    }

    private PersonalBaseline() {
    }

    /**
     * @param days       observations in any order; one per day per method is expected, extra ones are
     *                   reduced to the first per day
     * @param assessDay  the day being compared with the usual value
     * @param methodKey  the source and method of the value on {@code assessDay}
     */
    public static Result of(List<Day> days, long assessDay, String methodKey) {
        Result result = new Result();
        result.fromDay = assessDay - InsightRules.BASELINE_LOOKBACK_DAYS;
        result.toDay = assessDay - 1;
        result.methodKey = methodKey;
        Map<Long, Double> comparable = new TreeMap<>();
        for (Day day : days) {
            if (day.day < result.fromDay || day.day > result.toDay || !Double.isFinite(day.value)) {
                continue;
            }
            if (methodKey != null && methodKey.equals(day.methodKey)) {
                if (!comparable.containsKey(day.day)) {
                    comparable.put(day.day, day.value);
                }
            } else {
                result.otherMethodDays++;
            }
        }
        result.comparableDays = comparable.size();
        if (result.comparableDays >= InsightRules.BASELINE_MIN_DAYS) {
            result.median = median(new ArrayList<>(comparable.values()));
        }
        return result;
    }

    static double median(List<Double> values) {
        Collections.sort(values);
        int n = values.size();
        return n % 2 == 1 ? values.get(n / 2) : (values.get(n / 2 - 1) + values.get(n / 2)) / 2.0;
    }
}
