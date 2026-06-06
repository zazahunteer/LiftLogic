package com.liftlogic.app.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Small settings that live on the phone in SharedPreferences.
 * The real data (profile, workouts) is in Firestore, not here.
 */
public class Prefs {
    private static final String FILE = "liftlogic_settings";
    private static final String KEY_REST_SECONDS = "rest_seconds";
    private static final String KEY_VOICE = "voice_enabled";
    private static final String KEY_ASKED_NOTIFICATIONS = "asked_notifications";
    private static final String KEY_HAD_ACCOUNT = "had_account";

    public static final int DEFAULT_REST_SECONDS = 120;
    public static final int MIN_REST_SECONDS = 30;
    public static final int MAX_REST_SECONDS = 300;

    private final SharedPreferences preferences;

    public Prefs(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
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

    public boolean wasAskedForNotifications() {
        return preferences.getBoolean(KEY_ASKED_NOTIFICATIONS, false);
    }

    public void setAskedForNotifications() {
        preferences.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply();
    }

    /** False on a new phone, where the app starts with a new account and not with "Welcome back". */
    public boolean hadAccount() {
        return preferences.getBoolean(KEY_HAD_ACCOUNT, false);
    }
}
