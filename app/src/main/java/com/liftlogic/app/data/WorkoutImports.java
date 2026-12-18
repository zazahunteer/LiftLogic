package com.liftlogic.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.WriteBatch;
import com.liftlogic.app.core.engine.WorkoutMerge;
import com.liftlogic.app.core.model.CustomExercise;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Saves the workouts of a file of another app, all of them or none, and can take the last file back.
 * They go to the account in large steps and not through the journal of the phone, which is made for
 * the few workouts that are being edited.
 */
public final class WorkoutImports {
    /** A workout is up to about 10 KB, and one step may have 10 MB and 500 documents. */
    private static final int STEP = 200;
    private static final int ANSWER_SECONDS = 10;
    private static final String WORKOUTS = "workouts";
    private static final String EXERCISES = "exercises";

    private WorkoutImports() {
    }

    /** True when every workout of the account is known, so that none of them is added a second time. */
    public static boolean ready() {
        return AppData.get().isLoaded() && !AppData.get().historyMayBeIncomplete();
    }

    /** How many workouts came with the last file. 0 when there was none or it was taken back. */
    public static int lastCount(Context context) {
        return ids(last(context), WORKOUTS).size();
    }

    /** @param own the exercises that the user added for this file */
    public static void save(Context context, List<Workout> workouts, List<CustomExercise> own, DataCallback<Void> callback) {
        AppData data = AppData.get();
        String uid = data.auth().uid();
        CollectionReference cloud = workoutsOf(uid);
        Set<String> ids = new HashSet<>();
        for (Workout workout : workouts) {
            workout.setId(data.newWorkoutId());
            WorkoutMerge.normalize(workout);
            ids.add(workout.getId());
        }
        Set<String> exercises = new HashSet<>();
        for (CustomExercise exercise : own) {
            exercises.add(exercise.getId());
        }
        // Written down first: whatever happens next, the user can take the file back.
        SharedPreferences last = last(context);
        last.edit().putStringSet(WORKOUTS, ids).putStringSet(EXERCISES, exercises).apply();
        AccountData.run(new DataCallback<Void>() {
            @Override
            public void onSuccess(Void saved) {
                if (uid.equals(data.auth().uid()) && data.isLoaded()) {
                    addExercises(own);
                    data.addOlderWorkouts(new ArrayList<>(workouts));
                    data.workoutsExchanged();
                }
                callback.onSuccess(null);
            }

            @Override
            public void onError(Exception error) {
                last.edit().clear().apply();
                callback.onError(error);
            }
        }, () -> {
            try {
                waitFor(add(cloud, workouts));
            } catch (Exception refused) {
                delete(cloud, ids);
                throw refused;
            }
            return null;
        });
    }

    private static List<Task<Void>> add(CollectionReference cloud, List<Workout> workouts) {
        List<Task<Void>> steps = new ArrayList<>();
        for (int from = 0; from < workouts.size(); from += STEP) {
            WriteBatch step = Backend.db().batch();
            for (Workout workout : workouts.subList(from, Math.min(workouts.size(), from + STEP))) {
                step.set(cloud.document(workout.getId()), workout);
            }
            steps.add(step.commit());
        }
        return steps;
    }

    /** Takes the workouts of the last file away, also the ones that were edited since then. */
    public static void undo(Context context, DataCallback<Void> callback) {
        AppData data = AppData.get();
        SharedPreferences last = last(context);
        Set<String> ids = ids(last, WORKOUTS);
        Set<String> exercises = ids(last, EXERCISES);
        CollectionReference cloud = workoutsOf(data.auth().uid());
        String uid = data.auth().uid();
        for (Workout workout : new ArrayList<>(data.getWorkouts())) {
            // Edited here and not sent yet: the journal would bring it back.
            if (ids.contains(workout.getId()) && LocalWorkoutJournal.current(uid, workout.getId()) != null) {
                data.deleteWorkout(workout);
            }
        }
        AccountData.run(new DataCallback<Void>() {
            @Override
            public void onSuccess(Void deleted) {
                last.edit().clear().apply();
                if (uid.equals(data.auth().uid()) && data.isLoaded()) {
                    data.getWorkouts().removeIf(workout -> ids.contains(workout.getId()));
                    data.workoutsExchanged();
                    removeExercises(exercises);
                }
                callback.onSuccess(null);
            }

            @Override
            public void onError(Exception error) {
                callback.onError(error);
            }
        }, () -> {
            waitFor(delete(cloud, ids));
            return null;
        });
    }

    private static List<Task<Void>> delete(CollectionReference cloud, Collection<String> ids) {
        List<Task<Void>> steps = new ArrayList<>();
        List<String> all = new ArrayList<>(ids);
        for (int from = 0; from < all.size(); from += STEP) {
            WriteBatch step = Backend.db().batch();
            for (String id : all.subList(from, Math.min(all.size(), from + STEP))) {
                DocumentReference document = cloud.document(id);
                step.delete(document);
            }
            steps.add(step.commit());
        }
        return steps;
    }

    /**
     * Without internet the answer does not come. The change is kept on the phone and sent later, as every
     * other change, so that is not a failure.
     */
    private static void waitFor(List<Task<Void>> steps) throws Exception {
        try {
            Tasks.await(Tasks.whenAll(steps), ANSWER_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException refused) {
            throw refused.getCause() instanceof Exception ? (Exception) refused.getCause() : refused;
        } catch (TimeoutException later) {
            // Sent when there is internet again.
        }
    }

    private static void addExercises(List<CustomExercise> own) {
        UserProfile profile = AppData.get().getProfile();
        if (own.isEmpty() || profile == null) {
            return;
        }
        List<CustomExercise> all = new ArrayList<>(existing(profile));
        all.addAll(own);
        profile.setCustomExercises(all);
        AppData.get().ownExercisesChanged();
    }

    /** An exercise that is used by now, in a workout or in the plan, stays. */
    private static void removeExercises(Set<String> added) {
        UserProfile profile = AppData.get().getProfile();
        Set<String> used = new HashSet<>();
        for (Workout workout : AppData.get().getWorkouts()) {
            used.addAll(workout.getExerciseOrder());
            used.addAll(workout.exerciseIds());
        }
        for (DayPlan day : profile.hasPlan() ? profile.getPlan() : Collections.<DayPlan>emptyList()) {
            for (PlannedExercise planned : day.getExercises()) {
                used.add(planned.getExerciseId());
            }
        }
        List<CustomExercise> all = new ArrayList<>(existing(profile));
        if (all.removeIf(exercise -> added.contains(exercise.getId()) && !used.contains(exercise.getId()))) {
            profile.setCustomExercises(all);
            AppData.get().ownExercisesChanged();
        }
    }

    private static List<CustomExercise> existing(UserProfile profile) {
        return profile.getCustomExercises() == null ? Collections.emptyList() : profile.getCustomExercises();
    }

    private static CollectionReference workoutsOf(String uid) {
        return Backend.db().collection("users").document(uid).collection(UserCollections.WORKOUTS);
    }

    private static Set<String> ids(SharedPreferences last, String key) {
        return new HashSet<>(last.getStringSet(key, Collections.emptySet()));
    }

    private static SharedPreferences last(Context context) {
        return context.getApplicationContext().getSharedPreferences(
                "import_" + Backend.localScope() + AppData.get().auth().uid(), Context.MODE_PRIVATE);
    }
}
