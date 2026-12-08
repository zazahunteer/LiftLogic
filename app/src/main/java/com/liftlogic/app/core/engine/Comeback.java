package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Workout;

import java.time.ZoneId;
import java.util.List;

/**
 * The first workout after a long time without one. The app only says so and changes no weight: the strength
 * model has its own rule for a break, and two rules would lower the weight twice.
 */
public final class Comeback {
    private static final int LONG_BREAK_DAYS = 14;

    private Comeback() {
    }

    /** @return days since the last workout with a set, or 0 when it is not long ago or there was none */
    public static int daysAway(List<Workout> workouts, long today, ZoneId zone) {
        long last = -1;
        for (Workout workout : workouts) {
            if (workout.isFinished() && !workout.workSets().isEmpty()) {
                last = Math.max(last, ProgressData.day(workout, zone));
            }
        }
        return last < 0 || today - last < LONG_BREAK_DAYS ? 0 : (int) (today - last);
    }
}
