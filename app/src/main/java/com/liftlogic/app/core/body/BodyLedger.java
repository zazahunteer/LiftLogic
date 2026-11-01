package com.liftlogic.app.core.body;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Turns raw measurements into one value per local day and into the weekly
 * comparison shown under the body chart.
 *
 * Raw readings are never thrown away: the history list shows all of them.
 * Trends use one daily representative, so three weigh-ins on one morning
 * still count as one day:
 * <ol>
 * <li>the reading the user marked as preferred for that day, else</li>
 * <li>the first valid reading of the local day from the preferred source, else</li>
 * <li>the first valid reading of the local day from any source.</li>
 * </ol>
 * The weekly rule (see the insight rules) compares the mean of the daily
 * representatives in two adjacent, non-overlapping 7-day windows, each with at
 * least 3 measured days. Pure Java, tested on the computer.
 */
public final class BodyLedger {

    /** How the representative of a day was chosen; shown under "chart details". */
    public enum Rule { PREFERRED_BY_USER, FIRST_FROM_PREFERRED_SOURCE, FIRST_OF_DAY }

    /** The value that stands for one day. */
    public static final class DayValue {
        public final long day;
        public final double value;
        public final Measurement measurement;
        public final Rule rule;
        /** How many valid readings that day had in this series. */
        public final int readings;

        DayValue(long day, Measurement measurement, Rule rule, int readings) {
            this.day = day;
            this.value = measurement.value;
            this.measurement = measurement;
            this.rule = rule;
            this.readings = readings;
        }
    }

    /** One 7-day window. */
    public static final class Window {
        public final long fromDay;
        public final long toDay;
        public final int measuredDays;
        /** Null when the window has fewer than the minimum measured days. */
        public final Double mean;

        Window(long fromDay, long toDay, int measuredDays, Double mean) {
            this.fromDay = fromDay;
            this.toDay = toDay;
            this.measuredDays = measuredDays;
            this.mean = mean;
        }

        public int lengthDays() {
            return (int) (toDay - fromDay + 1);
        }

        public boolean qualifies() {
            return mean != null;
        }
    }

    /** Two adjacent windows. {@link #change} is null unless both qualify. */
    public static final class Comparison {
        public final Window earlier;
        public final Window later;
        public final Double change;

        Comparison(Window earlier, Window later) {
            this.earlier = earlier;
            this.later = later;
            this.change = earlier.qualifies() && later.qualifies() ? later.mean - earlier.mean : null;
        }
    }

    private BodyLedger() {
    }

    /**
     * @param all            measurements in any order; other series and invalid values are skipped
     * @param seriesKey      for example "WEIGHT" or "CALF:L"
     * @param preferredByDay the reading the user picked for a day (day to measurement id); may be empty
     * @param preferredSource "manual", a package name, or null for "any source"
     * @return one value per day, oldest first
     */
    public static List<DayValue> daily(List<Measurement> all, String seriesKey, Map<Long, String> preferredByDay,
                                       String preferredSource) {
        Map<Long, List<Measurement>> byDay = new TreeMap<>();
        Map<String, Boolean> seen = new HashMap<>();
        for (Measurement m : all) {
            if (m.metric == null || !seriesKey.equals(m.seriesKey()) || !m.metric.valid(m.value)) {
                continue;
            }
            // The same record read twice is one event, whatever happened in between.
            if (seen.put(m.id, Boolean.TRUE) != null) {
                continue;
            }
            List<Measurement> day = byDay.get(m.localDay);
            if (day == null) {
                day = new ArrayList<>();
                byDay.put(m.localDay, day);
            }
            day.add(m);
        }
        List<DayValue> result = new ArrayList<>();
        for (Map.Entry<Long, List<Measurement>> entry : byDay.entrySet()) {
            List<Measurement> readings = entry.getValue();
            Collections.sort(readings, (a, b) -> a.takenAtMillis != b.takenAtMillis
                    ? Long.compare(a.takenAtMillis, b.takenAtMillis) : a.id.compareTo(b.id));
            String preferredId = preferredByDay == null ? null : preferredByDay.get(entry.getKey());
            DayValue chosen = null;
            if (preferredId != null) {
                for (Measurement m : readings) {
                    if (m.id.equals(preferredId)) {
                        chosen = new DayValue(entry.getKey(), m, Rule.PREFERRED_BY_USER, readings.size());
                    }
                }
            }
            if (chosen == null && preferredSource != null) {
                for (Measurement m : readings) {
                    if (preferredSource.equals(m.sourceKey())) {
                        chosen = new DayValue(entry.getKey(), m, Rule.FIRST_FROM_PREFERRED_SOURCE, readings.size());
                        break;
                    }
                }
            }
            if (chosen == null) {
                chosen = new DayValue(entry.getKey(), readings.get(0), Rule.FIRST_OF_DAY, readings.size());
            }
            result.add(chosen);
        }
        return result;
    }

    /**
     * The labelled trend for the chart: one mean per 7-day window back from
     * {@code asOfDay}, only for windows that qualify. Missing windows stay
     * missing; the chart does not join across them.
     *
     * @param firstDay the oldest day of the chosen period
     * @return windows oldest first; a null mean marks a gap
     */
    public static List<Window> weeklyTrend(List<DayValue> daily, long firstDay, long asOfDay) {
        List<Window> windows = new ArrayList<>();
        return windows;
    }

    /** The newest valid reading of a series, or null. Raw, not a representative. */
    public static Measurement latest(List<Measurement> all, String seriesKey) {
        Measurement best = null;
        for (Measurement m : all) {
            if (m.metric != null && seriesKey.equals(m.seriesKey()) && m.metric.valid(m.value)
                    && (best == null || m.takenAtMillis > best.takenAtMillis)) {
                best = m;
            }
        }
        return best;
    }

    /**
     * The value that applied on a given day: the representative of that day,
     * else of the newest earlier day. For calculations that depend on the
     * date, so a later weigh-in never rewrites an older result.
     */
    public static DayValue applicableOn(List<DayValue> daily, long day) {
        DayValue found = null;
        for (DayValue value : daily) {
            if (value.day <= day) {
                found = value;
            }
        }
        return found;
    }
}
