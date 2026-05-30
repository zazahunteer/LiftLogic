package com.liftlogic.app.background;

import android.app.Notification;

import android.app.Service;
import android.content.pm.ServiceInfo;
import android.os.Build;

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
}
