package com.liftlogic.app.ui;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.SlotReplacement;
import com.liftlogic.app.core.engine.WorkoutCompletion;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.RestStore;

/** The end of a workout: finish it, throw it away, or decide about one that was forgotten. */
final class FinishFlow {
    private final WorkoutActivity screen;
    /** The one open Finish or Discard question, so repeated taps never stack a second one. */
    private AlertDialog dialog;
    /** True from the confirmed Finish until the screen closes or the save failed. */
    private boolean completing;

    FinishFlow(WorkoutActivity screen) {
        this.screen = screen;
    }

    boolean isCompleting() {
        return completing;
    }

    private boolean isAsking() {
        return dialog != null && dialog.isShowing();
    }

    void close() {
        if (dialog != null) {
            dialog.dismiss();
        }
    }

    /** After hours without a set the user says what this workout is: over, still going, or a mistake. */
    void askAboutForgotten() {
        Workout workout = screen.workout();
        if (!WorkoutCompletion.forgotten(workout, System.currentTimeMillis()) || isAsking()) {
            return;
        }
        int sets = workout.getSets().size();
        String when = Formats.dateTime(WorkoutCompletion.lastMoment(workout));
        MaterialAlertDialogBuilder question = new MaterialAlertDialogBuilder(screen)
                .setTitle(R.string.forgotten_title)
                .setMessage(sets == 0 ? screen.getString(R.string.forgotten_empty, when)
                        : screen.getString(R.string.forgotten_text, when, quantity(R.plurals.planned_sets, sets)))
                .setNeutralButton(R.string.forgotten_delete, (d, which) -> confirmDelete())
                .setNegativeButton(R.string.forgotten_continue, (d, which) -> {
                    workout.setResumedAtMillis(System.currentTimeMillis());
                    AppData.get().saveWorkout(workout);
                    screen.showSessionTime();
                });
        if (sets > 0) {
            question.setPositiveButton(R.string.forgotten_finish, (d, which) -> {
                // This dialog still counts as open while its button is handled.
                dialog = null;
                confirmFinish();
            });
        }
        dialog = question.show();
    }

    private String quantity(int plural, int count) {
        return screen.getResources().getQuantityString(plural, count, count);
    }

    private void confirmDelete() {
        int sets = screen.workout().getSets().size();
        if (sets == 0) {
            deleteAndLeave();
            return;
        }
        dialog = new MaterialAlertDialogBuilder(screen)
                .setTitle(R.string.forgotten_delete_title)
                .setMessage(quantity(R.plurals.forgotten_delete_text, sets))
                .setNegativeButton(R.string.cancel, (d, which) -> {
                    dialog = null;
                    askAboutForgotten();
                })
                .setPositiveButton(R.string.forgotten_delete, (d, which) -> deleteAndLeave())
                .show();
    }

    private void deleteAndLeave() {
        new RestStore(screen).clear();
        screen.rest().stop();
        Workout deleted = screen.workout();
        AppData.get().deleteWorkout(deleted);
        if (!deleted.getSets().isEmpty()) {
            Feedback.postOnReturn(Feedback.Kind.SAVED, screen.getString(R.string.workout_deleted), R.string.gx_undo,
                    next -> AppData.get().restoreWorkout(deleted));
        }
        screen.finish();
    }

    /** Nothing was logged, so there is nothing to keep and nothing to ask. */
    void leaveEmpty() {
        deleteAndLeave();
    }

    /** Asks only when sets of the plan are not done. Without any set the workout is just left. */
    void confirmFinish() {
        if (completing || isAsking()) {
            return;
        }
        screen.saveOpenNumber();
        Workout workout = screen.workout();
        if (workout.isFinished()) {
            // Already completed (another tap, another device): show the result, never finish twice.
            showResult();
            return;
        }
        if (workout.getSets().isEmpty()) {
            leaveEmpty();
            return;
        }
        int left = setsLeft();
        if (left == 0) {
            complete();
            return;
        }
        dialog = new MaterialAlertDialogBuilder(screen)
                .setTitle(R.string.finish_title)
                .setMessage(quantity(R.plurals.finish_sets_left, left))
                .setNegativeButton(R.string.finish_go_on, null)
                .setPositiveButton(R.string.finish, (d, which) -> complete())
                .show();
    }

    private int setsLeft() {
        int left = 0;
        for (WorkoutRow row : screen.rows()) {
            String id = row.exercise.getId();
            if (!SlotReplacement.isClosed(screen.workout(), id)) {
                left += Math.max(0, row.target.getSets() - screen.workout().plannedSetsDone(id));
            }
        }
        return left;
    }

    /** If the phone cannot store it, the session stays open unchanged and Retry is offered. */
    private void complete() {
        if (completing) {
            return;
        }
        completing = true;
        if (!WorkoutEnd.save(screen.workout())) {
            completing = false;
            screen.showFeedback(Feedback.Kind.ERROR, screen.getString(R.string.gx_finish_not_saved),
                    R.string.gx_retry, this::complete);
            return;
        }
        screen.rest().stop();
        showResult();
    }

    /** The result opens in place of this screen, so Back can never reopen a finished workout. */
    void showResult() {
        screen.startActivity(WorkoutResultActivity.intent(screen, screen.workout().getId()));
        screen.finish();
    }
}
