package com.liftlogic.app.background;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;

import android.app.Service;
import android.content.pm.ServiceInfo;
import android.os.Build;
import com.liftlogic.app.R;
import com.liftlogic.app.ui.Formats;
import com.liftlogic.app.ui.WorkoutActivity;

/**
 * The notification of a running rest: the time left, the next set and the buttons. Everything works on the
 * lock screen too: there is nothing private in it, and a button does not ask to unlock the phone.
 */
final class RestNotification {

    private RestNotification() {
    }

    static void startForeground(Service service, Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            service.startForeground(NotificationHelper.ID_TIMER, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            service.startForeground(NotificationHelper.ID_TIMER, notification);
        }
    }

    static Notification build(Context context, boolean over, boolean paused, int secondsLeft, String nextText) {
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, WorkoutActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String left = Formats.clock(secondsLeft);
        NotificationCompat.Builder notification =
                new NotificationCompat.Builder(context, NotificationHelper.CHANNEL_TIMER)
                        .setSmallIcon(R.drawable.ic_timer)
                        .setContentTitle(over ? context.getString(R.string.speech_rest_over)
                                : context.getString(R.string.timer_title, left)
                                + (paused ? context.getString(R.string.ux_paused) : ""))
                        .setContentText(nextText)
                        .setContentIntent(open)
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                        .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setRequestPromotedOngoing(true);
        if (!over) {
            notification.setShortCriticalText(left)
                    .addAction(0, context.getString(paused ? R.string.timer_resume : R.string.timer_pause),
                            action(context, RestTimerService.ACTION_PAUSE, 3))
                    .addAction(0, context.getString(R.string.timer_add),
                            action(context, RestTimerService.ACTION_ADD, 1));
        }
        return notification.addAction(0, context.getString(R.string.timer_skip),
                action(context, RestTimerService.ACTION_STOP, 2)).build();
    }

    private static PendingIntent action(Context context, String action, int requestCode) {
        Intent intent = new Intent(context, RestTimerService.class).setAction(action);
        return PendingIntent.getService(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
