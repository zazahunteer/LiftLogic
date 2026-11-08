package com.liftlogic.app.ui;

import com.liftlogic.app.core.insight.SleepNights;
import com.liftlogic.app.core.readiness.DayMetrics;

/**
 * Says what a device night really measures: "time asleep" only when the app
 * gave sleep stages, otherwise the length of the sleep session.
 */
final class SleepNightsText {

    private SleepNightsText() {
    }

    static boolean asleep(DayMetrics day) {
        return SleepNights.METHOD_ASLEEP.equals(day.sleepMethod);
    }
}
