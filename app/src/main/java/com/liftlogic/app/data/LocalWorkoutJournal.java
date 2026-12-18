package com.liftlogic.app.data;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.liftlogic.app.core.engine.RestClock;
import com.liftlogic.app.core.engine.WorkoutMerge;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Synchronous local acknowledgement before UI success; whole-session writes retain stable IDs.
 * <p>
 * ApplySharedPref: every write waits for the disk on purpose, a set must survive a killed process.
 * StaticFieldLeak: the context is the one of the application, it lives as long as the process.
 */
@SuppressLint({"ApplySharedPref", "StaticFieldLeak"})
public final class LocalWorkoutJournal {
    private static Context context;
    private static final Gson JSON = new Gson();

    public static void init(Context c) {
        context = c.getApplicationContext();
    }

    private static SharedPreferences prefs() {
        return context.getSharedPreferences("workout_journal_" + Backend.localScope() + AppData.get().auth().uid(),
                Context.MODE_PRIVATE);
    }

    public static String save(Workout w) {
        String json = JSON.toJson(w);
        if (!prefs().edit().putString(w.getId(), json).commit()) {
            throw new IllegalStateException("Local storage is full");
        }
        return json;
    }

    public static String current(String uid, String id) {
        return context.getSharedPreferences("workout_journal_" + Backend.localScope() + uid, Context.MODE_PRIVATE)
                .getString(id, null);
    }

    public static void acknowledge(String uid, String id, String version) {
        SharedPreferences store =
                context.getSharedPreferences("workout_journal_" + Backend.localScope() + uid, Context.MODE_PRIVATE);
        if (version.equals(store.getString(id, null))) {
            store.edit().remove(id).commit();
        }
    }

    /** How many workouts, new, changed or deleted, the account does not have yet. */
    public static int waiting() {
        return prefs().getAll().size();
    }

    /** The workouts behind {@link #waiting}. */
    static Set<String> waitingIds() {
        return new HashSet<>(prefs().getAll().keySet());
    }

    static void erase(String uid) {
        context.deleteSharedPreferences("workout_journal_" + Backend.localScope() + uid);
    }

    public static List<String> deletedIds() {
        List<String> ids = new ArrayList<>();
        for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
            if ("deleted".equals(entry.getValue())) {
                ids.add(entry.getKey());
            }
        }
        return ids;
    }

    public static void clearRestFor(String id) {
        RestStore store = new RestStore(context);
        RestClock state = store.read();
        if (state != null && id.equals(state.sessionId)) {
            store.clear();
        }
    }

    public static void delete(String id) {
        prefs().edit().putString(id, "deleted").commit();
    }

    public static List<Workout> merge(List<Workout> cloud) {
        Map<String, Workout> all = new LinkedHashMap<>();
        for (Workout w : cloud) {
            all.put(w.getId(), w);
        }
        for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
            String raw = (String) entry.getValue();
            if ("deleted".equals(raw)) {
                all.remove(entry.getKey());
                continue;
            }
            // Sets of another phone may be in the cloud already, so the two copies are joined set by set.
            try {
                all.put(entry.getKey(), WorkoutMerge.merge(all.get(entry.getKey()),
                        JSON.fromJson(raw, Workout.class)));
            } catch (RuntimeException ignored) {
            }
        }
        List<Workout> result = new ArrayList<>(all.values());
        result.sort((a, b) -> Long.compare(b.getDateMillis(), a.getDateMillis()));
        return result;
    }
}
