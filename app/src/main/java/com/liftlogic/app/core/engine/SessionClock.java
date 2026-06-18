package com.liftlogic.app.core.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Counts how long a workout really lasted.
 *
 * The simple answer "now minus the start" is wrong when the user forgets to
 * press Finish: the workout would "last" 14 hours. So the time is counted in
 * pieces: from the start to the first set, from each set to the next one, and
 * from the last set to now. A piece longer than {@link #MAX_GAP_MILLIS} is cut
 * to that length, because nobody rests 20 minutes between two sets.
 *
 * The result depends only on saved moments, so it is the same after the app
 * was closed, the phone restarted or the screen rotated.
 */
public final class SessionClock {

    /** The longest pause that still counts as part of the workout. A product setting, not science. */
    public static final long MAX_GAP_MILLIS = 20 * 60 * 1000L;

    private SessionClock() {
    }

    /**
     * @param startMillis when the workout was started
     * @param eventMillis the moments of the logged sets, in any order
     * @param endMillis   now, or the moment the workout was finished
     * @return the active time of the workout in milliseconds, never negative
     */
    public static long activeMillis(long startMillis, List<Long> eventMillis, long endMillis) {
        if (endMillis <= startMillis) {
            return 0;
        }
        List<Long> points = new ArrayList<>();
        for (Long moment : eventMillis) {
            // A broken moment (before the start or in the future) is ignored, not trusted.
            if (moment != null && moment > startMillis && moment < endMillis) {
                points.add(moment);
            }
        }
        Collections.sort(points);
        points.add(endMillis);

        long total = 0;
        long previous = startMillis;
        for (long point : points) {
            total += Math.min(point - previous, MAX_GAP_MILLIS);
            previous = point;
        }
        return total;
    }

    /**
     * True when nothing happened for longer than the allowed pause.
     * The screen then shows the clock as stopped instead of counting idle hours.
     */
    public static boolean isIdle(long startMillis, List<Long> eventMillis, long nowMillis) {
        long last = startMillis;
        for (Long moment : eventMillis) {
            if (moment != null && moment <= nowMillis) {
                last = Math.max(last, moment);
            }
        }
        return nowMillis - last > MAX_GAP_MILLIS;
    }
}
