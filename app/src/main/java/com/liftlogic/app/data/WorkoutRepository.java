package com.liftlogic.app.data;

import android.util.Log;

import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import com.google.gson.Gson;
import com.liftlogic.app.core.engine.WorkoutMerge;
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
    private static final Gson JSON = new Gson();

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

    /** The next older workouts, with the ones of this moment. */
    void loadUpTo(long millis, int limit, Source source, DataCallback<List<Workout>> callback) {
        Reading.answer(workouts.whereLessThanOrEqualTo("dateMillis", millis)
                .orderBy("dateMillis", Query.Direction.DESCENDING).limit(limit).get(source),
                WorkoutRepository::toWorkouts, callback);
    }

    /** How many workouts the server has. It costs one read, not one for each. */
    void count(DataCallback<Long> callback) {
        workouts.orderBy("dateMillis").count().get(AggregateSource.SERVER)
                .addOnSuccessListener(answer -> callback.onSuccess(answer.getCount()))
                .addOnFailureListener(callback::onError);
    }

    private static List<Workout> toWorkouts(QuerySnapshot snapshot) {
        List<Workout> result = new ArrayList<>();
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            Workout workout = document.toObject(Workout.class);
            if (workout != null) {
                workout.setId(document.getId());
                WorkoutMerge.normalize(workout);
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
        Workout copy = JSON.fromJson(JSON.toJson(workout), Workout.class);
        DocumentReference ref = workouts.document(id);
        Backend.db().runTransaction(transaction -> {
            DocumentSnapshot existing = transaction.get(ref);
            Workout remote = existing.exists() ? existing.toObject(Workout.class) : null;
            Workout merged = WorkoutMerge.merge(remote, copy);
            transaction.set(ref, merged, SetOptions.merge());
            // Merging only adds to a map, so a replacement that was taken back would stay in the cloud.
            transaction.update(ref, "substitutions", merged.getSubstitutions());
            return merged;
        }).addOnSuccessListener(merged -> {
            inFlight.remove(id);
            if (pendingDeletes.remove(id)) {
                delete(id);
                return;
            }
            boolean latest = version.equals(LocalWorkoutJournal.current(uid, id));
            if (latest) {
                AppData.get().acceptSyncedWorkout(uid, merged);
                // A transaction does not update the copy on the phone, and the next start reads that copy.
                // Reading the document back updates it. Until then the journal keeps this version,
                // so a restart can never bring back an older session or start a second one.
                ref.get(Source.SERVER).addOnSuccessListener(fresh -> LocalWorkoutJournal.acknowledge(uid, id, version));
            }
            String pending = LocalWorkoutJournal.current(uid, id);
            if (pending != null && !pending.equals("deleted") && !pending.equals(version)) {
                queue(JSON.fromJson(pending, Workout.class), pending);
            }
        }).addOnFailureListener(error -> {
            inFlight.remove(id);
            if (pendingDeletes.remove(id)) {
                delete(id);
                return;
            }
            Log.w(TAG, "Workout remains saved locally; sync pending", error);
        });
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
