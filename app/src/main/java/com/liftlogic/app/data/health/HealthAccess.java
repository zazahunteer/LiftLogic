package com.liftlogic.app.data.health;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.ChecksSdkIntAtLeast;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Answers the questions the app asks before it touches Health Connect:
 * does this phone have it, and which kinds of data did the user allow.
 *
 * Every feature asks only for its own read permissions, when the user taps
 * it: the scale asks for weight, the food source asks for nutrition, the watch
 * asks for sleep and the two resting metrics, and the pulse of a workout, the
 * activities of other apps and "Share my workouts" ask one by one. Signing in
 * is not a consent to read health data, and nothing is asked at registration.
 * A granted permission alone never means data arrived; the screens read and
 * count what really came back.
 *
 * LiftLogic reads Health Connect through the Android framework API, which
 * exists from Android 14. On older phones the manual paths work and the
 * Connections screen says so.
 */
public final class HealthAccess {

    public static final String READ_SLEEP = "android.permission.health.READ_SLEEP";
    public static final String READ_RESTING_HR = "android.permission.health.READ_RESTING_HEART_RATE";
    public static final String READ_HRV = "android.permission.health.READ_HEART_RATE_VARIABILITY";
    public static final String READ_NUTRITION = "android.permission.health.READ_NUTRITION";
    public static final String READ_WEIGHT = "android.permission.health.READ_WEIGHT";
    public static final String READ_BODY_FAT = "android.permission.health.READ_BODY_FAT";
    public static final String READ_LEAN_BODY_MASS = "android.permission.health.READ_LEAN_BODY_MASS";

    public static final String READ_HEART_RATE = "android.permission.health.READ_HEART_RATE";
    public static final String READ_EXERCISE = "android.permission.health.READ_EXERCISE";
    /** The only thing LiftLogic writes, and only after "Share my workouts" was turned on. */
    public static final String WRITE_EXERCISE = "android.permission.health.WRITE_EXERCISE";

    /** What the user turned off here while Android still allows it. */
    private static final String FILE = "health_sources";
    private static final String KEY_OFF = "off";

    /** Package of the Health Connect app on Android 13 and older. */
    private static final String HEALTH_CONNECT_APK = "com.google.android.apps.healthdata";

    /** Watch data: sleep, and the two resting metrics the recovery screen shows. */
    public static final String[] BODY_PERMISSIONS = {READ_SLEEP, READ_RESTING_HR, READ_HRV};

    /** For the food screen. */
    public static final String[] NUTRITION_PERMISSIONS = {READ_NUTRITION};

    /** "Import scale readings": weight only, the minimum. */
    public static final String[] SCALE_PERMISSIONS = {READ_WEIGHT};

    /** Optional, asked separately: body fat and lean mass, shown as device estimates. */
    public static final String[] COMPOSITION_PERMISSIONS = {READ_BODY_FAT, READ_LEAN_BODY_MASS};

    /** Where the phone stands, for the Connections screen. */
    public enum Availability {
        /** Android 14 or newer: Health Connect is part of the system. */
        AVAILABLE,
        /** Older Android with the Health Connect app installed: this version can't read it yet. */
        NEEDS_NEWER_ANDROID,
        /** Older Android without Health Connect. */
        NOT_INSTALLED
    }

    private HealthAccess() {
    }

    /** True when the phone has Health Connect built in (Android 14 and newer). */
    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE;
    }

    public static Availability availability(Context context) {
        if (isSupported()) {
            return Availability.AVAILABLE;
        }
        try {
            context.getPackageManager().getPackageInfo(HEALTH_CONNECT_APK, 0);
            return Availability.NEEDS_NEWER_ANDROID;
        } catch (PackageManager.NameNotFoundException missing) {
            return Availability.NOT_INSTALLED;
        }
    }

    /** True when Android allows it and the user did not disconnect it here. */
    public static boolean granted(Context context, String permission) {
        return allowedByAndroid(context, permission) && !turnedOff(context).contains(permission);
    }

    public static boolean allowedByAndroid(Context context, String permission) {
        return isSupported() && context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * "Disconnect": LiftLogic stops reading these kinds at once. The permission itself stays in the settings of
     * Android, where only the user can take it back.
     */
    public static void setOff(Context context, boolean off, String... permissions) {
        Set<String> all = new HashSet<>(turnedOff(context));
        if (off) {
            all.addAll(Arrays.asList(permissions));
        } else {
            Arrays.asList(permissions).forEach(all::remove);
        }
        file(context).edit().putStringSet(KEY_OFF, all).apply();
    }

    private static Set<String> turnedOff(Context context) {
        return file(context).getStringSet(KEY_OFF, Collections.emptySet());
    }

    private static SharedPreferences file(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** How many of the given permissions are granted. */
    public static int count(Context context, String[] permissions) {
        int count = 0;
        for (String permission : permissions) {
            if (granted(context, permission)) {
                count++;
            }
        }
        return count;
    }

    /** How many of the three body permissions the user gave: 0 is "not connected", 1-2 is "partial". */
    public static int bodyGranted(Context context) {
        return count(context, BODY_PERMISSIONS);
    }

    /** True when sleep, pulse, HRV or food may be read: the readiness loader has something to do. */
    public static boolean readinessInputsGranted(Context context) {
        return isSupported() && (bodyGranted(context) > 0 || granted(context, READ_NUTRITION));
    }
}
