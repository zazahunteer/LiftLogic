package com.liftlogic.app.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.background.NotificationHelper;
import com.liftlogic.app.data.Prefs;

import java.util.ArrayList;
import java.util.List;

/**
 * Asks for notifications only when the user meets a feature that needs them:
 * one sentence why, then the question of the system. Without the permission
 * everything else works, and the settings show what is off.
 */
public final class NotificationAccess {

    private final BaseActivity activity;
    private final ActivityResultLauncher<String> question;
    /** Runs when the question was closed, with either answer. */
    private Runnable onAnswer;
    private boolean offerSettings;

    /** Must be created before the activity starts. */
    NotificationAccess(BaseActivity activity) {
        this.activity = activity;
        question = activity.registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            // After two refusals Android answers "no" without showing anything.
            if (!granted && offerSettings) {
                activity.showFeedback(Feedback.Kind.INFO, activity.getString(R.string.notify_still_off),
                        R.string.notify_open_settings, () -> openSettings(activity));
            }
            if (onAnswer != null) {
                onAnswer.run();
            }
        });
    }

    /** The user switched on something that only works through notifications. */
    void askForReminders(Runnable then) {
        ask(R.string.notify_why_reminders, true, then);
    }

    /** The first rest countdown. Asked once; a "no" is final here. */
    void askForRestTimer() {
        Prefs prefs = new Prefs(activity);
        if (prefs.wasAskedForNotifications() || NotificationHelper.canNotify(activity)) {
            return;
        }
        ask(R.string.notify_why_rest, false, null);
    }

    private void ask(int why, boolean important, Runnable then) {
        onAnswer = then;
        offerSettings = important;
        if (NotificationHelper.canNotify(activity)) {
            if (then != null) {
                then.run();
            }
            return;
        }
        new Prefs(activity).setAskedForNotifications();
        boolean canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED;
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.notify_title)
                .setMessage(why)
                .setNegativeButton(R.string.notify_not_now, null)
                .setPositiveButton(canAsk ? R.string.notify_continue : R.string.notify_open_settings, (dialog, which) -> {
                    if (canAsk) {
                        question.launch(Manifest.permission.POST_NOTIFICATIONS);
                    } else {
                        openSettings(activity);
                    }
                })
                .show();
    }

    /** What the settings row says: allowed, off, or which kinds are off. */
    static String state(Context context) {
        if (!NotificationHelper.canNotify(context)) {
            return context.getString(R.string.notify_state_off);
        }
        List<String> off = new ArrayList<>();
        String[] channels = {NotificationHelper.CHANNEL_REMINDERS, NotificationHelper.CHANNEL_TIMER,
                NotificationHelper.CHANNEL_REPORTS};
        int[] names = {R.string.channel_reminders, R.string.channel_timer, R.string.channel_reports};
        for (int i = 0; i < channels.length; i++) {
            if (!NotificationHelper.canShow(context, channels[i])) {
                off.add(context.getString(names[i]));
            }
        }
        return off.isEmpty() ? context.getString(R.string.notify_state_on)
                : context.getString(R.string.notify_state_partly, TextUtils.join(", ", off));
    }

    static void openSettings(Context context) {
        context.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName()));
    }
}
