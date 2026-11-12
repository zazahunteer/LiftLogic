package com.liftlogic.app.data.body;

import android.content.Context;
import android.content.SharedPreferences;

import com.liftlogic.app.core.insight.Insight;
import com.liftlogic.app.core.insight.InsightPrefs;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Backend;
import com.liftlogic.app.data.ai.UserScope;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.Map;

/**
 * Keeps the learned insight preferences of one account on the phone, as one
 * small JSON text. They are display preferences only: they never leave the
 * phone and never change a measurement.
 */
public final class InsightPrefsStore {

    private static final String KEY = "insight_prefs";

    private InsightPrefsStore() {
    }

    private static SharedPreferences file(Context context) {
        String uid = AppData.get().auth().uid();
        String scope = uid == null ? "none" : Backend.localScope() + UserScope.of(uid);
        return context.getApplicationContext().getSharedPreferences("liftlogic_insights_" + scope,
                Context.MODE_PRIVATE);
    }

    public static InsightPrefs load(Context context) {
        InsightPrefs prefs = new InsightPrefs();
        String text = file(context).getString(KEY, null);
        if (text == null) {
            return prefs;
        }
        try {
            JSONObject json = new JSONObject(text);
            JSONArray hidden = json.optJSONArray("hidden");
            for (int i = 0; hidden != null && i < hidden.length(); i++) {
                Insight.Topic topic = topic(hidden.optString(i));
                if (topic != null) {
                    prefs.hidden.add(topic);
                }
            }
            readCounts(json.optJSONObject("useful"), prefs.useful);
            readCounts(json.optJSONObject("less"), prefs.lessLike);
            JSONObject shown = json.optJSONObject("shown");
            if (shown != null) {
                for (Iterator<String> keys = shown.keys(); keys.hasNext(); ) {
                    String key = keys.next();
                    prefs.shownOn.put(key, shown.optLong(key));
                }
            }
            JSONObject until = json.optJSONObject("until");
            JSONObject reason = json.optJSONObject("reason");
            if (until != null) {
                for (Iterator<String> keys = until.keys(); keys.hasNext(); ) {
                    String key = keys.next();
                    prefs.suppressedUntil.put(key, until.optLong(key));
                    try {
                        prefs.suppressedReason.put(key, InsightPrefs.Reason.valueOf(
                                reason == null ? "DISMISSED" : reason.optString(key, "DISMISSED")));
                    } catch (IllegalArgumentException unknown) {
                        prefs.suppressedReason.put(key, InsightPrefs.Reason.DISMISSED);
                    }
                }
            }
        } catch (Exception damaged) {
            return new InsightPrefs(); // damaged preferences fall back to the defaults
        }
        return prefs;
    }

    public static void save(Context context, InsightPrefs prefs) {
        try {
            JSONObject json = new JSONObject();
            JSONArray hidden = new JSONArray();
            for (Insight.Topic topic : prefs.hidden) {
                hidden.put(topic.name());
            }
            json.put("hidden", hidden);
            json.put("useful", counts(prefs.useful));
            json.put("less", counts(prefs.lessLike));
            JSONObject shown = new JSONObject();
            for (Map.Entry<String, Long> entry : prefs.shownOn.entrySet()) {
                shown.put(entry.getKey(), entry.getValue());
            }
            json.put("shown", shown);
            JSONObject until = new JSONObject();
            JSONObject reason = new JSONObject();
            for (Map.Entry<String, Long> entry : prefs.suppressedUntil.entrySet()) {
                until.put(entry.getKey(), entry.getValue());
                InsightPrefs.Reason why = prefs.suppressedReason.get(entry.getKey());
                reason.put(entry.getKey(), why == null ? "DISMISSED" : why.name());
            }
            json.put("until", until);
            json.put("reason", reason);
            file(context).edit().putString(KEY, json.toString()).apply();
        } catch (Exception impossible) {
            // nothing to save
        }
    }

    private static void readCounts(JSONObject json, Map<Insight.Topic, Integer> into) {
        if (json == null) {
            return;
        }
        for (Iterator<String> keys = json.keys(); keys.hasNext(); ) {
            String key = keys.next();
            Insight.Topic topic = topic(key);
            if (topic != null) {
                into.put(topic, json.optInt(key));
            }
        }
    }

    private static JSONObject counts(Map<Insight.Topic, Integer> map) throws Exception {
        JSONObject json = new JSONObject();
        for (Map.Entry<Insight.Topic, Integer> entry : map.entrySet()) {
            json.put(entry.getKey().name(), entry.getValue());
        }
        return json;
    }

    private static Insight.Topic topic(String name) {
        try {
            return Insight.Topic.valueOf(name);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }
}
