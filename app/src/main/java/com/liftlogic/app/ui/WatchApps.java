package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.liftlogic.app.R;

/**
 * The apps of watches and rings that write to Health Connect, and where that is turned on in each of them.
 * The sources are in docs/CONNECTIONS.md. Menus of other apps can change.
 */
enum WatchApps {
    SAMSUNG("Samsung Health", "com.sec.android.app.shealth", R.string.watch_samsung),
    GOOGLE("Google Health (Fitbit, Pixel Watch)", "com.fitbit.FitbitMobile", R.string.watch_google),
    GARMIN("Garmin Connect", "com.garmin.android.apps.connectmobile", R.string.watch_garmin),
    OURA("Oura", "com.ouraring.oura", R.string.watch_oura),
    POLAR("Polar Flow", "fi.polar.polarflow", R.string.watch_polar),
    WHOOP("WHOOP", "com.whoop.android", R.string.watch_whoop),
    WITHINGS("Withings", "com.withings.wiscale2", R.string.watch_withings),
    ZEPP("Zepp (Amazfit)", "com.huami.watch.hmwatchmanager", R.string.watch_zepp),
    OTHER(null, null, R.string.watch_other);

    private static final String FILE = "health_sources";
    private static final String KEY = "watch_app";

    @Nullable
    private final String brand;
    @Nullable
    private final String packageName;
    @StringRes
    final int steps;

    WatchApps(@Nullable String brand, @Nullable String packageName, @StringRes int steps) {
        this.brand = brand;
        this.packageName = packageName;
        this.steps = steps;
    }

    /** A brand is not translated. */
    String title(Context context) {
        return brand == null ? context.getString(R.string.watch_other_name) : brand;
    }

    /** Opens that app, or null when it is not on this phone. */
    @Nullable
    Intent launch(Context context) {
        return packageName == null ? null : context.getPackageManager().getLaunchIntentForPackage(packageName);
    }

    /** The app the user chose on this phone, or null. */
    @Nullable
    static WatchApps chosen(Context context) {
        String name = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null);
        for (WatchApps app : values()) {
            if (app.name().equals(name)) {
                return app;
            }
        }
        return null;
    }

    void choose(Context context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, name()).apply();
    }
}
