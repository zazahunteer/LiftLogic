package com.liftlogic.app.data;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import com.google.gson.Gson;
import com.liftlogic.app.core.engine.RestClock;

/** One durable timer per authenticated account. Reads never start services or alerts. */
public final class RestStore {
    /** One for all: the countdown on the screen reads the clock twice a second. */
    private static final Gson JSON = new Gson();
    private final Context context;
    private final SharedPreferences prefs;

    public RestStore(Context c) {
        context = c.getApplicationContext();
        String uid = AppData.get().auth().uid();
        prefs = context.getSharedPreferences("rest_" + Backend.localScope() + uid, Context.MODE_PRIVATE);
    }

    public synchronized RestClock read() {
        String json = prefs.getString("clock", null);
        try {
            return json == null ? null : JSON.fromJson(json, RestClock.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public int boot() {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    public long left(RestClock s) {
        return s == null ? 0 : s.left(SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot());
    }

    public boolean save(RestClock s) {
        return prefs.edit().putString("clock", JSON.toJson(s)).commit();
    }

    public void start(String workout, String set, String exercise, int seconds) {
        RestClock s = new RestClock();
        s.start(workout, set, exercise, seconds * 1000L, SystemClock.elapsedRealtime(), System.currentTimeMillis(),
                boot());
        if (!save(s)) {
            throw new IllegalStateException("Unable to persist rest");
        }
    }

    public void adjust(int delta) {
        RestClock s = read();
        if (s != null) {
            s.adjust(delta * 1000L, SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot());
            save(s);
        }
    }

    public void duration(int total) {
        RestClock s = read();
        if (s != null) {
            s.duration(total * 1000L, SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot());
            save(s);
        }
    }

    public void toggle() {
        RestClock s = read();
        if (s != null) {
            s.toggle(SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot());
            save(s);
        }
    }

    /** Remembers what comes next, in case the system ends the app during the rest. */
    public void describe(String text, String speech) {
        RestClock s = read();
        if (s != null) {
            s.nextText = text;
            s.nextSpeech = speech;
            save(s);
        }
    }

    public long lateBy() {
        RestClock s = read();
        return s == null ? 0 : s.lateBy(SystemClock.elapsedRealtime(), boot());
    }

    /** Waits for the disk: a cleared timer must not come back after the process is killed. */
    @SuppressLint("ApplySharedPref")
    public void clear() {
        prefs.edit().remove("clock").commit();
    }

    public void undo(String id) {
        RestClock s = read();
        if (s != null && id != null && id.equals(s.setId)) {
            clear();
        }
    }
}
