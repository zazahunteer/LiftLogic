package com.liftlogic.app.ui;

import android.util.Log;

import com.liftlogic.app.core.engine.WorkoutCompletion;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.LocalWorkoutJournal;

/** Finishing a workout is the same everywhere: on its own screen, and on Today when it was forgotten. */
final class WorkoutEnd {
    private WorkoutEnd() {
    }

    /**
     * Finishes the session once: marks it complete, commits it to the phone (the same synchronous journal every
     * set uses; the cloud copy follows and never blocks this), and only then moves the plan on.
     *
     * @return false when the phone could not store it. The workout is open again then, and nothing is lost.
     */
    static boolean save(Workout workout) {
        int durationBefore = workout.getDurationSeconds();
        boolean changed = WorkoutCompletion.complete(workout, System.currentTimeMillis());
        try {
            AppData.get().saveWorkout(workout);
        } catch (RuntimeException failure) {
            if (changed) {
                WorkoutCompletion.revert(workout, durationBefore);
            }
            Log.w("WorkoutEnd", "Finish was not saved; the session stays open", failure);
            return false;
        }
        if (changed) {
            movePlanOn(workout);
        }
        LocalWorkoutJournal.clearRestFor(workout.getId());
        return true;
    }

    /** The next workout will be the next day of the plan. Set from the session itself, so a repeat is harmless. */
    private static void movePlanOn(Workout workout) {
        UserProfile profile = AppData.get().getProfile();
        if (workout.getPlanIndex() >= 0 && profile.hasPlan()) {
            profile.setNextPlanIndex((workout.getPlanIndex() + 1) % profile.getPlan().size());
            AppData.get().saveProfile();
        }
    }
}
