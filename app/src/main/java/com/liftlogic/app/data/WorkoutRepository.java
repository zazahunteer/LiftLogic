package com.liftlogic.app.data;

import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads and writes workouts in Cloud Firestore at users/{uid}/workouts/{id}.
 * A workout document holds all its sets, so one read gives the whole session.
 * <p>
 */
public class WorkoutRepository {

    private static final String TAG = "WorkoutRepository";

    private final CollectionReference workouts;
    private final String uid;
    private final Map<String, String> inFlight = new HashMap<>();
    private final Set<String> pendingDeletes = new HashSet<>();

    public WorkoutRepository(String uid) {
        this.uid = uid;
        workouts = Backend.db()
                .collection("users").document(uid).collection("workouts");
    }

    /** A fresh id for a new workout. No network is needed for this. */
    public String newId() {
        return workouts.document().getId();
    }

    /** The newest workouts first, from the phone or from the server. */
    public void loadRecent(int limit, Source source, DataCallback<List<Workout>> callback) {
        Reading.answer(workouts.orderBy("dateMillis", Query.Direction.DESCENDING).limit(limit).get(source),
                WorkoutRepository::toWorkouts, callback);
    }

    private static List<Workout> toWorkouts(QuerySnapshot snapshot) {
        List<Workout> result = new ArrayList<>();
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            Workout workout = document.toObject(Workout.class);
            if (workout != null) {
                workout.setId(document.getId());
                result.add(workout);
            }
        }
        return result;
    }

    public void replayPending() {
        for (Workout pending : LocalWorkoutJournal.merge(Collections.emptyList())) {
            save(pending);
        }
        for (String id : LocalWorkoutJournal.deletedIds()) {
            workouts.document(id).delete()
                    .addOnSuccessListener(done -> LocalWorkoutJournal.acknowledge(uid, id, "deleted"));
        }
    }

    public void save(Workout workout) {
        queue(workout, LocalWorkoutJournal.save(workout));
    }

    public void queue(Workout workout, String version) {
        String id = workout.getId();
        if (inFlight.containsKey(id)) {
            return;
        }
        inFlight.put(id, version);
    }

    public void delete(String workoutId) {
        LocalWorkoutJournal.delete(workoutId);
        if (inFlight.containsKey(workoutId)) {
            pendingDeletes.add(workoutId);
            return;
        }
        workouts.document(workoutId).delete()
                .addOnSuccessListener(done -> LocalWorkoutJournal.acknowledge(uid, workoutId, "deleted"))
                .addOnFailureListener(error -> Log.w(TAG, "Workout was not deleted", error));
    }
}
