package com.liftlogic.app.background;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.ui.AppLanguage;

/**
 * Creates the notification channels and shows simple notifications.
 */
public final class NotificationHelper {

    public static final String CHANNEL_TIMER = "rest_timer_lock_screen";
    /** Older versions had a quiet channel. Android folds those away on the lock screen. */
    private static final String OLD_CHANNEL_TIMER = "rest_timer";
    public static final String CHANNEL_REMINDERS = "reminders";
    public static final String CHANNEL_REPORTS = "reports";

    public static final int ID_TIMER = 1;

    private NotificationHelper() {
    }

    /** Called when the app starts and when its language changes. A channel that exists only gets the new name. */
    public static void createChannels(Context app) {
        Context context = AppLanguage.use(app);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        createTimerChannel(manager, context.getString(R.string.channel_timer));
        manager.createNotificationChannel(new NotificationChannel(CHANNEL_REMINDERS,
                context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_DEFAULT));
        manager.createNotificationChannel(new NotificationChannel(CHANNEL_REPORTS,
                context.getString(R.string.channel_reports), NotificationManager.IMPORTANCE_DEFAULT));
    }

    /**
     * The rest has to be seen on the lock screen, but it makes no sound: the end of the rest has its own
     * vibration and voice. An app cannot raise the importance of a channel that exists, so it is a new one.
     * Whoever turned the old one off keeps it off.
     */
    private static void createTimerChannel(NotificationManager manager, String name) {
        NotificationChannel old = manager.getNotificationChannel(OLD_CHANNEL_TIMER);
        boolean off = old != null && old.getImportance() == NotificationManager.IMPORTANCE_NONE;
        NotificationChannel timer = new NotificationChannel(CHANNEL_TIMER, name,
                off ? NotificationManager.IMPORTANCE_NONE : NotificationManager.IMPORTANCE_DEFAULT);
        timer.setSound(null, null);
        timer.enableVibration(false);
        timer.setShowBadge(false);
        timer.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(timer);
        manager.deleteNotificationChannel(OLD_CHANNEL_TIMER);
    }

    /** False when the user did not allow notifications. */
    public static boolean canNotify(Context context) {
        return context.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }
}
