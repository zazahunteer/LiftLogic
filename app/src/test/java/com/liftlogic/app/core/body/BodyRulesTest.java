package com.liftlogic.app.core.body;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The body-measurement rules with the fixed numbers from the feature brief.
 */
public class BodyRulesTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final long TODAY = LocalDate.of(2026, 11, 29).toEpochDay();
    private int ids;

    private Measurement weigh(long day, int hour, double kg) {
        long at = LocalDate.ofEpochDay(day).atTime(hour, 0).atZone(ZONE).toInstant().toEpochMilli();
        return Measurement.manual("m" + (ids++), BodyMetric.WEIGHT, null, kg, at, ZONE);
    }

    /** Week 1: 80.0, 80.2, 80.4; week 2: 80.6, 80.8, 81.0. */
    private List<Measurement> twoWeeks() {
        List<Measurement> all = new ArrayList<>();
        all.add(weigh(TODAY - 12, 7, 80.0));
        all.add(weigh(TODAY - 10, 7, 80.2));
        all.add(weigh(TODAY - 8, 7, 80.4));
        all.add(weigh(TODAY - 5, 7, 80.6));
        all.add(weigh(TODAY - 3, 7, 80.8));
        all.add(weigh(TODAY - 1, 7, 81.0));
        return all;
    }

    private static List<BodyLedger.DayValue> daily(List<Measurement> all) {
        return BodyLedger.daily(all, "WEIGHT", Collections.<Long, String>emptyMap(), null);
    }

    @Test
    public void deterministicWeeklyTrend() {
        BodyLedger.Comparison weeks = BodyLedger.compareWeeks(daily(twoWeeks()), TODAY);
        assertEquals(80.2, weeks.earlier.mean, 1e-9);
        assertEquals(80.8, weeks.later.mean, 1e-9);
        assertEquals(0.6, weeks.change, 1e-9);
        assertEquals(3, weeks.earlier.measuredDays);
        assertEquals(3, weeks.later.measuredDays);
        assertEquals(7, weeks.later.lengthDays());
        assertEquals(TODAY - 13, weeks.earlier.fromDay);
        assertEquals(TODAY - 7, weeks.earlier.toDay);
    }

    @Test
    public void extraReadingsOnOneDayDoNotGainVotes() {
        List<Measurement> all = twoWeeks();
        all.add(weigh(TODAY - 1, 9, 90.0));
        all.add(weigh(TODAY - 1, 21, 95.0));
        BodyLedger.Comparison weeks = BodyLedger.compareWeeks(daily(all), TODAY);
        // The first reading of the day (81.0 at 07:00) stands for the day.
        assertEquals(80.8, weeks.later.mean, 1e-9);
        assertEquals(3, weeks.later.measuredDays);
    }

    @Test
    public void removingAQualifyingDayMakesTheComparisonUnavailable() {
        List<Measurement> all = twoWeeks();
        all.remove(5);
        BodyLedger.Comparison weeks = BodyLedger.compareWeeks(daily(all), TODAY);
        assertNull(weeks.later.mean);
        assertEquals(2, weeks.later.measuredDays);
        assertNull(weeks.change);
        assertNotNull(weeks.earlier.mean);
    }

    @Test
    public void preferredReadingWinsAndRawHistoryStays() {
        List<Measurement> all = twoWeeks();
        Measurement evening = weigh(TODAY - 1, 20, 81.6);
        all.add(evening);
        Map<Long, String> preferred = new HashMap<>();
        preferred.put(TODAY - 1, evening.id);
        List<BodyLedger.DayValue> days = BodyLedger.daily(all, "WEIGHT", preferred, null);
        BodyLedger.DayValue last = days.get(days.size() - 1);
        assertEquals(81.6, last.value, 1e-9);
        assertEquals(BodyLedger.Rule.PREFERRED_BY_USER, last.rule);
        assertEquals(2, last.readings);
        assertEquals(6, days.size());
    }

    @Test
    public void preferredSourceComesBeforeAnEarlierReadingOfAnotherSource() {
        long at = LocalDate.ofEpochDay(TODAY).atTime(6, 0).atZone(ZONE).toInstant().toEpochMilli();
        Measurement scale = Measurement.imported("com.withings.wiscale2", "r1", BodyMetric.WEIGHT, 82.4,
                at + 3_600_000L, ZONE, at);
        Measurement typed = weigh(TODAY, 6, 82.0);
        List<Measurement> all = new ArrayList<>();
        all.add(typed);
        all.add(scale);
        BodyLedger.DayValue day = BodyLedger.daily(all, "WEIGHT", null, "com.withings.wiscale2").get(0);
        assertEquals(82.4, day.value, 1e-9);
        assertEquals(BodyLedger.Rule.FIRST_FROM_PREFERRED_SOURCE, day.rule);
        assertEquals(BodyLedger.Rule.FIRST_OF_DAY, BodyLedger.daily(all, "WEIGHT", null, null).get(0).rule);
    }

    @Test
    public void repeatedSyncIsOneEventButALaterEqualReadingIsTwo() {
        long at = LocalDate.ofEpochDay(TODAY).atTime(7, 0).atZone(ZONE).toInstant().toEpochMilli();
        Measurement first = Measurement.imported("pkg", "rec-1", BodyMetric.WEIGHT, 82.4, at, ZONE, at);
        Measurement resynced = Measurement.imported("pkg", "rec-1", BodyMetric.WEIGHT, 82.4, at, ZONE, at);
        Measurement later = Measurement.imported("pkg", "rec-2", BodyMetric.WEIGHT, 82.4, at + 7_200_000L, ZONE,
                at + 7_200_000L);
        assertEquals(first.id, resynced.id);
        assertFalse(first.id.equals(later.id));
        List<Measurement> all = new ArrayList<>();
        all.add(first);
        all.add(resynced);
        all.add(later);
        assertEquals(2, BodyLedger.daily(all, "WEIGHT", null, null).get(0).readings);
    }

    @Test
    public void localDayIsKeptAcrossTravel() {
        // 23:30 in New York is already the next day in Berlin; the weigh-in stays on the New York day.
        ZoneId newYork = ZoneId.of("America/New_York");
        long at = LocalDate.of(2026, 11, 20).atTime(23, 30).atZone(newYork).toInstant().toEpochMilli();
        Measurement m = Measurement.manual("x", BodyMetric.WEIGHT, null, 80, at, newYork);
        assertEquals(LocalDate.of(2026, 11, 20).toEpochDay(), m.localDay);
    }

    @Test
    public void legacyWeightHasADateButNoTime() {
        Measurement legacy = Measurement.legacyDay(TODAY - 40, 79.5, "Europe/Berlin");
        assertEquals("legacy:" + (TODAY - 40), legacy.id);
        assertFalse(legacy.timeKnown);
        assertEquals(TODAY - 40, legacy.localDay);
    }

    @Test
    public void sidesAreSeparateSeries() {
        long at = System.currentTimeMillis();
        Measurement left = Measurement.manual("l", BodyMetric.CALF, "L", 38, at, ZONE);
        Measurement right = Measurement.manual("r", BodyMetric.CALF, "R", 38.5, at, ZONE);
        Measurement waist = Measurement.manual("w", BodyMetric.WAIST, "L", 84.5, at, ZONE);
        assertEquals("CALF:L", left.seriesKey());
        assertEquals("CALF:R", right.seriesKey());
        assertEquals("WAIST", waist.seriesKey());
        List<Measurement> all = new ArrayList<>();
        all.add(left);
        all.add(right);
        assertEquals(1, BodyLedger.daily(all, "CALF:L", null, null).size());
    }

    @Test
    public void unitsRoundTripWithoutDrift() {
        // 82.4 kg and 84.5 cm, shown in lb / in and saved unchanged, stay exactly the same.
        double lb = BodyUnits.shown(BodyMetric.WEIGHT, 82.4, true, false);
        assertEquals(181.7, lb, 0);
        assertEquals(82.4, BodyUnits.fromInput(BodyMetric.WEIGHT, 181.7, 82.4, true, false), 0);
        double in = BodyUnits.shown(BodyMetric.WAIST, 84.5, false, true);
        assertEquals(33.3, in, 0);
        assertEquals(84.5, BodyUnits.fromInput(BodyMetric.WAIST, 33.3, 84.5, false, true), 0);
        // A changed number is converted once, at internal precision.
        assertEquals(82.554, BodyUnits.fromInput(BodyMetric.WEIGHT, 182.0, 82.4, true, false), 1e-9);
        assertEquals(82.4, BodyUnits.shown(BodyMetric.WEIGHT, 82.4, false, false), 0);
    }

    @Test
    public void decimalInputAcceptsCommaAndDot() {
        assertEquals(82.4, BodyUnits.parse("82,4"), 0);
        assertEquals(82.4, BodyUnits.parse(" 82.4 "), 0);
        assertNull(BodyUnits.parse("  "));
        assertBad("82,4,1");
        assertBad("1.234,5");
        assertBad("abc");
        assertBad("-3");
        assertBad(".5");
        assertFalse(BodyMetric.WEIGHT.valid(1.234));
        assertTrue(BodyMetric.WAIST.valid(84.5));
    }

    private static void assertBad(String text) {
        try {
            BodyUnits.parse(text);
            throw new AssertionError("accepted " + text);
        } catch (NumberFormatException expected) {
            // fine
        }
    }

    @Test
    public void applicableValueUsesTheDateNotTheNewestReading() {
        List<BodyLedger.DayValue> days = daily(twoWeeks());
        assertEquals(80.2, BodyLedger.applicableOn(days, TODAY - 9).value, 1e-9);
        assertNull(BodyLedger.applicableOn(days, TODAY - 20));
    }

    @Test
    public void trendLeavesGapsAsGaps() {
        List<Measurement> all = twoWeeks();
        all.add(weigh(TODAY - 40, 7, 79.0));
        List<BodyLedger.Window> windows = BodyLedger.weeklyTrend(daily(all), TODAY - 55, TODAY);
        int qualifying = 0;
        for (BodyLedger.Window window : windows) {
            if (window.qualifies()) {
                qualifying++;
            }
        }
        assertEquals(2, qualifying);
        assertEquals(TODAY, windows.get(windows.size() - 1).toDay);
    }
}
