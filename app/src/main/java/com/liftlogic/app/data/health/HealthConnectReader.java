package com.liftlogic.app.data.health;

import android.content.Context;
import android.health.connect.HealthConnectManager;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.HeartRateVariabilityRmssdRecord;
import android.health.connect.datatypes.NutritionRecord;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.RestingHeartRateRecord;
import android.health.connect.datatypes.SleepSessionRecord;
import android.os.Build;

import androidx.annotation.RequiresApi;

import com.liftlogic.app.core.insight.FoodReconciler;
import com.liftlogic.app.core.insight.SleepNights;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.core.readiness.ReadinessConfig;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Reads sleep, resting pulse, heart rate variability and food from Health Connect.
 *
 * The watch does not talk to this app. The watch sends its data to its own
 * app (Samsung Health, Fitbit / Google Health, ...), that app may write it to
 * Health Connect (a storage on the phone), and this class reads it from there.
 * What really arrives depends on the watch app, so the records are counted
 * per app and the Connections screen shows these counts instead of promising
 * data that is not there.
 *
 * Each run reads the whole recent window again, so an edit or a deletion in
 * the source app is reflected at the next read. The nights and the food days
 * are built by tested rules in core ({@link SleepNights}, {@link FoodReconciler}):
 * one app per kind of data, the wake-up day for a night, naps apart, and a
 * nutrient a record does not carry stays unknown.
 *
 * Works on Android 14 and newer. Check {@link HealthAccess#isSupported()} first.
 */
@RequiresApi(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
public class HealthConnectReader {

    /** Receives the answer on the main thread. */
    public interface Callback {
        void onLoaded(HealthReadResult result);

        void onError(Exception error);
    }

    private static final double CALORIES_IN_KCAL = 1000;

    private final Context context;
    private final HealthConnectManager manager;
    private final Executor mainExecutor;
    private final String preferredSleepOrigin;

    /**
     * @param preferredSleepOrigin the app the user chose for sleep, or null for the one with the most nights
     */
    public HealthConnectReader(Context context, String preferredSleepOrigin) {
        this.context = context.getApplicationContext();
        this.manager = this.context.getSystemService(HealthConnectManager.class);
        this.mainExecutor = this.context.getMainExecutor();
        this.preferredSleepOrigin = preferredSleepOrigin;
    }

    /**
     * Reads the last days. Only the kinds of data the user allowed are read;
     * the others stay empty, which is "no data" and not zero. An error of any
     * kind reports onError and nothing else, so a partial read never replaces
     * a complete older one.
     */
    public void loadLastDays(int daysBack, Callback callback) {
        if (manager == null) {
            callback.onError(new IllegalStateException("Health Connect is not available"));
            return;
        }
        ZoneId zone = ZoneId.systemDefault();
        Instant start = LocalDate.now(zone).minusDays(daysBack).atStartOfDay(zone).toInstant();
        LoadState state = new LoadState(start, Instant.now(), zone, callback);
        state.result.fromDay = LocalDate.now(zone).minusDays(daysBack).toEpochDay();
        loadSleep(state);
    }

    private void loadSleep(LoadState state) {
        if (!HealthAccess.granted(context, HealthAccess.READ_SLEEP)) {
            loadRestingHeartRate(state);
            return;
        }
        read(SleepSessionRecord.class, state, records -> {
            for (SleepSessionRecord record : records) {
                double awake = 0;
                boolean stages = !record.getStages().isEmpty();
                for (SleepSessionRecord.Stage stage : record.getStages()) {
                    int type = stage.getType();
                    if (type == SleepSessionRecord.StageType.STAGE_TYPE_AWAKE
                            || type == SleepSessionRecord.StageType.STAGE_TYPE_AWAKE_IN_BED
                            || type == SleepSessionRecord.StageType.STAGE_TYPE_AWAKE_OUT_OF_BED) {
                        awake += Duration.between(stage.getStartTime(), stage.getEndTime()).getSeconds() / 60.0;
                    }
                }
                state.newest(record.getEndTime());
                state.sessions.add(new SleepNights.Session(packageOf(record), record.getMetadata().getId(),
                        record.getStartTime().toEpochMilli(), record.getEndTime().toEpochMilli(),
                        record.getEndZoneOffset(), stages, awake));
            }
            loadRestingHeartRate(state);
        });
    }

    private void loadRestingHeartRate(LoadState state) {
        if (!HealthAccess.granted(context, HealthAccess.READ_RESTING_HR)) {
            loadHrv(state);
            return;
        }
        read(RestingHeartRateRecord.class, state, records -> {
                    for (RestingHeartRateRecord record : records) {
                        // A resting value written as such by the source; raw pulse samples are never used here.
                        state.newest(record.getTime());
                        state.pulse.of(packageOf(record)).add(state.dayOf(record.getTime()),
                                record.getBeatsPerMinute());
                    }
                    loadHrv(state);
                });
    }

    private void loadHrv(LoadState state) {
        if (!HealthAccess.granted(context, HealthAccess.READ_HRV)) {
            loadNutrition(state);
            return;
        }
        read(HeartRateVariabilityRmssdRecord.class, state, records -> {
                    for (HeartRateVariabilityRmssdRecord record : records) {
                        state.newest(record.getTime());
                        state.hrv.of(packageOf(record)).add(state.dayOf(record.getTime()),
                                record.getHeartRateVariabilityMillis());
                    }
                    loadNutrition(state);
                });
    }

    private void loadNutrition(LoadState state) {
        if (!HealthAccess.granted(context, HealthAccess.READ_NUTRITION)) {
            state.finish(preferredSleepOrigin);
            return;
        }
        read(NutritionRecord.class, state, records -> {
            for (NutritionRecord record : records) {
                state.meals.add(new FoodReconciler.Entry(packageOf(record), record.getMetadata().getId(),
                        record.getStartTime().toEpochMilli(), record.getStartZoneOffset(),
                        // Health Connect gives small calories; the app works in kilocalories.
                        record.getEnergy() == null ? null : record.getEnergy().getInCalories() / CALORIES_IN_KCAL,
                        record.getProtein() == null ? null : record.getProtein().getInGrams(),
                        record.getTotalCarbohydrate() == null ? null : record.getTotalCarbohydrate().getInGrams(),
                        record.getTotalFat() == null ? null : record.getTotalFat().getInGrams(),
                        record.getMetadata().getLastModifiedTime().toEpochMilli()));
            }
            state.finish(preferredSleepOrigin);
        });
    }

    private <T extends Record> void read(Class<T> type, LoadState state, Consumer<List<T>> done) {
        new HealthRecords(manager, mainExecutor, state.callback::onError).read(type, state.timeFilter, done);
    }

    private static String packageOf(Record record) {
        String name = record.getMetadata().getDataOrigin().getPackageName();
        return name == null ? "unknown" : name;
    }

    /** The daily values of one app for one resting metric. */
    private static class SourceDay {
        final Map<Long, double[]> byDay = new TreeMap<>();
        final Map<Long, Integer> counts = new HashMap<>();

        void add(long day, double value) {
            double[] sum = byDay.get(day);
            if (sum == null) {
                sum = new double[]{0};
                byDay.put(day, sum);
            }
            sum[0] += value;
            Integer count = counts.get(day);
            counts.put(day, count == null ? 1 : count + 1);
        }

        double average(long day) {
            return byDay.get(day)[0] / counts.get(day);
        }
    }

    /** All apps of one resting metric. */
    private static class Sources {
        final Map<String, SourceDay> byPackage = new HashMap<>();

        SourceDay of(String packageName) {
            SourceDay source = byPackage.get(packageName);
            if (source == null) {
                source = new SourceDay();
                byPackage.put(packageName, source);
            }
            return source;
        }

        /** The app with the most days. One steady source is better than a mix of two. */
        String dominant(Map<String, Integer> daysBySource) {
            String best = null;
            int bestDays = 0;
            for (Map.Entry<String, SourceDay> entry : byPackage.entrySet()) {
                int days = entry.getValue().byDay.size();
                daysBySource.put(entry.getKey(), days);
                if (days > bestDays) {
                    bestDays = days;
                    best = entry.getKey();
                }
            }
            return best;
        }
    }

    /** Everything one loading run needs, passed from step to step. */
    private static class LoadState {
        final TimeInstantRangeFilter timeFilter;
        final ZoneId zone;
        final Callback callback;
        final HealthReadResult result = new HealthReadResult();
        final List<SleepNights.Session> sessions = new ArrayList<>();
        final List<FoodReconciler.Entry> meals = new ArrayList<>();
        final Sources pulse = new Sources();
        final Sources hrv = new Sources();

        LoadState(Instant start, Instant end, ZoneId zone, Callback callback) {
            this.timeFilter = new TimeInstantRangeFilter.Builder().setStartTime(start).setEndTime(end).build();
            this.zone = zone;
            this.callback = callback;
        }

        void newest(Instant moment) {
            result.newestMillis = Math.max(result.newestMillis, moment.toEpochMilli());
        }

        long dayOf(Instant moment) {
            return moment.atZone(zone).toLocalDate().toEpochDay();
        }

        /** Picks one app per kind of data and builds one object per day. */
        void finish(String preferredSleepOrigin) {
            SleepNights.Result sleep = SleepNights.reconcile(sessions, preferredSleepOrigin, zone);
            result.nights.addAll(sleep.nights);
            result.sleepSource = sleep.origin;
            result.sleepDaysBySource.putAll(sleep.nightsByOrigin);
            result.pulseSource = pulse.dominant(result.pulseDaysBySource);
            result.hrvSource = hrv.dominant(result.hrvDaysBySource);
            result.nutritionBySource.putAll(FoodReconciler.totals(meals, zone));

            Map<Long, DayMetrics> days = new TreeMap<>();
            for (SleepNights.Night night : sleep.nights) {
                DayMetrics day = day(days, night.wakeDay);
                day.sleepMinutes = night.minutes;
                day.sleepEndMillis = night.endMillis;
                day.sleepSourceQuality = ReadinessConfig.SOURCE_DEVICE;
                day.sleepMethod = night.method;
                day.sleepOrigin = night.origin;
                day.napMinutes = night.naps > 0 ? night.napMinutes : null;
            }
            if (result.pulseSource != null) {
                SourceDay source = pulse.of(result.pulseSource);
                for (Long epochDay : source.byDay.keySet()) {
                    DayMetrics day = day(days, epochDay);
                    day.restingHr = source.average(epochDay);
                    day.restingHrKey = result.pulseSource;
                }
            }
            if (result.hrvSource != null) {
                SourceDay source = hrv.of(result.hrvSource);
                for (Long epochDay : source.byDay.keySet()) {
                    DayMetrics day = day(days, epochDay);
                    day.hrvMs = source.average(epochDay);
                    // RMSSD of two brands is still not one number series, so the app is part of the key.
                    day.hrvKey = result.hrvSource + "|RMSSD";
                }
            }
            result.days.addAll(days.values());
            result.readAtMillis = System.currentTimeMillis();
            callback.onLoaded(result);
        }

        private static DayMetrics day(Map<Long, DayMetrics> days, long epochDay) {
            DayMetrics day = days.get(epochDay);
            if (day == null) {
                day = new DayMetrics(epochDay);
                days.put(epochDay, day);
            }
            return day;
        }
    }
}
