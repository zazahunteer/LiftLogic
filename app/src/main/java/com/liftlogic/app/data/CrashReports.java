package com.liftlogic.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseApp;
import com.google.firebase.crashlytics.FirebaseCrashlytics;

/**
 * Reports about crashes and freezes. They stay on the phone until its user agrees. The answer belongs to the
 * phone and not to the account, so it has a file of its own that a sign-out does not empty.
 */
public final class CrashReports {
    private static final String TAG = "CrashReports";
    private static final String FILE = "crash_reports";
    private static final String ANSWERED = "answered";

    /** Whether an earlier run left a report. Crashlytics answers this only once in a run. Null when nobody has to know. */
    private static Task<Boolean> left;

    private CrashReports() {
    }

    /** Called once at the start, after {@link Backend#init}. */
    public static void init(Context context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            return;
        }
        FirebaseCrashlytics crashlytics = FirebaseCrashlytics.getInstance();
        if (!isAvailable(context)) {
            crashlytics.deleteUnsentReports();
            return;
        }
        boolean debuggable = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        // Crashlytics has put its own handler in place already. It gets the copy without the message.
        Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            if (debuggable) {
                Log.e(TAG, "The whole error, only in a debug build", error);
            }
            next.uncaughtException(thread, withoutMessage(error));
        });
        if (isOn()) {
            return;
        }
        if (answers(context).getBoolean(ANSWERED, false)) {
            // Saying yes later is no permission for what happened before.
            crashlytics.deleteUnsentReports();
        } else {
            left = crashlytics.checkForUnsentReports();
        }
    }

    private static Throwable withoutMessage(Throwable error) {
        try {
            return SafeError.of(error);
        } catch (OutOfMemoryError full) {
            return full;
        }
    }

    /** False in a build without Firebase and in the QA build, whose project does not exist. */
    public static boolean isAvailable(Context context) {
        return !FirebaseApp.getApps(context).isEmpty() && !context.getPackageName().endsWith(".qa");
    }

    public static boolean isOn() {
        return FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled();
    }

    /** The switch of the settings. Turned on, it also sends what waits on the phone. */
    public static void turn(Context context, boolean on) {
        left = null;
        answers(context).edit().putBoolean(ANSWERED, true).apply();
        FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(on);
    }

    /** Calls back when the app stopped before and its user was never asked about reports. */
    public static void ifUnanswered(Runnable ask) {
        Task<Boolean> asked = left;
        if (asked != null) {
            asked.addOnSuccessListener(found -> {
                if (found && left == asked) {
                    ask.run();
                }
            });
        }
    }

    /** The answer to the question: yes sends the report and turns the switch on, no deletes the report. */
    public static void answer(Context context, boolean send) {
        turn(context, send);
        if (!send) {
            FirebaseCrashlytics.getInstance().deleteUnsentReports();
        }
    }

    /** The account is deleted, and with it every report that was not sent. */
    static void erase(Context context) {
        if (isAvailable(context)) {
            left = null;
            FirebaseCrashlytics.getInstance().deleteUnsentReports();
        }
    }

    private static SharedPreferences answers(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
