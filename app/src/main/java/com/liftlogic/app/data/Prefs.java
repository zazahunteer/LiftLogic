package com.liftlogic.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.liftlogic.app.core.engine.PauseCalendar;
import com.liftlogic.app.core.model.TrainingPause;
import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Small settings that live on the phone in SharedPreferences.
 * The real data (profile, workouts) is in Firestore, not here.
 */
public class Prefs {

    private static final String TAG = "Prefs";
    private static final String FILE = "liftlogic_settings";
    private static final String KEY_REMINDERS = "reminders_enabled";
    private static final String KEY_REMINDER_HOUR = "reminder_hour";
    private static final String KEY_REMINDER_MINUTE = "reminder_minute";
    private static final String KEY_TRAINING_DAYS = "training_days";
    private static final String KEY_PAUSES = "pauses";
    private static final String KEY_REST_SECONDS = "rest_seconds";
    private static final String KEY_VOICE = "voice_enabled";
    private static final String KEY_LAST_CHECK_DAY = "last_check_day";
    private static final String KEY_WEEKLY_REPORT = "weekly_report";
    private static final String KEY_LAST_REPORT_DAY = "last_report_day";
    private static final String KEY_ASKED_NOTIFICATIONS = "asked_notifications";
    private static final String KEY_HAD_ACCOUNT = "had_account";

    public static final int DEFAULT_REST_SECONDS = 120;
    public static final int MIN_REST_SECONDS = 30;
    public static final int MAX_REST_SECONDS = 300;

    private final SharedPreferences preferences;

    public Prefs(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public boolean isRemindersEnabled() {
        return preferences.getBoolean(KEY_REMINDERS, false);
    }

    public void setRemindersEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_REMINDERS, enabled).apply();
    }

    public int getReminderHour() {
        return preferences.getInt(KEY_REMINDER_HOUR, 17);
    }

    public int getReminderMinute() {
        return preferences.getInt(KEY_REMINDER_MINUTE, 0);
    }

    public void setReminderTime(int hour, int minute) {
        preferences.edit().putInt(KEY_REMINDER_HOUR, hour).putInt(KEY_REMINDER_MINUTE, minute).apply();
    }

    /** Training days of the week, 1 is Monday. A copy of the profile, for the reminder alarm. */
    public List<Integer> getTrainingDays() {
        List<Integer> days = new ArrayList<>();
        String saved = preferences.getString(KEY_TRAINING_DAYS, "");
        for (String part : saved.split(",")) {
            if (!part.isEmpty()) {
                days.add(Integer.parseInt(part));
            }
        }
        return days;
    }

    /** The days on which no reminder comes. A copy of the profile too. */
    public PauseCalendar getPauses() {
        try {
            TrainingPause[] saved = new Gson().fromJson(preferences.getString(KEY_PAUSES, null), TrainingPause[].class);
            return PauseCalendar.of(saved == null ? null : Arrays.asList(saved));
        } catch (JsonParseException damaged) {
            Log.w(TAG, "The pauses could not be read", damaged);
            return PauseCalendar.of(null);
        }
    }

    /**
     * Copies the days and the pauses of the profile.
     *
     * @return true when they were different here, so the alarm is out of date
     */
    public boolean setSchedule(UserProfile profile) {
        String days = preferences.getString(KEY_TRAINING_DAYS, "");
        String pauses = preferences.getString(KEY_PAUSES, "[]");
        String now = new Gson().toJson(profile.getPauses());
        setTrainingDays(profile.getTrainingDays());
        preferences.edit().putString(KEY_PAUSES, now).apply();
        return !days.equals(preferences.getString(KEY_TRAINING_DAYS, "")) || !pauses.equals(now);
    }

    private void setTrainingDays(List<Integer> days) {
        StringBuilder text = new StringBuilder();
        for (int day : days) {
            if (text.length() > 0) {
                text.append(',');
            }
            text.append(day);
        }
        preferences.edit().putString(KEY_TRAINING_DAYS, text.toString()).apply();
    }

    public int getRestSeconds() {
        return preferences.getInt(KEY_REST_SECONDS, DEFAULT_REST_SECONDS);
    }

    public void setRestSeconds(int seconds) {
        int safe = Math.max(MIN_REST_SECONDS, Math.min(MAX_REST_SECONDS, seconds));
        preferences.edit().putInt(KEY_REST_SECONDS, safe).apply();
    }

    public boolean isVoiceEnabled() {
        return preferences.getBoolean(KEY_VOICE, true);
    }

    public void setVoiceEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_VOICE, enabled).apply();
    }

    /** The weekly report of the background check. On until the user turns it off. */
    public boolean isWeeklyReportEnabled() {
        return preferences.getBoolean(KEY_WEEKLY_REPORT, true);
    }

    public void setWeeklyReportEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_WEEKLY_REPORT, enabled).apply();
    }

    /** The day of the last report that was shown. The next one comes a week later at the earliest. */
    public long getLastReportDay() {
        return preferences.getLong(KEY_LAST_REPORT_DAY, 0);
    }

    public void setLastReportDay(long epochDay) {
        preferences.edit().putLong(KEY_LAST_REPORT_DAY, epochDay).apply();
    }

    /** The day the background check last read the cloud, so it reads at most once a day. */
    public long getLastCheckDay() {
        return preferences.getLong(KEY_LAST_CHECK_DAY, 0);
    }

    public void setLastCheckDay(long epochDay) {
        preferences.edit().putLong(KEY_LAST_CHECK_DAY, epochDay).apply();
    }

    public boolean wasAskedForNotifications() {
        return preferences.getBoolean(KEY_ASKED_NOTIFICATIONS, false);
    }

    public void setAskedForNotifications() {
        preferences.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply();
    }

    /** Removes everything, used at sign out. Only the fact that someone has an account stays. */
    public void clear() {
        preferences.edit().clear().putBoolean(KEY_HAD_ACCOUNT, true).apply();
    }

    /** False on a new phone, where the app starts with a new account and not with "Welcome back". */
    public boolean hadAccount() {
        return preferences.getBoolean(KEY_HAD_ACCOUNT, false);
    }
}
