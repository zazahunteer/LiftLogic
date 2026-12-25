package com.liftlogic.app.ui;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.os.StrictMode;

import androidx.annotation.NonNull;

import com.liftlogic.app.background.NextWorkoutWidget;
import com.liftlogic.app.background.NotificationHelper;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Backend;
import com.liftlogic.app.data.CrashReports;
import com.liftlogic.app.data.LocalWorkoutJournal;
import com.liftlogic.app.data.health.WorkoutSharing;

/**
 * Runs once when the app process starts, before any screen.
 */
public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            reportSlowWork();
        }
        Backend.init(this);
        CrashReports.init(this);
        NotificationHelper.createChannels(this);
        LocalWorkoutJournal.init(this);
        AppData.get().observe(() -> NextWorkoutWidget.refresh(this));
        AppData.get().observe(() -> WorkoutSharing.follow(this));
    }

    /** The language was changed in the settings of the phone. */
    @Override
    public void onConfigurationChanged(@NonNull Configuration configuration) {
        super.onConfigurationChanged(configuration);
        NotificationHelper.createChannels(this);
    }

    /** Only while developing: the log names every place that makes the screen wait for the disk or the network. */
    private static void reportSlowWork() {
        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                .detectDiskReads().detectDiskWrites().detectNetwork().detectCustomSlowCalls().penaltyLog().build());
        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                .detectActivityLeaks().detectLeakedClosableObjects().detectLeakedRegistrationObjects()
                .penaltyLog().build());
    }
}
