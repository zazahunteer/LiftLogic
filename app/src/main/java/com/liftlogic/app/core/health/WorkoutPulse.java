package com.liftlogic.app.core.health;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The average and the highest pulse of one workout, from one watch. */
public final class WorkoutPulse {
    /** Values outside this range are errors of a sensor, not a pulse. */
    private static final long LOWEST = 30;
    private static final long HIGHEST = 240;

    /** One value of a watch. */
    public static final class Sample {
        final String origin;
        final long timeMillis;
        final long beatsPerMinute;

        public Sample(String origin, long timeMillis, long beatsPerMinute) {
            this.origin = origin;
            this.timeMillis = timeMillis;
            this.beatsPerMinute = beatsPerMinute;
        }
    }

    public final String origin;
    public final int average;
    public final int highest;

    private WorkoutPulse(String origin, int average, int highest) {
        this.origin = origin;
        this.average = average;
        this.highest = highest;
    }

    /**
     * The pulse between start and end, or null when no watch measured it. Two watch apps often store the
     * same heart twice, so only the app with the most values counts and they are never mixed.
     */
    public static WorkoutPulse of(List<Sample> samples, long startMillis, long endMillis) {
        Map<String, List<Sample>> byOrigin = new LinkedHashMap<>();
        for (Sample sample : samples) {
            boolean during = sample.timeMillis >= startMillis && sample.timeMillis <= endMillis;
            boolean real = sample.beatsPerMinute >= LOWEST && sample.beatsPerMinute <= HIGHEST;
            if (during && real) {
                byOrigin.computeIfAbsent(sample.origin, origin -> new ArrayList<>()).add(sample);
            }
        }
        String best = null;
        for (Map.Entry<String, List<Sample>> entry : byOrigin.entrySet()) {
            if (best == null || entry.getValue().size() > byOrigin.get(best).size()) {
                best = entry.getKey();
            }
        }
        if (best == null) {
            return null;
        }
        long sum = 0;
        long highest = 0;
        for (Sample sample : byOrigin.get(best)) {
            sum += sample.beatsPerMinute;
            highest = Math.max(highest, sample.beatsPerMinute);
        }
        return new WorkoutPulse(best, Math.round((float) sum / byOrigin.get(best).size()), (int) highest);
    }
}
