package com.liftlogic.app.background;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.RemoteViews;

import com.google.firebase.FirebaseApp;
import com.google.gson.Gson;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.NextWorkout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.AppLanguage;
import com.liftlogic.app.ui.Formats;
import com.liftlogic.app.ui.MainActivity;
import com.liftlogic.app.ui.SplashActivity;
import com.liftlogic.app.ui.WorkoutActivity;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;

/**
 * The next workout on the home screen: which day of the plan comes, the running workout, or the rest day.
 * A tap opens the app there. The widget starts nothing by itself.
 */
public class NextWorkoutWidget extends AppWidgetProvider {
    private static final String ACTION_NEW_DAY = "com.liftlogic.app.widget.NEW_DAY";
    private static final String FILE = "widget";
    private static final String KEY = "next_workout";

    /** Placed on the home screen, the phone was restarted, or the app was updated. */
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        refresh(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        // Midnight, another clock or time zone, another language.
        if (ACTION_NEW_DAY.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action) || Intent.ACTION_LOCALE_CHANGED.equals(action)) {
            refresh(context);
        }
    }

    @Override
    public void onDisabled(Context context) {
        context.getSystemService(AlarmManager.class).cancel(newDay(context));
    }

    /** False when the home screen of the phone cannot take a widget from an app. */
    public static boolean canAdd(Context context) {
        AppWidgetManager manager = context.getSystemService(AppWidgetManager.class);
        return manager != null && manager.isRequestPinAppWidgetSupported();
    }

    /** The home screen asks the user where the widget goes. */
    public static void add(Context context) {
        context.getSystemService(AppWidgetManager.class).requestPinAppWidget(
                new ComponentName(context, NextWorkoutWidget.class), null, null);
    }

    /** Remembers what comes next and draws every placed widget. */
    public static void refresh(Context any) {
        Context app = any.getApplicationContext();
        NextWorkout next = current(app);
        AppWidgetManager manager = AppWidgetManager.getInstance(app);
        ComponentName widget = new ComponentName(app, NextWorkoutWidget.class);
        if (manager == null || manager.getAppWidgetIds(widget).length == 0) {
            return;
        }
        manager.updateAppWidget(widget, draw(AppLanguage.use(app), next, LocalDate.now()));
        // Not exact and not waking the phone: nobody looks at a widget while the screen is off.
        app.getSystemService(AlarmManager.class).set(AlarmManager.RTC, LocalDate.now().plusDays(1)
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), newDay(app));
    }

    /** From the data in memory, or the saved one when the app is not running. Null when nobody is signed in. */
    private static NextWorkout current(Context app) {
        SharedPreferences file = app.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        AppData data = AppData.get();
        if (FirebaseApp.getApps(app).isEmpty() || !data.auth().isLoggedIn()) {
            file.edit().clear().apply();
            return null;
        }
        if (data.isLoaded() && data.getProfile() != null) {
            NextWorkout next = NextWorkout.of(data.getProfile(), data.getWorkouts(), ZoneId.systemDefault());
            file.edit().putString(KEY, new Gson().toJson(next)).apply();
            return next;
        }
        try {
            return new Gson().fromJson(file.getString(KEY, null), NextWorkout.class);
        } catch (RuntimeException damaged) {
            return null;
        }
    }

    private static PendingIntent newDay(Context context) {
        return PendingIntent.getBroadcast(context, 0,
                new Intent(context, NextWorkoutWidget.class).setAction(ACTION_NEW_DAY),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static RemoteViews draw(Context context, NextWorkout next, LocalDate today) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_next_workout);
        NextWorkout.Kind kind = next == null ? null : next.on(today);
        if (kind == null) {
            texts(views, null, context.getString(R.string.app_name), context.getString(R.string.widget_open_app));
        } else {
            write(context, views, next, kind, today);
        }
        views.setImageViewResource(R.id.widgetIcon, kind == NextWorkout.Kind.DONE ? R.drawable.ic_check
                : kind == NextWorkout.Kind.REST_DAY || kind == NextWorkout.Kind.PAUSE ? R.drawable.ic_calendar
                : R.drawable.ic_play);
        views.setOnClickPendingIntent(android.R.id.background, open(context, kind == NextWorkout.Kind.ACTIVE));
        return views;
    }

    private static void write(Context context, RemoteViews views, NextWorkout next, NextWorkout.Kind kind,
                              LocalDate today) {
        String workout = Formats.dayName(context, next.workoutIndex, next.workoutTitle);
        String planned = Formats.dayName(context, next.nextIndex, next.nextTitle);
        LocalDate date = next.dateAfter(today);
        // Behind a pause the day of the week alone could be any week.
        String when = date == null ? null : date.isAfter(today.plusDays(7)) ? Formats.day(date.toEpochDay())
                : date.getDayOfWeek().getDisplayName(TextStyle.FULL, AppLanguage.locale());
        String later = date == null ? null : context.getString(R.string.rd_next_session, when, planned);
        switch (kind) {
            case ACTIVE:
                texts(views, context.getString(R.string.in_progress_label), workout,
                        next.setsPlanned >= next.setsDone && next.setsPlanned > 0
                                ? context.getString(R.string.rd_sets_of_total, next.setsDone, next.setsPlanned)
                                : Formats.count(context, R.plurals.logged_sets, next.setsDone));
                break;
            case DONE:
                texts(views, context.getString(R.string.ux_completed_today), workout, later);
                break;
            case REST_DAY:
                texts(views, context.getString(R.string.rd_scheduled_rest), context.getString(R.string.rd_rest_day),
                        later);
                break;
            case PAUSE:
                texts(views, context.getString(R.string.pause_title),
                        context.getString(R.string.pause_until_day, Formats.day(next.pausedUntil(today))), later);
                break;
            case READY:
                texts(views, context.getString(R.string.up_next), planned,
                        Formats.count(context, R.plurals.ux_exercises, next.nextExercises));
                break;
            default:
                texts(views, context.getString(R.string.get_started), context.getString(R.string.rd_set_up_plan), null);
        }
    }

    private static void texts(RemoteViews views, String label, String title, String detail) {
        text(views, R.id.widgetLabel, label);
        text(views, R.id.widgetTitle, title);
        text(views, R.id.widgetDetail, detail);
    }

    private static void text(RemoteViews views, int id, String text) {
        views.setViewVisibility(id, text == null ? View.GONE : View.VISIBLE);
        views.setTextViewText(id, text);
    }

    /** The running workout opens at once, with Today under it. Everything else begins on Today. */
    private static PendingIntent open(Context context, boolean running) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        if (!running) {
            return PendingIntent.getActivity(context, NotificationHelper.OPEN_TODAY,
                    new Intent(context, SplashActivity.class).setAction(SplashActivity.ACTION_OPEN_TAB)
                            .putExtra(MainActivity.EXTRA_TAB, NotificationHelper.OPEN_TODAY)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags);
        }
        int top = Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP;
        return PendingIntent.getActivities(context, NotificationHelper.OPEN_TODAY, new Intent[]{
                new Intent(context, MainActivity.class).addFlags(top | Intent.FLAG_ACTIVITY_NEW_TASK),
                new Intent(context, WorkoutActivity.class).addFlags(top)}, flags);
    }
}
