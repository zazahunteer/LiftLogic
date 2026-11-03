package com.liftlogic.app.data.health;

import android.content.Context;

import com.liftlogic.app.core.engine.SessionClock;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.core.readiness.LoadSession;
import com.liftlogic.app.core.readiness.ReadinessConfig;
import com.liftlogic.app.core.readiness.ReadinessEngine;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.DayLog;
import com.liftlogic.app.data.body.BodyRepository;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Collects everything the readiness engine needs and runs it:
 * body data from Health Connect (when the user allowed it), the check-in and
 * the sleep typed by hand from the day documents, and the training load from
 * the workout log.
 *
 * It works without a watch too: then the answer is built from the check-in
 * and the typed sleep only, and says so.
 */
public final class ReadinessLoader {

    /** The norm looks 28 days back; a few more days are read for the nights before today. */
    private static final int DAYS_TO_READ = ReadinessConfig.BASELINE_DAYS + 4;
    private static final int LOWEST_SLEEP_NEED = 300;
    private static final long MINUTE_MILLIS = 60_000L;

    private ReadinessLoader() {
    }

    /**
     * Reads Health Connect (when possible), then calculates. The callback
     * always gets a snapshot; a failed read means "no watch data", not an error.
     */
    public static void load(Context context, DataCallback<ReadinessSnapshot> callback) {
        AppData data = AppData.get();
        final String requestingUid = data.auth().uid();
        // isSupported() is checked on its own so the build tools can see the Android 14 guard.
        if (!HealthAccess.isSupported() || !HealthAccess.readinessInputsGranted(context)) {
            // Disconnected is not "failed": nothing imported is shown.
            data.health().setDays(null);
            data.health().getNutrition().clear();
            data.health().setResult(null);
            data.health().setFailed(false);
            callback.onSuccess(compute(data, System.currentTimeMillis()));
            return;
        }
        BodyRepository body = BodyRepository.get(context);
        String sleepSource = body == null ? null : body.sleepSource();
        new HealthConnectReader(context, sleepSource).loadLastDays(DAYS_TO_READ, new HealthConnectReader.Callback() {
            @Override
            public void onLoaded(HealthReadResult result) {
                if (!Objects.equals(requestingUid, data.auth().uid()) || data.getProfile() == null) {
                    return; // signed out or another account while reading: the result is dropped
                }
                apply(data, result);
                data.health().setFailed(false);
                if (body != null && body.isCurrent()) {
                    HealthCache.save(body, result);
                }
                callback.onSuccess(compute(data, System.currentTimeMillis()));
            }

            @Override
            public void onError(Exception error) {
                if (!Objects.equals(requestingUid, data.auth().uid()) || data.getProfile() == null) {
                    return;
                }
                // A failed read never erases a day: the last complete read stays, marked with its date.
                data.health().setFailed(true);
                if (data.health().getResult() != null || body == null) {
                    if (data.health().getResult() != null) {
                        data.health().getResult().cached = true;
                    }
                    callback.onSuccess(compute(data, System.currentTimeMillis()));
                    return;
                }
                HealthCache.load(body, sleepSource, cached -> {
                    if (!Objects.equals(requestingUid, data.auth().uid()) || data.getProfile() == null) {
                        return;
                    }
                    if (cached != null) {
                        apply(data, cached);
                    }
                    callback.onSuccess(compute(data, System.currentTimeMillis()));
                });
            }
        });
    }

    private static void apply(AppData data, HealthReadResult result) {
        data.health().setDays(result.days);
        data.health().setResult(result);
        data.health().getNutrition().clear();
        Map<Long, NutritionDay> chosen = result.nutritionBySource.get(data.getProfile().getNutritionSource());
        if (chosen != null) {
            data.health().getNutrition().putAll(chosen);
        }
    }

    /** Runs the engine on what is in memory now. Used after a check-in, with no new reading. */
    public static ReadinessSnapshot compute(AppData data, long nowMillis) {
        UserProfile profile = data.getProfile();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);

        ReadinessEngine.Input in = new ReadinessEngine.Input();
        in.asOfMillis = nowMillis;
        in.todayEpochDay = today.toEpochDay();
        in.todayStartMillis = today.atStartOfDay(zone).toInstant().toEpochMilli();
        in.sleepTargetMinutes = Math.max(LOWEST_SLEEP_NEED, profile.getSleepNeedMinutes());
        in.days = mergeDays(data, in.todayEpochDay);

        DayLog todayLog = data.days().of(in.todayEpochDay);
        in.checkIn = todayLog == null ? null : todayLog.getCheckIn();
        // A check-in from late yesterday is still fresh in the early morning.
        if (in.checkIn == null) {
            DayLog yesterday = data.days().of(in.todayEpochDay - 1);
            in.checkIn = yesterday == null ? null : yesterday.getCheckIn();
        }

        long firstDay = -1;
        for (Workout workout : data.getWorkouts()) {
            if (!workout.isFinished()) {
                continue;
            }
            in.sessions.add(toSession(workout));
            if (firstDay < 0 || workout.getEpochDay() < firstDay) {
                firstDay = workout.getEpochDay();
            }
        }
        in.logStartEpochDay = firstDay;

        ReadinessSnapshot snapshot = new ReadinessEngine().compute(in);
        data.setReadiness(snapshot);
        return snapshot;
    }

    /**
     * One list of days from two places. Device sleep wins over typed sleep for
     * the same day; a day marked as ill is kept out of the personal norm.
     *
     * The days read from Health Connect are copied first. Writing the typed
     * sleep or the "ill" mark into the read days themselves would keep an old
     * value after the user changes the check-in.
     */
    private static List<DayMetrics> mergeDays(AppData data, long today) {
        Map<Long, DayMetrics> days = new HashMap<>();
        for (DayMetrics day : data.health().getDays()) {
            days.put(day.epochDay, copyOf(day));
        }
        for (DayLog log : data.days().all().values()) {
            if (today - log.getEpochDay() > DAYS_TO_READ || log.getEpochDay() > today) {
                continue;
            }
            DayMetrics day = days.get(log.getEpochDay());
            if (day == null) {
                day = new DayMetrics(log.getEpochDay());
                days.put(log.getEpochDay(), day);
            }
            // A typed value fills a night without device data, or replaces it when the user corrected it.
            if (log.getManualSleepMinutes() != null && (day.sleepMinutes == null || log.isSleepOverride())) {
                day.sleepMinutes = (double) log.getManualSleepMinutes();
                day.sleepEndMillis = 0;
                day.sleepSourceQuality = ReadinessConfig.SOURCE_MANUAL;
                day.sleepMethod = null;
                day.sleepOrigin = null;
            }
            if (log.getCheckIn() != null && log.getCheckIn().isIll()) {
                day.excludedFromBaseline = true;
            }
        }
        return new ArrayList<>(days.values());
    }

    private static DayMetrics copyOf(DayMetrics day) {
        DayMetrics copy = new DayMetrics(day.epochDay);
        copy.sleepMinutes = day.sleepMinutes;
        copy.sleepEndMillis = day.sleepEndMillis;
        copy.sleepSourceQuality = day.sleepSourceQuality;
        copy.sleepMethod = day.sleepMethod;
        copy.sleepOrigin = day.sleepOrigin;
        copy.napMinutes = day.napMinutes;
        copy.hrvMs = day.hrvMs;
        copy.hrvKey = day.hrvKey;
        copy.restingHr = day.restingHr;
        copy.restingHrKey = day.restingHrKey;
        copy.excludedFromBaseline = day.excludedFromBaseline;
        return copy;
    }

    /**
     * A workout as the load model sees it. The length is counted by the
     * session clock, so a workout that was left open for hours does not count
     * as hours of training.
     */
    static LoadSession toSession(Workout workout) {
        long start = workout.getDateMillis();
        long lastSet = start;
        for (long time : workout.setTimes()) {
            lastSet = Math.max(lastSet, time);
        }
        long end = Math.max(lastSet, Math.min(start + workout.getDurationSeconds() * 1000L,
                lastSet + SessionClock.MAX_GAP_MILLIS));
        double minutes = SessionClock.activeMillis(start, workout.setTimes(), end) / (double) MINUTE_MILLIS;
        Double rpe = workout.getSessionRpe() >= 0 ? (double) workout.getSessionRpe() : null;
        return new LoadSession(end, minutes, rpe);
    }
}
