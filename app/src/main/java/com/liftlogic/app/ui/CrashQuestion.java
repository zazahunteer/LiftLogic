package com.liftlogic.app.ui;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.CrashReports;

/** "LiftLogic stopped last time. Send a report?" Asked once on a phone, and never during a workout. */
final class CrashQuestion {
    private final BaseActivity activity;
    private AlertDialog dialog;

    CrashQuestion(BaseActivity activity) {
        this.activity = activity;
    }

    void askIfNeeded() {
        CrashReports.ifUnanswered(this::ask);
    }

    private void ask() {
        boolean busy = dialog != null || AppData.get().activeWorkout() != null;
        if (busy || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        dialog = new MaterialAlertDialogBuilder(activity)
                .setMessage(activity.getString(R.string.crash_question) + "\n\n" + activity.getString(R.string.crash_note))
                .setPositiveButton(R.string.crash_send, (shown, which) -> CrashReports.answer(activity, true))
                .setNegativeButton(R.string.crash_not_now, (shown, which) -> CrashReports.answer(activity, false))
                .setCancelable(false).show();
    }
}
