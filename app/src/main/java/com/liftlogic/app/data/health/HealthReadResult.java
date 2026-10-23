package com.liftlogic.app.data.health;

import com.liftlogic.app.core.insight.SleepNights;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.readiness.DayMetrics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything one reading of Health Connect found: the days, the food per app
 * and how many days each app gave. The Connections screen shows these counts.
 */
public class HealthReadResult {
    /** One entry per day that has any body data, oldest first. */
    public final List<DayMetrics> days = new ArrayList<>();
    /** Food totals per day, per app that wrote them. */
    public final Map<String, Map<Long, NutritionDay>> nutritionBySource = new HashMap<>();
    /** How many days of each kind every app gave, for the Connections screen. */
    public final Map<String, Integer> sleepDaysBySource = new HashMap<>();
    public final Map<String, Integer> hrvDaysBySource = new HashMap<>();
    public final Map<String, Integer> pulseDaysBySource = new HashMap<>();
    /** The nights of the chosen sleep app, one per wake-up day. */
    public final List<SleepNights.Night> nights = new ArrayList<>();
    /** When the newest sleep, resting pulse or HRV was measured. A saved copy only knows its nights. */
    public long newestMillis;
    /** The first day of the window that was read. */
    public long fromDay;
    /** True when this is the dated copy of an earlier read (offline or after an error), not a fresh one. */
    public boolean cached;
    public String sleepSource;
    public String hrvSource;
    public String pulseSource;
    public long readAtMillis;

    /** The time of the newest value of the watch, or 0 when nothing came. */
    public long newestFromWatch() {
        long newest = newestMillis;
        for (DayMetrics day : days) {
            newest = Math.max(newest, day.sleepEndMillis);
        }
        return newest;
    }

    /** When the newest food total of any app was written, or 0. */
    public long newestFood() {
        long newest = 0;
        for (Map<Long, NutritionDay> byDay : nutritionBySource.values()) {
            for (NutritionDay day : byDay.values()) {
                newest = Math.max(newest, day.getUpdatedAt());
            }
        }
        return newest;
    }
}
