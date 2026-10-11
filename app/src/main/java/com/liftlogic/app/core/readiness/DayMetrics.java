package com.liftlogic.app.core.readiness;

/**
 * What is known about the body on one day. A field that nobody measured is
 * null: "no data" and "zero" are different things and are never mixed.
 *
 * The day is the "recovery day": a night that started on Monday evening and
 * ended on Tuesday morning belongs to Tuesday.
 */
public class DayMetrics {

    public final long epochDay;

    /** Minutes of real sleep (time awake removed), or null. */
    public Double sleepMinutes;
    /** When the main sleep ended, or 0 when only the length is known. */
    public long sleepEndMillis;
    /** 1.0 for sleep measured by a device, 0.7 for a length typed by the user. */
    public double sleepSourceQuality = ReadinessConfig.SOURCE_DEVICE;

    /** Night HRV in milliseconds, or null. */
    /** "asleep" when the source gave sleep stages, "session" for the session length only (time in bed or asleep). */
    public String sleepMethod;
    /** The app that wrote the night, or null for sleep typed by the user. */
    public String sleepOrigin;
    /** Naps of that day, kept apart from the main sleep; null when there were none. */
    public Double napMinutes;

    public Double hrvMs;
    /**
     * Who measured the HRV and how, for example "com.fitbit.FitbitMobile|RMSSD".
     * Only days with the same key are compared, because RMSSD of one brand and
     * SDNN of another are different numbers.
     */
    public String hrvKey;

    /** Resting heart rate in beats per minute, or null. */
    public Double restingHr;
    public String restingHrKey;

    /** True for a day the user marked as ill: it is kept, but not used for the personal norm. */
    public boolean excludedFromBaseline;

    public DayMetrics(long epochDay) {
        this.epochDay = epochDay;
    }

    public boolean hasValidSleep() {
        return sleepMinutes != null && sleepMinutes > 0 && sleepMinutes <= ReadinessConfig.SLEEP_MAX_MINUTES;
    }

    /** A zero or impossible HRV is not data. */
    public boolean hasValidHrv() {
        return hrvMs != null && hrvMs > 0 && hrvMs <= ReadinessConfig.HRV_MAX_MS;
    }

    public boolean hasValidRestingHr() {
        return restingHr != null && restingHr >= ReadinessConfig.RHR_MIN && restingHr <= ReadinessConfig.RHR_MAX;
    }
}
