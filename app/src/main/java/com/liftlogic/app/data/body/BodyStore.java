package com.liftlogic.app.data.body;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.Measurement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The on-device database of one account: body measurements (typed and
 * imported), the import cursors of Health Connect, the user's preferred
 * daily readings and a dated copy of the last good food and sleep read.
 *
 * One file per account ("body_{scope}.db"), so two people on one phone never
 * share a row, and an import that finishes after an account switch can only
 * write into the account that started it.
 *
 * Imported health data stays in this file: it is not uploaded to the app's
 * server. Android backup is off for the app (allowBackup="false").
 *
 * Every method runs on the caller's thread; {@link BodyRepository} calls them
 * on its background thread only. Changes that belong together run in one
 * transaction: an import cursor is saved only together with the rows it read.
 */
public class BodyStore extends SQLiteOpenHelper {
    /** The first version. Later versions add steps in {@link #onUpgrade}. */
    static final int VERSION = 1;

    /** One stream of an import, with its cursor and the result of the last run. */
    public static final class SyncState {
        public String stream;
        public String token;
        public long lastSuccessMillis;
        public long lastAttemptMillis;
        public String lastError;
        public int lastCount;
        /** The time of the newest observation that arrived, 0 when none ever did. */
        public long lastObservationMillis;
    }

    public BodyStore(Context context, String scope) {
        super(context.getApplicationContext(), "body_" + scope + ".db", null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE measurement (id TEXT PRIMARY KEY, metric TEXT NOT NULL, side TEXT, "
                + "value REAL NOT NULL, taken_at INTEGER NOT NULL, zone TEXT, local_day INTEGER NOT NULL, "
                + "time_known INTEGER NOT NULL DEFAULT 1, origin TEXT NOT NULL, origin_pkg TEXT, source_id TEXT, "
                + "modified INTEGER NOT NULL, note TEXT, estimate INTEGER NOT NULL DEFAULT 0, "
                + "deleted INTEGER NOT NULL DEFAULT 0, excluded INTEGER NOT NULL DEFAULT 0, "
                + "mirrored INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX measurement_day ON measurement(metric, local_day)");
        db.execSQL("CREATE INDEX measurement_source ON measurement(source_id)");
        db.execSQL("CREATE TABLE preference (key TEXT PRIMARY KEY, value TEXT)");
        db.execSQL("CREATE TABLE sync_state (stream TEXT PRIMARY KEY, token TEXT, last_success INTEGER NOT NULL "
                + "DEFAULT 0, last_attempt INTEGER NOT NULL DEFAULT 0, last_error TEXT, last_count INTEGER NOT NULL "
                + "DEFAULT 0, last_observation INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE day_cache (kind TEXT NOT NULL, day INTEGER NOT NULL, origin TEXT NOT NULL, "
                + "payload TEXT NOT NULL, read_at INTEGER NOT NULL, PRIMARY KEY(kind, day, origin))");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // No older version exists yet. A future version adds its own ALTER steps here,
        // one per version, so a phone that skips a release still upgrades in order.
    }

    /** All rows that are not deleted or excluded by the user. */
    public List<Measurement> active() {
        List<Measurement> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM measurement WHERE deleted = 0 AND excluded = 0 ORDER BY taken_at", null)) {
            while (c.moveToNext()) {
                Measurement m = read(c);
                if (m != null) {
                    result.add(m);
                }
            }
        }
        return result;
    }

    /** Manual rows that the server copy does not have yet (including deletions). */
    public List<Measurement> unmirrored(List<Boolean> deletedOut) {
        List<Measurement> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM measurement WHERE origin = ? AND mirrored = 0", new String[]{"MANUAL"})) {
            while (c.moveToNext()) {
                Measurement m = read(c);
                if (m != null) {
                    result.add(m);
                    deletedOut.add(c.getInt(c.getColumnIndexOrThrow("deleted")) == 1);
                }
            }
        }
        return result;
    }

    /** Saves a typed measurement. It is durable when this returns. */
    public void putManual(Measurement m) {
        ContentValues values = values(m);
        values.put("deleted", 0);
        values.put("mirrored", 0);
        getWritableDatabase().insertWithOnConflict("measurement", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Marks a typed measurement as deleted; the row stays until the server copy knows it. */
    public void deleteManual(String id, long when) {
        ContentValues values = new ContentValues();
        values.put("deleted", 1);
        values.put("mirrored", 0);
        values.put("modified", when);
        getWritableDatabase().update("measurement", values, "id = ? AND origin = ?", new String[]{id, "MANUAL"});
    }

    public void markMirrored(String id) {
        ContentValues values = new ContentValues();
        values.put("mirrored", 1);
        getWritableDatabase().update("measurement", values, "id = ?", new String[]{id});
    }

    /** A server copy of a typed measurement, applied when it is newer than the phone's. */
    public void applyMirror(Measurement remote, boolean deleted) {
        SQLiteDatabase db = getWritableDatabase();
        long localModified = -1;
        try (Cursor c = db.rawQuery("SELECT modified FROM measurement WHERE id = ?", new String[]{remote.id})) {
            if (c.moveToFirst()) {
                localModified = c.getLong(0);
            }
        }
        if (localModified >= remote.modifiedMillis) {
            return;
        }
        ContentValues values = values(remote);
        values.put("deleted", deleted ? 1 : 0);
        values.put("mirrored", 1);
        db.insertWithOnConflict("measurement", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Hides an imported reading on this phone. A later sync keeps it hidden. */
    public void setExcluded(String id, boolean excluded) {
        ContentValues values = new ContentValues();
        values.put("excluded", excluded ? 1 : 0);
        getWritableDatabase().update("measurement", values, "id = ?", new String[]{id});
    }

    /**
     * One page of an import, in one transaction: new and changed records,
     * records the source deleted, and the cursor after them. If anything
     * fails, nothing is saved, and the old cursor is read again next time.
     *
     * @param deletedSourceIds Health Connect record ids the source deleted
     */
    public void applyImport(List<Measurement> upserts, List<String> deletedSourceIds, SyncState state) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            upsertImported(db, upserts);
            for (String sourceId : deletedSourceIds) {
                db.delete("measurement", "origin = ? AND source_id = ?", new String[]{"HEALTH_CONNECT", sourceId});
            }
            writeState(db, state);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /**
     * A full re-read of the readable window replaced an expired cursor:
     * imported rows of these metrics inside the window that the source no
     * longer has are removed. Called only after every page was read.
     */
    public void reconcileWindow(List<Measurement> fresh, Set<BodyMetric> metrics, long fromMillis, SyncState state) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Set<String> keep = new HashSet<>();
            for (Measurement m : fresh) {
                keep.add(m.id);
            }
            for (BodyMetric metric : metrics) {
                List<String> gone = new ArrayList<>();
                try (Cursor c = db.rawQuery("SELECT id FROM measurement WHERE origin = ? AND metric = ? AND taken_at >= ?",
                        new String[]{"HEALTH_CONNECT", metric.name(), String.valueOf(fromMillis)})) {
                    while (c.moveToNext()) {
                        if (!keep.contains(c.getString(0))) {
                            gone.add(c.getString(0));
                        }
                    }
                }
                for (String id : gone) {
                    db.delete("measurement", "id = ?", new String[]{id});
                }
            }
            upsertImported(db, fresh);
            writeState(db, state);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void upsertImported(SQLiteDatabase db, List<Measurement> upserts) {
        for (Measurement m : upserts) {
            boolean excluded = false;
            try (Cursor c = db.rawQuery("SELECT excluded FROM measurement WHERE id = ?", new String[]{m.id})) {
                // A user's "hide this reading" outlives a re-sync of the same record.
                excluded = c.moveToFirst() && c.getInt(0) == 1;
            }
            ContentValues values = values(m);
            values.put("excluded", excluded ? 1 : 0);
            values.put("deleted", 0);
            values.put("mirrored", 1); // imported rows are never uploaded
            db.insertWithOnConflict("measurement", null, values, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    /** "Remove imported history": every imported row, cursor and cached day, in one step. */
    public void removeImported() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("measurement", "origin = ?", new String[]{"HEALTH_CONNECT"});
            db.delete("sync_state", null, null);
            db.delete("day_cache", null, null);
            db.delete("preference", "key LIKE ?", new String[]{"preferred:%"});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void setPref(String key, String value) {
        if (value == null) {
            getWritableDatabase().delete("preference", "key = ?", new String[]{key});
            return;
        }
        ContentValues values = new ContentValues();
        values.put("key", key);
        values.put("value", value);
        getWritableDatabase().insertWithOnConflict("preference", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Preferences whose key starts with a prefix, without the prefix. */
    public Map<String, String> prefs(String prefix) {
        Map<String, String> result = new HashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT key, value FROM preference WHERE key LIKE ?",
                new String[]{prefix + "%"})) {
            while (c.moveToNext()) {
                result.put(c.getString(0).substring(prefix.length()), c.getString(1));
            }
        }
        return result;
    }

    public SyncState state(String stream) {
        SyncState state = new SyncState();
        state.stream = stream;
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM sync_state WHERE stream = ?",
                new String[]{stream})) {
            if (c.moveToFirst()) {
                state.token = c.getString(c.getColumnIndexOrThrow("token"));
                state.lastSuccessMillis = c.getLong(c.getColumnIndexOrThrow("last_success"));
                state.lastAttemptMillis = c.getLong(c.getColumnIndexOrThrow("last_attempt"));
                state.lastError = c.getString(c.getColumnIndexOrThrow("last_error"));
                state.lastCount = c.getInt(c.getColumnIndexOrThrow("last_count"));
                state.lastObservationMillis = c.getLong(c.getColumnIndexOrThrow("last_observation"));
            }
        }
        return state;
    }

    /** The newest state among the streams that start with a prefix (for example "scale:"). */
    public SyncState latestState(String prefix) {
        String newest = null;
        try (Cursor c = getReadableDatabase().rawQuery("SELECT stream FROM sync_state WHERE stream LIKE ? "
                + "ORDER BY last_attempt DESC LIMIT 1", new String[]{prefix + "%"})) {
            if (c.moveToFirst()) {
                newest = c.getString(0);
            }
        }
        return newest == null ? null : state(newest);
    }

    public void saveState(SyncState state) {
        writeState(getWritableDatabase(), state);
    }

    private static void writeState(SQLiteDatabase db, SyncState state) {
        ContentValues values = new ContentValues();
        values.put("stream", state.stream);
        values.put("token", state.token);
        values.put("last_success", state.lastSuccessMillis);
        values.put("last_attempt", state.lastAttemptMillis);
        values.put("last_error", state.lastError);
        values.put("last_count", state.lastCount);
        values.put("last_observation", state.lastObservationMillis);
        db.insertWithOnConflict("sync_state", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Replaces the cached days of one kind inside a window; called only after a complete read. */
    public void replaceCache(String kind, long fromDay, Map<Long, Map<String, String>> payloadByDayAndOrigin,
                             long readAtMillis) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("day_cache", "kind = ? AND day >= ?", new String[]{kind, String.valueOf(fromDay)});
            for (Map.Entry<Long, Map<String, String>> day : payloadByDayAndOrigin.entrySet()) {
                for (Map.Entry<String, String> origin : day.getValue().entrySet()) {
                    ContentValues values = new ContentValues();
                    values.put("kind", kind);
                    values.put("day", day.getKey());
                    values.put("origin", origin.getKey());
                    values.put("payload", origin.getValue());
                    values.put("read_at", readAtMillis);
                    db.insert("day_cache", null, values);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** day to (origin to payload), and the read time in {@code readAt[0]}. */
    public Map<Long, Map<String, String>> cache(String kind, long[] readAt) {
        Map<Long, Map<String, String>> result = new HashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT day, origin, payload, read_at FROM day_cache "
                + "WHERE kind = ?", new String[]{kind})) {
            while (c.moveToNext()) {
                Map<String, String> day = result.get(c.getLong(0));
                if (day == null) {
                    day = new HashMap<>();
                    result.put(c.getLong(0), day);
                }
                day.put(c.getString(1), c.getString(2));
                readAt[0] = Math.max(readAt[0], c.getLong(3));
            }
        }
        return result;
    }

    private static ContentValues values(Measurement m) {
        ContentValues values = new ContentValues();
        values.put("id", m.id);
        values.put("metric", m.metric.name());
        values.put("side", m.side);
        values.put("value", m.value);
        values.put("taken_at", m.takenAtMillis);
        values.put("zone", m.zoneId);
        values.put("local_day", m.localDay);
        values.put("time_known", m.timeKnown ? 1 : 0);
        values.put("origin", m.origin.name());
        values.put("origin_pkg", m.originPackage);
        values.put("source_id", m.sourceRecordId);
        values.put("modified", m.modifiedMillis);
        values.put("note", m.note);
        values.put("estimate", m.deviceEstimate ? 1 : 0);
        return values;
    }

    private static Measurement read(Cursor c) {
        BodyMetric metric = BodyMetric.parse(c.getString(c.getColumnIndexOrThrow("metric")));
        if (metric == null) {
            return null; // a kind this version does not know: kept in the file, not shown
        }
        Measurement m = new Measurement();
        m.id = c.getString(c.getColumnIndexOrThrow("id"));
        m.metric = metric;
        m.side = c.getString(c.getColumnIndexOrThrow("side"));
        m.value = c.getDouble(c.getColumnIndexOrThrow("value"));
        m.takenAtMillis = c.getLong(c.getColumnIndexOrThrow("taken_at"));
        m.zoneId = c.getString(c.getColumnIndexOrThrow("zone"));
        m.localDay = c.getLong(c.getColumnIndexOrThrow("local_day"));
        m.timeKnown = c.getInt(c.getColumnIndexOrThrow("time_known")) == 1;
        try {
            m.origin = Measurement.Origin.valueOf(c.getString(c.getColumnIndexOrThrow("origin")));
        } catch (IllegalArgumentException unknown) {
            return null;
        }
        m.originPackage = c.getString(c.getColumnIndexOrThrow("origin_pkg"));
        m.sourceRecordId = c.getString(c.getColumnIndexOrThrow("source_id"));
        m.modifiedMillis = c.getLong(c.getColumnIndexOrThrow("modified"));
        m.note = c.getString(c.getColumnIndexOrThrow("note"));
        m.deviceEstimate = c.getInt(c.getColumnIndexOrThrow("estimate")) == 1;
        return m;
    }
}
