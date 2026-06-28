package com.liftlogic.app.ui;

import android.content.Context;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Workout;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;

/**
 * Turns numbers and dates into the short texts the screens show.
 */
public final class Formats {

    private static final String DATE = "EEE, d MMM";
    private static final String DATE_YEAR = "EEE, d MMM yyyy";
    private static final String DATE_TIME = "EEE d MMM, HH:mm";
    private static final String DATE_TIME_YEAR = "EEE d MMM yyyy, HH:mm";
    private static final String LONG_DATE = "EEEE, d MMMM";

    private Formats() {
    }

    /** "1 set", "3 sets": a number with its word in the right form. */
    public static String count(Context context, int plural, int number) {
        return context.getResources().getQuantityString(plural, number, number);
    }

    /** 80.0 becomes "80", 82.5 stays "82.5". */
    public static String weight(double kilograms) {
        return AppLanguage.number("0.##", kilograms);
    }

    /** Reads the number of a field. Gives the fallback when the field is empty or wrong. */
    static double number(TextView field, double fallback) {
        return number(field.getText().toString(), fallback);
    }

    static double number(String text, double fallback) {
        try {
            return Double.parseDouble(text.trim().replace(',', '.'));
        } catch (NumberFormatException notANumber) {
            return fallback;
        }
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

    /** The name a session was started with, so it reads the same everywhere even after the plan changed. */
    public static String sessionName(Context context, Workout workout) {
        return dayName(context, workout.getPlanIndex(), workout.getPlanTitle());
    }

    /** 65 seconds become "1:05". */
    public static String clock(int seconds) {
        return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60);
    }

    /** A moment becomes a text like "Mon, 3 Nov". */
    public static String date(long millis) {
        return day(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay());
    }

    /** A moment becomes a text like "Thu 12 Nov, 21:14". */
    public static String dateTime(long millis) {
        ZonedDateTime moment = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault());
        return AppLanguage.date(moment.getYear() == LocalDate.now().getYear() ? DATE_TIME : DATE_TIME_YEAR).format(moment);
    }

    /** A day number becomes a text like "Mon, 3 Nov". */
    public static String day(long epochDay) {
        LocalDate date = LocalDate.ofEpochDay(epochDay);
        return AppLanguage.date(date.getYear() == LocalDate.now().getYear() ? DATE : DATE_YEAR).format(date);
    }

    /** The current day as a text like "Thursday, 12 November". */
    public static String today() {
        return heading(AppLanguage.date(LONG_DATE).format(LocalDate.now()));
    }

    /** Russian writes the names of days and months small, but a title still starts with a capital letter. */
    static String heading(String text) {
        return text.isEmpty() ? text : text.substring(0, 1).toUpperCase(AppLanguage.locale()) + text.substring(1);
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
