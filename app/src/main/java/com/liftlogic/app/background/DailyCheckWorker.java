package com.liftlogic.app.background;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ReportPlanner;
import com.liftlogic.app.core.engine.WeeklyStats;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.Backend;
import com.liftlogic.app.data.Prefs;
import com.liftlogic.app.ui.AppLanguage;
import com.liftlogic.app.ui.Formats;
import com.liftlogic.app.ui.Labels;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Background work that WorkManager runs a few times a day, also when the app
 * is closed. {@link ReportPlanner} decides whether there is something to say:
 * at most one notification a week and never at night. The cloud is read at
 * most once a day, and only when a notification would be allowed and seen.
 */
public class DailyCheckWorker extends Worker {

    private static final String WORK_NAME = "daily_check";
    private static final int DAYS_TO_READ = 60;
    /** Several chances a day, so one of them falls into the daytime. */
    private static final int HOURS_BETWEEN_CHECKS = 6;
    private static final long TIMEOUT_SECONDS = 30;

    public DailyCheckWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    /** Starts the checks, or stops them when the user turned the report off. */
    public static void schedule(Context context) {
        if (!new Prefs(context).isWeeklyReportEnabled()) {
            cancel(context);
            return;
        }
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(DailyCheckWorker.class,
                HOURS_BETWEEN_CHECKS, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build();
        // KEEP: if the work is already planned, it is not planned a second time.
        WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    public static void cancel(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME);
    }

    /** Runs on a background thread, so waiting for the cloud here is allowed. */
    @NonNull
    @Override
    public Result doWork() {
        Context context = AppLanguage.use(getApplicationContext());
        if (FirebaseApp.getApps(context).isEmpty()) {
            return Result.success();
        }
        FirebaseUser user = Backend.auth().getCurrentUser();
        if (user == null) {
            return Result.success();
        }

        LocalDateTime now = LocalDateTime.now();
        long today = now.toLocalDate().toEpochDay();
        Prefs prefs = new Prefs(context);
        if (!prefs.isWeeklyReportEnabled() || prefs.getLastCheckDay() == today
                || !ReportPlanner.mayReport(now, prefs.getLastReportDay())
                || !NotificationHelper.canShow(context, NotificationHelper.CHANNEL_REPORTS)) {
            return Result.success();
        }

        try {
            DocumentReference userDocument =
                    Backend.db().collection("users").document(user.getUid());
            UserProfile profile = Tasks.await(userDocument.get(), TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .toObject(UserProfile.class);
            if (profile == null) {
                return Result.success();
            }
            List<Workout> workouts = Tasks.await(userDocument.collection("workouts")
                            .whereGreaterThanOrEqualTo("epochDay", today - DAYS_TO_READ).get(),
                    TIMEOUT_SECONDS, TimeUnit.SECONDS).toObjects(Workout.class);

            prefs.setLastCheckDay(today);
            ReportPlanner.Report report = ReportPlanner.plan(workouts, profile, now, prefs.getLastReportDay());
            // The user may have signed out while the cloud answered.
            if (report != null && !isStopped() && Backend.auth().getCurrentUser() != null) {
                notifyUser(context, report);
                prefs.setLastReportDay(today);
            }
            return Result.success();
        } catch (ExecutionException | TimeoutException error) {
            return Result.retry();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return Result.retry();
        }
    }

    private static void notifyUser(Context context, ReportPlanner.Report report) {
        if (report.kind == ReportPlanner.Kind.NEGLECTED_MUSCLE) {
            NotificationHelper.show(context, NotificationHelper.ID_REPORT, NotificationHelper.CHANNEL_REPORTS,
                    context.getString(R.string.check_neglected_title, Labels.of(context, report.muscle)),
                    Formats.count(context, R.plurals.check_neglected_text, report.days), NotificationHelper.OPEN_PLAN);
            return;
        }
        WeeklyStats week = report.week;
        String workouts = Formats.count(context, R.plurals.workouts, week.getWorkouts());
        String sets = Formats.count(context, R.plurals.planned_sets, week.getSets());
        String text = week.getBelow().isEmpty()
                ? context.getString(R.string.check_weekly_balanced, workouts, sets)
                : context.getString(R.string.check_weekly_below, workouts, sets, Labels.names(context, week.getBelow()));
        NotificationHelper.show(context, NotificationHelper.ID_REPORT, NotificationHelper.CHANNEL_REPORTS,
                context.getString(R.string.check_weekly_title), text, NotificationHelper.OPEN_PROGRESS);
    }
}
