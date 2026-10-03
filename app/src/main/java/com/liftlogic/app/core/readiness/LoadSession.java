package com.liftlogic.app.core.readiness;

/**
 * One finished training session, as the load model sees it.
 * Load = minutes x session RPE (Foster's session-RPE method).
 */
public class LoadSession {

    public final long endMillis;
    public final double durationMinutes;
    /** How hard the whole session felt, 0 to 10, or null when the user did not answer. */
    public final Double sessionRpe;

    public LoadSession(long endMillis, double durationMinutes, Double sessionRpe) {
        this.endMillis = endMillis;
        this.durationMinutes = durationMinutes;
        this.sessionRpe = sessionRpe;
    }

    public boolean hasLoad() {
        return sessionRpe != null && sessionRpe >= 0 && sessionRpe <= 10 && durationMinutes > 0;
    }

    public double load() {
        return durationMinutes * sessionRpe;
    }

    public boolean isSignificant() {
        return durationMinutes >= ReadinessConfig.SIGNIFICANT_SESSION_MINUTES;
    }
}
