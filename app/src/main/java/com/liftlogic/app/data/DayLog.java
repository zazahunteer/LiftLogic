package com.liftlogic.app.data;

import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.readiness.CheckIn;

/**
 * Everything the user wrote down about one day that is not a workout:
 * the check-in, a sleep length typed by hand, the food of the day.
 * Saved in Firestore at users/{uid}/days/{epochDay}.
 *
 * A field that was never filled stays null. Null is "no data", not zero.
 */
public class DayLog {
    /** Days since 1970-01-01 in the time zone the phone had on that day. */
    private long epochDay;
    private String zoneId;
    private CheckIn checkIn;
    /** Sleep typed by the user in minutes, or null. Device sleep is read from Health Connect, not stored here. */
    private Integer manualSleepMinutes;
    /**
     * True when the user corrected the device's sleep of that night with a typed value
     *. The device value stays in Health Connect; the typed one wins.
     */
    private boolean sleepOverride;
    private NutritionDay nutrition;
    /**
     * Body weight measured that day in kilograms, or null. Older versions wrote it here; now
     * new readings are body measurements with their own time and source, and this
     * value is shown as an "earlier weigh-in" with a date but no time.
     */
    private Double weightKg;
    /** The readiness number shown that day, kept so the history does not change with new formulas. */
    private Double readinessRaw;
    private Double readinessCoverage;
    private String readinessAlgorithm;
    private long readinessAsOf;
    /** The name of the adaptation level the user agreed to apply to that day's workout, or null. */
    private String adaptation;

    /** Empty constructor, Firestore needs it to build the object. */
    public DayLog() {
    }

    public DayLog(long epochDay, String zoneId) {
        this.epochDay = epochDay;
        this.zoneId = zoneId;
    }

    public long getEpochDay() {
        return epochDay;
    }

    public void setEpochDay(long epochDay) {
        this.epochDay = epochDay;
    }

    public String getZoneId() {
        return zoneId;
    }

    public void setZoneId(String zoneId) {
        this.zoneId = zoneId;
    }

    public CheckIn getCheckIn() {
        return checkIn;
    }

    public void setCheckIn(CheckIn checkIn) {
        this.checkIn = checkIn;
    }

    public Integer getManualSleepMinutes() {
        return manualSleepMinutes;
    }

    public void setManualSleepMinutes(Integer manualSleepMinutes) {
        this.manualSleepMinutes = manualSleepMinutes;
    }

    public boolean isSleepOverride() {
        return sleepOverride;
    }

    public void setSleepOverride(boolean sleepOverride) {
        this.sleepOverride = sleepOverride;
    }

    public NutritionDay getNutrition() {
        return nutrition;
    }

    public void setNutrition(NutritionDay nutrition) {
        this.nutrition = nutrition;
    }

    public Double getWeightKg() {
        return weightKg;
    }

    public void setWeightKg(Double weightKg) {
        this.weightKg = weightKg;
    }

    public Double getReadinessRaw() {
        return readinessRaw;
    }

    public void setReadinessRaw(Double readinessRaw) {
        this.readinessRaw = readinessRaw;
    }

    public Double getReadinessCoverage() {
        return readinessCoverage;
    }

    public void setReadinessCoverage(Double readinessCoverage) {
        this.readinessCoverage = readinessCoverage;
    }

    public String getReadinessAlgorithm() {
        return readinessAlgorithm;
    }

    public void setReadinessAlgorithm(String readinessAlgorithm) {
        this.readinessAlgorithm = readinessAlgorithm;
    }

    public long getReadinessAsOf() {
        return readinessAsOf;
    }

    public void setReadinessAsOf(long readinessAsOf) {
        this.readinessAsOf = readinessAsOf;
    }

    public String getAdaptation() {
        return adaptation;
    }

    public void setAdaptation(String adaptation) {
        this.adaptation = adaptation;
    }
}
