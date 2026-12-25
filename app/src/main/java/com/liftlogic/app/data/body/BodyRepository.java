package com.liftlogic.app.data.body;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.SetOptions;
import com.liftlogic.app.core.body.BodyLedger;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.body.MeasurementCopy;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Backend;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.DayLog;
import com.liftlogic.app.data.ai.UserScope;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The body measurements of the signed-in account: one place that every
 * screen reads (Body in Progress, Today's shortcut, Food, Coach).
 *
 * <ul>
 * <li>The database work runs on one background thread; answers come back on
 *     the main thread. A save reports success only after the row is written.</li>
 * <li>Typed measurements are also copied to the account on the server
 *     (users/{uid}/measurements, without the note), like the older weight in
 *     the day documents, so they survive a new phone. Readings imported from
 *     Health Connect stay on this phone only.</li>
 * <li>The weight of older day documents is shown as dated readings without a
 *     time ("earlier weigh-in"). Profile weight is never turned into a reading.</li>
 * </ul>
 */
public final class BodyRepository {
    private static final String TAG = "BodyRepository";
    static final String PREFERRED = "preferred:";
    private static final String KEY_SCALE = "setting:scale_import";
    private static final String KEY_COMPOSITION = "setting:composition_import";
    private static final String KEY_TODAY = "setting:weight_on_today";
    private static final String KEY_FOLLOWED = "setting:followed";
    private static final String KEY_LAST_FIELD = "setting:last_field";
    private static final String KEY_SCALE_SOURCE = "setting:scale_source";
    private static final String KEY_SLEEP_SOURCE = "setting:sleep_source";

    private static BodyRepository current;

    private final String uid;
    private final BodyStore store;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Runnable> observers = new LinkedHashSet<>();

    private List<Measurement> stored = new ArrayList<>();
    private Map<String, String> preferred = new HashMap<>();
    private Map<String, String> settings = new HashMap<>();
    private boolean loaded;
    private boolean closed;

    private BodyRepository(Context context, String uid) {
        this.uid = uid;
        this.store = new BodyStore(context, Backend.localScope() + UserScope.of(uid));
    }

    /** The repository of the signed-in account, or null when nobody is signed in. */
    public static synchronized BodyRepository get(Context context) {
        String uid = AppData.get().auth().uid();
        if (uid == null) {
            signOut();
            return null;
        }
        if (current == null || !current.uid.equals(uid)) {
            signOut();
            current = new BodyRepository(context, uid);
            current.load();
        }
        return current;
    }

    /** Forgets the open account. Its file stays on the phone for its next sign in. */
    public static synchronized void signOut() {
        if (current != null) {
            current.closed = true;
            current.observers.clear();
            BodyStore store = current.store;
            current.worker.execute(store::close);
            current.worker.shutdown();
            current = null;
        }
    }

    public String uid() {
        return uid;
    }

    /** True while this is still the signed-in account; an import checks it before it commits. */
    public boolean isCurrent() {
        return !closed && Objects.equals(uid, AppData.get().auth().uid());
    }

    public boolean isLoaded() {
        return loaded;
    }

    public void observe(Runnable observer) {
        observers.add(observer);
    }

    public void unobserve(Runnable observer) {
        observers.remove(observer);
    }

    private void changed() {
        for (Runnable observer : new ArrayList<>(observers)) {
            observer.run();
        }
    }

    /** Runs database work on the background thread of this account. */
    void run(Runnable work) {
        if (!closed) {
            worker.execute(work);
        }
    }

    BodyStore store() {
        return store;
    }

    void post(Runnable task) {
        main.post(task);
    }

    /** Reads the file again and tells the screens. */
    public void load() {
        run(() -> {
            List<Measurement> rows = store.active();
            Map<String, String> prefs = store.prefs(PREFERRED);
            Map<String, String> setting = store.prefs("setting:");
            main.post(() -> {
                if (closed) {
                    return;
                }
                stored = rows;
                preferred = prefs;
                settings = setting;
                loaded = true;
                changed();
            });
        });
        pullMirror();
    }

    /** Every reading on this phone plus the dated weights of older day documents. Oldest first. */
    public List<Measurement> all() {
        List<Measurement> result = new ArrayList<>(stored);
        for (DayLog log : AppData.get().days().all().values()) {
            if (log.getWeightKg() != null && BodyMetric.WEIGHT.valid(log.getWeightKg())) {
                result.add(Measurement.legacyDay(log.getEpochDay(), log.getWeightKg(), log.getZoneId()));
            }
        }
        Collections.sort(result, (a, b) -> Long.compare(a.takenAtMillis, b.takenAtMillis));
        return result;
    }

    public List<Measurement> series(String seriesKey) {
        List<Measurement> result = new ArrayList<>();
        for (Measurement m : all()) {
            if (seriesKey.equals(m.seriesKey())) {
                result.add(m);
            }
        }
        return result;
    }

    /** The user's preferred reading per day for a series. */
    public Map<Long, String> preferredFor(String seriesKey) {
        Map<Long, String> result = new HashMap<>();
        String prefix = seriesKey + "@";
        for (Map.Entry<String, String> entry : preferred.entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                try {
                    result.put(Long.parseLong(entry.getKey().substring(prefix.length())), entry.getValue());
                } catch (NumberFormatException damaged) {
                    // ignored: a damaged key never hides a reading
                }
            }
        }
        return result;
    }

    /** One value per day, by the documented rule. */
    public List<BodyLedger.DayValue> daily(String seriesKey) {
        return BodyLedger.daily(all(), seriesKey, preferredFor(seriesKey), preferredSource());
    }

    /** "manual", a package name, or null for any source. */
    public String preferredSource() {
        return settings.get(KEY_SCALE_SOURCE.substring("setting:".length()));
    }

    public String setting(String key) {
        return settings.get(key.substring("setting:".length()));
    }

    public void putSetting(String key, String value) {
        if (value == null) {
            settings.remove(key.substring("setting:".length()));
        } else {
            settings.put(key.substring("setting:".length()), value);
        }
        run(() -> store.setPref(key, value));
        changed();
    }

    public boolean scaleImportEnabled() {
        return "1".equals(setting(KEY_SCALE));
    }

    public void setScaleImportEnabled(boolean enabled) {
        putSetting(KEY_SCALE, enabled ? "1" : null);
    }

    public boolean compositionImportEnabled() {
        return "1".equals(setting(KEY_COMPOSITION));
    }

    public void setCompositionImportEnabled(boolean enabled) {
        putSetting(KEY_COMPOSITION, enabled ? "1" : null);
    }

    /** Null until the user chooses; then the explicit choice. */
    public Boolean weightOnTodayChoice() {
        String value = setting(KEY_TODAY);
        return value == null ? null : "1".equals(value);
    }

    /** "Log weight" on Today: the user's choice, else shown once weight is tracked (a reading or scale import). */
    public boolean weightOnToday() {
        Boolean choice = weightOnTodayChoice();
        if (choice != null) {
            return choice;
        }
        if (scaleImportEnabled()) {
            return true;
        }
        for (Measurement m : all()) {
            if (m.metric == BodyMetric.WEIGHT) {
                return true;
            }
        }
        return false;
    }

    public void setWeightOnToday(boolean shown) {
        putSetting(KEY_TODAY, shown ? "1" : "0");
    }

    /** The metrics the user follows on the Body screen; weight and waist by default. */
    public List<BodyMetric> followed() {
        List<BodyMetric> result = new ArrayList<>();
        String value = setting(KEY_FOLLOWED);
        if (value == null) {
            result.add(BodyMetric.WEIGHT);
            result.add(BodyMetric.WAIST);
            return result;
        }
        for (String name : value.split(",")) {
            BodyMetric metric = BodyMetric.parse(name);
            if (metric != null) {
                result.add(metric);
            }
        }
        return result;
    }

    public void setFollowed(List<BodyMetric> metrics) {
        List<String> names = new ArrayList<>();
        for (BodyMetric metric : metrics) {
            names.add(metric.name());
        }
        putSetting(KEY_FOLLOWED, String.join(",", names));
    }

    public void setPreferredSource(String source) {
        putSetting(KEY_SCALE_SOURCE, source);
    }

    /** The app the user chose for sleep, or null for "the one with the most nights". */
    public String sleepSource() {
        return setting(KEY_SLEEP_SOURCE);
    }

    public void setSleepSource(String source) {
        putSetting(KEY_SLEEP_SOURCE, source);
    }

    /**
     * Saves a typed reading (new or edited). The callback hears success only
     * after the row is in the file; then the server copy is sent separately.
     */
    public void saveManual(Measurement m, DataCallback<Void> callback) {
        if (m.origin == Measurement.Origin.LEGACY_DAY) {
            saveLegacy(m, callback);
            return;
        }
        Measurement row = m.copy();
        row.modifiedMillis = System.currentTimeMillis();
        run(() -> {
            try {
                store.putManual(row);
                store.setPref(KEY_LAST_FIELD, row.metric.name());
            } catch (RuntimeException failure) {
                main.post(() -> callback.onError(failure));
                return;
            }
            main.post(() -> {
                if (closed) {
                    return;
                }
                replaceInMemory(row);
                settings.put(KEY_LAST_FIELD.substring("setting:".length()), row.metric.name());
                changed();
                callback.onSuccess(null);
                mirror(row, false);
            });
        });
    }

    /** Deletes a typed reading, or hides an imported one on this phone. */
    public void delete(Measurement m, DataCallback<Void> callback) {
        if (m.origin == Measurement.Origin.LEGACY_DAY) {
            DayLog log = AppData.get().days().of(m.localDay);
            if (log != null) {
                log.setWeightKg(null);
                AppData.get().days().save(log);
            }
            changed();
            callback.onSuccess(null);
            return;
        }
        Measurement mark = m.deletedAt(System.currentTimeMillis());
        run(() -> {
            try {
                if (m.isImported()) {
                    store.setExcluded(m.id, true);
                } else {
                    store.deleteManual(m.id, mark.modifiedMillis);
                }
            } catch (RuntimeException failure) {
                main.post(() -> callback.onError(failure));
                return;
            }
            main.post(() -> {
                if (closed) {
                    return;
                }
                removeFromMemory(m.id);
                changed();
                callback.onSuccess(null);
                mirror(mark, true);
            });
        });
    }

    /** Undo of a delete. */
    public void restore(Measurement m, DataCallback<Void> callback) {
        if (m.isImported()) {
            run(() -> {
                store.setExcluded(m.id, false);
                main.post(() -> {
                    replaceInMemory(m);
                    changed();
                    callback.onSuccess(null);
                });
            });
        } else {
            saveManual(m, callback);
        }
    }

    /** Marks one reading as the one that stands for its day, or clears the choice with null. */
    public void setPreferred(String seriesKey, long day, String measurementId) {
        String key = PREFERRED + seriesKey + "@" + day;
        if (measurementId == null) {
            preferred.remove(key.substring(PREFERRED.length()));
        } else {
            preferred.put(key.substring(PREFERRED.length()), measurementId);
        }
        run(() -> store.setPref(key, measurementId));
        changed();
    }

    /** "Remove imported history": every imported reading, cursor and cached day of this account. */
    public void removeImported(Runnable done) {
        run(() -> {
            store.removeImported();
            store.setPref(KEY_SCALE, null);
            store.setPref(KEY_COMPOSITION, null);
            main.post(() -> {
                List<Measurement> kept = new ArrayList<>();
                for (Measurement m : stored) {
                    if (!m.isImported()) {
                        kept.add(m);
                    }
                }
                stored = kept;
                settings.remove(KEY_SCALE.substring("setting:".length()));
                settings.remove(KEY_COMPOSITION.substring("setting:".length()));
                List<String> stale = new ArrayList<>();
                for (Map.Entry<String, String> entry : preferred.entrySet()) {
                    if (entry.getValue().startsWith("hc:")) {
                        stale.add(entry.getKey());
                    }
                }
                for (String key : stale) {
                    preferred.remove(key);
                }
                changed();
                done.run();
            });
        });
    }

    /** The last scale import of this account (last success, newest reading, last error), or null. */
    public void scaleState(DataCallback<BodyStore.SyncState> callback) {
        run(() -> {
            BodyStore.SyncState state = store.latestState("scale:");
            main.post(() -> callback.onSuccess(state));
        });
    }

    /** True while a scale sync of this account runs. */
    public boolean scaleSyncRunning() {
        return SyncGate.running(uid + "|scale");
    }

    /** Called by the importer after a committed page, so the screens show it. */
    void reloadAfterImport() {
        run(() -> {
            List<Measurement> rows = store.active();
            main.post(() -> {
                if (!closed) {
                    stored = rows;
                    changed();
                }
            });
        });
    }

    private void saveLegacy(Measurement m, DataCallback<Void> callback) {
        // An older weight lives in its day document; a correction is written there.
        DayLog log = AppData.get().days().ofOrNew(m.localDay);
        log.setWeightKg(m.value);
        AppData.get().days().save(log);
        changed();
        callback.onSuccess(null);
    }

    private void replaceInMemory(Measurement row) {
        List<Measurement> next = new ArrayList<>();
        for (Measurement m : stored) {
            if (!m.id.equals(row.id)) {
                next.add(m);
            }
        }
        next.add(row);
        Collections.sort(next, (a, b) -> Long.compare(a.takenAtMillis, b.takenAtMillis));
        stored = next;
    }

    private void removeFromMemory(String id) {
        List<Measurement> next = new ArrayList<>();
        for (Measurement m : stored) {
            if (!m.id.equals(id)) {
                next.add(m);
            }
        }
        stored = next;
    }

    private CollectionReference mirrorCollection() {
        return Backend.db().collection("users").document(uid).collection("measurements");
    }

    private void mirror(Measurement m, boolean deleted) {
        if (m.origin != Measurement.Origin.MANUAL || closed) {
            return;
        }
        try {
            mirrorCollection().document(m.id).set(MeasurementCopy.of(m, deleted), SetOptions.merge())
                    .addOnSuccessListener(ignored -> run(() -> store.markMirrored(m.id)))
                    .addOnFailureListener(error -> Log.w(TAG, "Measurement copy not sent yet"));
        } catch (RuntimeException noBackend) {
            Log.w(TAG, "Measurement copy not sent: no backend");
        }
    }

    /** Applies newer server copies and sends the rows the server does not have yet. */
    private void pullMirror() {
        try {
            mirrorCollection().get().addOnSuccessListener(snapshot -> {
                List<DocumentSnapshot> documents = snapshot.getDocuments();
                run(() -> {
                    for (DocumentSnapshot document : documents) {
                        Measurement remote = fromMirror(document);
                        if (remote != null) {
                            store.applyMirror(remote, Boolean.TRUE.equals(document.getBoolean("deleted")));
                        }
                    }
                    List<Boolean> deleted = new ArrayList<>();
                    List<Measurement> pending = store.unmirrored(deleted);
                    List<Measurement> rows = store.active();
                    main.post(() -> {
                        if (closed) {
                            return;
                        }
                        stored = rows;
                        changed();
                        for (int i = 0; i < pending.size(); i++) {
                            mirror(pending.get(i), deleted.get(i));
                        }
                    });
                });
            }).addOnFailureListener(error -> Log.w(TAG, "Measurement copies not read yet"));
        } catch (RuntimeException noBackend) {
            Log.w(TAG, "Measurement copies not read: no backend");
        }
    }

    private static Measurement fromMirror(DocumentSnapshot document) {
        BodyMetric metric = BodyMetric.parse(document.getString("metric"));
        Double value = document.getDouble("value");
        Long takenAt = document.getLong("takenAt");
        Long modified = document.getLong("modified");
        if (metric == null || value == null || takenAt == null || modified == null) {
            return null;
        }
        String zone = document.getString("zone");
        Measurement m = Measurement.manual(document.getId(), metric, document.getString("side"), value, takenAt,
                zoneOf(zone));
        m.modifiedMillis = modified;
        return m;
    }

    private static ZoneId zoneOf(String zone) {
        try {
            return zone == null ? ZoneId.systemDefault() : ZoneId.of(zone);
        } catch (RuntimeException unknown) {
            return ZoneId.systemDefault();
        }
    }
}
