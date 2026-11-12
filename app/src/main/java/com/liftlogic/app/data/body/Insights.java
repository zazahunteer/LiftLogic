package com.liftlogic.app.data.body;

import android.content.Context;

import com.liftlogic.app.core.insight.InsightEngine;
import com.liftlogic.app.core.insight.SleepNights;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.readiness.CheckIn;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;

import java.time.LocalDate;

/**
 * Collects the normalized observations the insight rules read, from the
 * account's data on this phone. On-device only: this is the local layer that
 * may use Health Connect data, because nothing it builds leaves the phone.
 */
public final class Insights {

    private Insights() {
    }

    public static InsightEngine.Input input(Context context, InsightEngine.Screen screen) {
        AppData data = AppData.get();
        UserProfile profile = data.getProfile();
        InsightEngine.Input in = new InsightEngine.Input();
        in.today = LocalDate.now().toEpochDay();
        in.screen = screen;
        if (profile == null) {
            return in;
        }
        in.nutritionGoal = profile.getNutritionGoal();
        BodyRepository body = BodyRepository.get(context);
        if (body != null) {
            in.weightDays = body.daily("WEIGHT");
            in.weightSource = body.preferredSource() == null ? "mixed" : body.preferredSource();
        }
        // The nights of the chosen app; a typed correction of a night replaces it.
        for (DayMetrics day : data.health().getDays()) {
            if (day.sleepOrigin == null || !day.hasValidSleep()) {
                continue;
            }
            DayLog log = data.days().of(day.epochDay);
            if (log != null && log.isSleepOverride()) {
                continue;
            }
            in.nights.add(new SleepNights.Night(day.epochDay, day.sleepOrigin, day.sleepMinutes,
                    day.sleepMethod == null ? SleepNights.METHOD_SESSION : day.sleepMethod, day.sleepEndMillis,
                    day.napMinutes == null ? 0 : day.napMinutes, day.napMinutes == null ? 0 : 1));
        }
        DayLog todayLog = data.days().of(in.today);
        CheckIn checkIn = todayLog == null ? null : todayLog.getCheckIn();
        if (checkIn != null) {
            in.energyToday = CheckIn.valid(checkIn.getEnergy()) ? checkIn.getEnergy() : null;
            in.safetyActive = checkIn.isPain() || checkIn.isIll() || checkIn.isAcuteSymptoms();
        }
        in.food = data.days()::nutritionOf;
        in.foodSource = profile.getNutritionSource() == null ? "manual" : profile.getNutritionSource();
        // Only targets the user saved; an estimate is never treated as the user's goal.
        in.kcalTarget = profile.getManualKcal() > 0 ? profile.getManualKcal() : null;
        in.proteinTarget = profile.getManualProteinG() > 0 ? profile.getManualProteinG() : null;
        return in;
    }
}
