package com.liftlogic.app.data;

import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.model.StrengthRecord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reads and writes the manual strength records at users/{uid}/strengthRecords/{id}.
 *
 * Like every write of the app, Firestore stores the change on the phone first and sends it
 * when there is a connection. The local commit happens before the server answers, so the
 * screen confirms "saved on this device" right away and keeps sync status separate.
 */
public class StrengthRecordRepository {

    private static final String TAG = "StrengthRecords";

    private final CollectionReference records;

    public StrengthRecordRepository(String uid) {
        records = Backend.db().collection("users").document(uid).collection("strengthRecords");
    }

    /** All records, newest lift first. */
    public void load(Source source, DataCallback<List<StrengthRecord>> callback) {
        records.get(source)
                .addOnSuccessListener(snapshot -> {
                    List<StrengthRecord> result = new ArrayList<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        StrengthRecord record = document.toObject(StrengthRecord.class);
                        if (record != null) {
                            record.setId(document.getId());
                            result.add(record);
                        }
                    }
                    Collections.sort(result, (a, b) -> a.getEpochDay() != b.getEpochDay()
                            ? Long.compare(b.getEpochDay(), a.getEpochDay())
                            : Long.compare(b.getUpdatedAt(), a.getUpdatedAt()));
                    callback.onSuccess(result);
                })
                .addOnFailureListener(callback::onError);
    }

    /**
     * Saves the record. A new record gets its id here, before the write, so a repeated tap
     * writes the same document again instead of a second record.
     *
     * @param onServerError called only if the cloud rejects the write later (rules, quota)
     */
    public void save(StrengthRecord record, DataCallback<Void> onServerError) {
        if (record.getId() == null) {
            record.setId(records.document().getId());
        }
        records.document(record.getId()).set(record)
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Strength record was not saved", error);
                    onServerError.onError(error);
                });
    }

    public void delete(String id, DataCallback<Void> onServerError) {
        records.document(id).delete()
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Strength record was not deleted", error);
                    onServerError.onError(error);
                });
    }
}
