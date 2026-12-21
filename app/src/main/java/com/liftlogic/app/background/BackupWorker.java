package com.liftlogic.app.background;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.firebase.FirebaseApp;
import com.liftlogic.app.R;
import com.liftlogic.app.core.export.BackupPlan;
import com.liftlogic.app.core.model.BackupState;
import com.liftlogic.app.data.BackupStore;
import com.liftlogic.app.ui.AppLanguage;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Looks once a day whether the weekly copy is due and writes it, also when the app is closed. The internet is no
 * condition for the work: after two weeks without it the copy is made from what is on the phone.
 */
public class BackupWorker extends Worker {
    private static final String DAILY = "weekly_copy";
    private static final String NOW = "copy_now";
    private static final String ASKED = "asked";

    public BackupWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    public static void schedule(Context context) {
        PeriodicWorkRequest daily = new PeriodicWorkRequest.Builder(BackupWorker.class, 1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.DAYS)
                .setConstraints(new Constraints.Builder().setRequiresBatteryNotLow(true).build()).build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, daily);
    }

    public static void saveNow(Context context) {
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(BackupWorker.class)
                        .setInputData(new Data.Builder().putBoolean(ASKED, true).build()).build());
    }

    /** What "Save now" is doing. */
    public static LiveData<List<WorkInfo>> watch(Context context) {
        return WorkManager.getInstance(context).getWorkInfosForUniqueWorkLiveData(NOW);
    }

    public static void cancel(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(DAILY);
        WorkManager.getInstance(context).cancelUniqueWork(NOW);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        BackupStore store = FirebaseApp.getApps(context).isEmpty() ? null : BackupStore.ofUser(context);
        if (store != null) {
            store.save(getInputData().getBoolean(ASKED, false), isOnline(context));
            warnOnce(context, store);
        }
        // The next day tries again. The page says what went wrong.
        return Result.success();
    }

    private static boolean isOnline(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities network = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return network != null && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private static void warnOnce(Context app, BackupStore store) {
        BackupState state = store.read();
        if (BackupPlan.mustWarn(state, System.currentTimeMillis())
                && NotificationHelper.canShow(app, NotificationHelper.CHANNEL_REPORTS)) {
            Context context = AppLanguage.use(app);
            NotificationHelper.show(context, NotificationHelper.ID_BACKUP, NotificationHelper.CHANNEL_REPORTS,
                    context.getString(R.string.backup_warn_title), context.getString(R.string.backup_warn_text),
                    NotificationHelper.OPEN_TODAY);
            state.warned = true;
            store.write(state);
        }
    }
}
