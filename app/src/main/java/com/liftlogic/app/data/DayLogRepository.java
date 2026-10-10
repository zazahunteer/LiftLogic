package com.liftlogic.app.data;

import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.engine.FieldChanges;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads and writes the day documents (check-in, sleep by hand, food) in
 * Cloud Firestore at users/{uid}/days/{epochDay}.
 *
 * The document id is the day itself, so saving the same day twice changes
 * one document and can never create a second copy.
 */
public class DayLogRepository {

    private static final String TAG = "DayLogRepository";

    private final CollectionReference days;

    private final FieldChanges changes = new FieldChanges();

    public DayLogRepository(String uid) {
        this(Backend.db(), uid);
    }

    DayLogRepository(FirebaseFirestore db, String uid) {
        days = db.collection("users").document(uid).collection("days");
    }

    private static String id(DayLog day) {
        return String.valueOf(day.getEpochDay());
    }

    /** This day came from the cloud, so only later changes are new. */
    void remember(DayLog day) {
        changes.remember(id(day), day);
    }

    /** The newest days first, from the phone or from the server. */
    public void loadRecent(int limit, Source source, DataCallback<List<DayLog>> callback) {
        Reading.answer(days.orderBy("epochDay", Query.Direction.DESCENDING).limit(limit).get(source),
                DayLogRepository::toDays, callback);
    }

    private static List<DayLog> toDays(QuerySnapshot snapshot) {
        List<DayLog> result = new ArrayList<>();
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            DayLog day = document.toObject(DayLog.class);
            if (day != null) {
                result.add(day);
            }
        }
        return result;
    }

    /**
     * Sends the parts of the day that changed: the food typed on one phone and the check-in
     * answered on another are both kept.
     */
    public void save(DayLog day) {
        String id = id(day);
        List<String> fields = changes.since(id, day, new DayLog());
        if (fields.isEmpty()) {
            return;
        }
        changes.remember(id, day);
        days.document(id).set(day, SetOptions.mergeFields(fields))
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Day was not saved", error);
                    changes.notSaved(id, fields);
                });
    }
}
