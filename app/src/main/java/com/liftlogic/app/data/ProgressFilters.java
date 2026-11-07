package com.liftlogic.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.liftlogic.app.core.engine.ProgressAnalytics;

/**
 * What the user last chose on Progress, per account, so it is still there on return.
 */
public final class ProgressFilters {
    /** The three places of Progress. */
    public static final int PLACE_STRENGTH = 0, PLACE_HISTORY = 1, PLACE_BODY = 2;
    private final SharedPreferences p;

    public ProgressFilters(Context c) {
        p = c.getSharedPreferences("progress_" + Backend.localScope() + AppData.get().auth().uid(),
                Context.MODE_PRIVATE);
    }

    public String exercise() {
        return p.getString("exercise", null);
    }

    public void exercise(String id) {
        p.edit().putString("exercise", id).apply();
    }

    /** The default is 12 weeks: recent, and long enough to read a trend. */
    public ProgressAnalytics.Period period() {
        try {
            return ProgressAnalytics.Period.valueOf(p.getString("period", "W12"));
        } catch (IllegalArgumentException unknown) {
            return ProgressAnalytics.Period.W12;
        }
    }

    public void period(ProgressAnalytics.Period value) {
        p.edit().putString("period", value.name()).apply();
    }

    /** The saved metric, or null. The screen checks that it fits the exercise. */
    public ProgressAnalytics.Metric metric() {
        String saved = p.getString("metric", null);
        if (saved == null) {
            return null;
        }
        try {
            return ProgressAnalytics.Metric.valueOf(saved);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    public void metric(ProgressAnalytics.Metric value) {
        p.edit().putString("metric", value.name()).apply();
    }

    /** Which of the three places is open. An older version kept only whether it was Body. */
    public int place() {
        return p.getInt("place", p.getBoolean("body", false) ? PLACE_BODY : PLACE_STRENGTH);
    }

    public void place(int value) {
        p.edit().putInt("place", value).apply();
    }

    /** Progress opens on History next, at this day or, with null, where it was. */
    public void openHistory(Long epochDay) {
        SharedPreferences.Editor edit = p.edit().putInt("place", PLACE_HISTORY);
        if (epochDay == null) {
            edit.remove("historyDay");
        } else {
            edit.putLong("historyDay", epochDay);
        }
        edit.apply();
    }

    /** The day another screen asked for, once. */
    public Long takeHistoryDay() {
        if (!p.contains("historyDay")) {
            return null;
        }
        long day = p.getLong("historyDay", 0);
        p.edit().remove("historyDay").apply();
        return day;
    }

    /** The period of the body chart, in days (28, 84, 365, or 0 for all). */
    public int bodyDays() {
        return p.getInt("bodyDays", 84);
    }

    public void bodyDays(int value) {
        p.edit().putInt("bodyDays", value).apply();
    }

    /** The series shown in the body chart, for example "WEIGHT" or "CALF:L". */
    public String bodySeries() {
        return p.getString("bodySeries", "WEIGHT");
    }

    public void bodySeries(String value) {
        p.edit().putString("bodySeries", value).apply();
    }

    public boolean tonnageMode() {
        return p.getBoolean("tonnage", false);
    }

    public void tonnageMode(boolean value) {
        p.edit().putBoolean("tonnage", value).apply();
    }
}
