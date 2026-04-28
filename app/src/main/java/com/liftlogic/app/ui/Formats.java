package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;

/**
 * Turns numbers and dates into the short texts the screens show.
 */
public final class Formats {
    private Formats() {
    }

    /** "1 set", "3 sets": a number with its word in the right form. */
    public static String count(Context context, int plural, int number) {
        return context.getResources().getQuantityString(plural, number, number);
    }

    /**
     * The one name of a plan day, used by Plan, Today, the Resume row and the workout:
     * "Day 3 · Quads, Glutes, Chest". The number is the day's place in the cycle.
     */
    public static String dayName(Context context, int planIndex, String title) {
        title = Labels.dayTitle(context, title);
        if (planIndex < 0) {
            return title == null || title.isEmpty() ? context.getString(R.string.title_workout) : title;
        }
        return title == null || title.isEmpty() ? context.getString(R.string.plan_day, planIndex + 1)
                : context.getString(R.string.rd_day_title, planIndex + 1, title);
    }

    /** 105 seconds become "1 min 45 s", 120 become "2 min", 45 become "45 s". */
    public static String rest(Context context, int seconds) {
        int minutes = seconds / 60;
        int rest = seconds % 60;
        if (minutes == 0) {
            return context.getString(R.string.rest_value_sec, rest);
        }
        if (rest == 0) {
            return context.getString(R.string.rest_value_min, minutes);
        }
        return context.getString(R.string.rest_value_min_sec, minutes, rest);
    }
}
