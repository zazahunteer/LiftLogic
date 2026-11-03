package com.liftlogic.app.data.health;

import com.liftlogic.app.core.insight.SleepNights;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.core.readiness.ReadinessConfig;
import com.liftlogic.app.data.body.BodyRepository;
import com.liftlogic.app.data.body.HealthCacheStore;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * A dated copy of the last complete Health Connect read of sleep and food, in
 * the account's own database on the phone. When the next read fails (no
 * permission for a moment, Health Connect busy) the screens show this copy
 * with its read time and source, never as fresh data. A disconnected source is
 * different: then nothing is shown. "Remove imported history" deletes the copy.
 */
public final class HealthCache {

    static final String SLEEP = "sleep";
    static final String FOOD = "food";

    private HealthCache() {
    }

    /** Saves a complete read. Called only after every page of every type was read. */
    public static void save(BodyRepository repository, HealthReadResult result) {
        Map<Long, Map<String, String>> sleep = new HashMap<>();
        for (SleepNights.Night night : result.nights) {
            try {
                JSONObject json = new JSONObject();
                json.put("minutes", night.minutes);
                json.put("method", night.method);
                json.put("end", night.endMillis);
                json.put("naps", night.naps);
                json.put("napMinutes", night.napMinutes);
                one(sleep, night.wakeDay).put(night.origin, json.toString());
            } catch (JSONException impossible) {
                // a number that is not finite: that night is not cached
            }
        }
        Map<Long, Map<String, String>> food = new HashMap<>();
        for (Map.Entry<String, Map<Long, NutritionDay>> source : result.nutritionBySource.entrySet()) {
            for (Map.Entry<Long, NutritionDay> day : source.getValue().entrySet()) {
                try {
                    JSONObject json = new JSONObject();
                    NutritionDay n = day.getValue();
                    putIfKnown(json, "kcal", n.getKcal());
                    putIfKnown(json, "protein", n.getProteinG());
                    putIfKnown(json, "carbs", n.getCarbsG());
                    putIfKnown(json, "fat", n.getFatG());
                    json.put("updated", n.getUpdatedAt());
                    one(food, day.getKey()).put(source.getKey(), json.toString());
                } catch (JSONException impossible) {
                    // skipped
                }
            }
        }
        long fromDay = result.fromDay;
        long readAt = result.readAtMillis;
        HealthCacheStore.replace(repository, SLEEP, fromDay, sleep, readAt);
        HealthCacheStore.replace(repository, FOOD, fromDay, food, readAt);
    }

    /** Builds a result marked as cached from the saved copy, or null when there is none. */
    public static void load(BodyRepository repository, String preferredSleepOrigin,
                            Consumer<HealthReadResult> done) {
        HealthCacheStore.read(repository, new String[]{SLEEP, FOOD}, (payloads, readAt) -> {
            if (readAt <= 0) {
                done.accept(null);
                return;
            }
            HealthReadResult result = new HealthReadResult();
            result.cached = true;
            result.readAtMillis = readAt;
            Map<Long, DayMetrics> days = new TreeMap<>();
            Map<Long, Map<String, String>> sleep = payloads.get(SLEEP);
            String origin = chooseOrigin(sleep, preferredSleepOrigin, result.sleepDaysBySource);
            result.sleepSource = origin;
            if (origin != null) {
                for (Map.Entry<Long, Map<String, String>> day : sleep.entrySet()) {
                    String text = day.getValue().get(origin);
                    if (text == null) {
                        continue;
                    }
                    try {
                        JSONObject json = new JSONObject(text);
                        SleepNights.Night night = new SleepNights.Night(day.getKey(), origin,
                                json.getDouble("minutes"), json.getString("method"), json.getLong("end"),
                                json.optDouble("napMinutes", 0), json.optInt("naps", 0));
                        result.nights.add(night);
                        DayMetrics metrics = new DayMetrics(day.getKey());
                        metrics.sleepMinutes = night.minutes;
                        metrics.sleepEndMillis = night.endMillis;
                        metrics.sleepSourceQuality = ReadinessConfig.SOURCE_DEVICE;
                        metrics.sleepMethod = night.method;
                        metrics.sleepOrigin = origin;
                        metrics.napMinutes = night.naps > 0 ? night.napMinutes : null;
                        days.put(day.getKey(), metrics);
                    } catch (JSONException damaged) {
                        // a damaged row is skipped, never shown as zero
                    }
                }
            }
            Map<Long, Map<String, String>> food = payloads.get(FOOD);
            if (food != null) {
                for (Map.Entry<Long, Map<String, String>> day : food.entrySet()) {
                    for (Map.Entry<String, String> source : day.getValue().entrySet()) {
                        try {
                            JSONObject json = new JSONObject(source.getValue());
                            NutritionDay n = new NutritionDay();
                            n.setSource(source.getKey());
                            n.setKcal(known(json, "kcal"));
                            n.setProteinG(known(json, "protein"));
                            n.setCarbsG(known(json, "carbs"));
                            n.setFatG(known(json, "fat"));
                            n.setUpdatedAt(json.optLong("updated"));
                            Map<Long, NutritionDay> bySource = result.nutritionBySource.get(source.getKey());
                            if (bySource == null) {
                                bySource = new TreeMap<>();
                                result.nutritionBySource.put(source.getKey(), bySource);
                            }
                            bySource.put(day.getKey(), n);
                        } catch (JSONException damaged) {
                            // skipped
                        }
                    }
                }
            }
            result.days.addAll(days.values());
            done.accept(result);
        });
    }

    private static String chooseOrigin(Map<Long, Map<String, String>> sleep, String preferred,
                                       Map<String, Integer> counts) {
        if (sleep == null) {
            return null;
        }
        String best = null;
        int most = 0;
        for (Map<String, String> day : sleep.values()) {
            for (String origin : day.keySet()) {
                Integer count = counts.get(origin);
                counts.put(origin, count == null ? 1 : count + 1);
            }
        }
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > most) {
                most = entry.getValue();
                best = entry.getKey();
            }
        }
        return preferred != null && counts.containsKey(preferred) ? preferred : best;
    }

    private static Map<String, String> one(Map<Long, Map<String, String>> map, long day) {
        Map<String, String> inner = map.get(day);
        if (inner == null) {
            inner = new HashMap<>();
            map.put(day, inner);
        }
        return inner;
    }

    private static void putIfKnown(JSONObject json, String key, Double value) throws JSONException {
        if (value != null) {
            json.put(key, value.doubleValue());
        }
    }

    private static Double known(JSONObject json, String key) {
        return json.has(key) ? json.optDouble(key) : null;
    }
}
