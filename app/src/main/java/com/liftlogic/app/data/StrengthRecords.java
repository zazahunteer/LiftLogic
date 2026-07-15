package com.liftlogic.app.data;

import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.model.StrengthRecord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The strength results the user wrote down by hand. They touch no workout, set, volume
 * or personal-record data. Screens reach them through {@link AppData#strength()}.
 */
public final class StrengthRecords {
    /** Null when nobody is signed in. */
    private StrengthRecordRepository repository;
    /** Newest first; null until first loaded for this account. */
    private List<StrengthRecord> records;

    StrengthRecords(StrengthRecordRepository repository) {
        this.repository = repository;
    }

    /** Signed out: answers that are still on their way are not for the next user. */
    void close() {
        repository = null;
        records = null;
    }

    /** The records already in memory, or null when they were not loaded yet. */
    public List<StrengthRecord> cached() {
        return records;
    }

    /**
     * Loads the records: the phone copy first (answers at once, also offline), then the
     * server copy when it arrives. The callback may therefore run twice.
     */
    public void load(DataCallback<List<StrengthRecord>> callback) {
        StrengthRecordRepository source = repository;
        if (source == null) {
            callback.onError(new IllegalStateException("Nobody is signed in"));
            return;
        }
        source.load(Source.CACHE, new DataCallback<List<StrengthRecord>>() {
            @Override
            public void onSuccess(List<StrengthRecord> cached) {
                if (source != repository) {
                    return; // signed out meanwhile
                }
                // An empty copy may also mean that this phone has not asked the server yet.
                if (!cached.isEmpty()) {
                    records = new ArrayList<>(cached);
                    callback.onSuccess(records);
                }
                loadFromServer(source, callback);
            }

            @Override
            public void onError(Exception error) {
                loadFromServer(source, callback);
            }
        });
    }

    private void loadFromServer(StrengthRecordRepository source, DataCallback<List<StrengthRecord>> callback) {
        source.load(Source.SERVER, new DataCallback<List<StrengthRecord>>() {
            @Override
            public void onSuccess(List<StrengthRecord> fresh) {
                if (source != repository) {
                    return;
                }
                records = new ArrayList<>(fresh);
                callback.onSuccess(records);
            }

            @Override
            public void onError(Exception error) {
                if (records == null) {
                    callback.onError(error);
                }
                // Offline with a phone copy: the phone copy stays the answer.
            }
        });
    }

    /**
     * Saves a manual record on the phone at once and in the cloud when possible. It touches
     * no workout, set, volume or personal-record data.
     */
    public void save(StrengthRecord record, DataCallback<Void> onServerError) {
        if (repository == null) {
            throw new IllegalStateException("Nobody is signed in");
        }
        long now = System.currentTimeMillis();
        if (record.getCreatedAt() == 0) {
            record.setCreatedAt(now);
        }
        record.setUpdatedAt(now);
        repository.save(record, onServerError);
        if (records == null) {
            records = new ArrayList<>();
        }
        for (int i = 0; i < records.size(); i++) {
            if (record.getId().equals(records.get(i).getId())) {
                records.remove(i);
                break;
            }
        }
        records.add(record);
        Collections.sort(records, (a, b) -> a.getEpochDay() != b.getEpochDay()
                ? Long.compare(b.getEpochDay(), a.getEpochDay()) : Long.compare(b.getUpdatedAt(), a.getUpdatedAt()));
    }

    public void delete(StrengthRecord record, DataCallback<Void> onServerError) {
        if (repository == null || record.getId() == null) {
            throw new IllegalStateException("Nothing to delete");
        }
        repository.delete(record.getId(), onServerError);
        if (records != null) {
            records.remove(record);
        }
    }
}
