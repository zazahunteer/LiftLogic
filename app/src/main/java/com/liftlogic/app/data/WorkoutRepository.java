package com.liftlogic.app.data;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes workouts in Cloud Firestore at users/{uid}/workouts/{id}.
 * A workout document holds all its sets, so one read gives the whole session.
 * <p>
 */
public class WorkoutRepository {
    private final CollectionReference workouts;
    private final String uid;
    private final Map<String, String> inFlight = new HashMap<>();

    public WorkoutRepository(String uid) {
        this.uid = uid;
        workouts = Backend.db()
                .collection("users").document(uid).collection("workouts");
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
}
