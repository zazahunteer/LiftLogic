package com.liftlogic.app.core.health;

import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides which finished workouts have to be written to Health Connect, changed there or taken away.
 * One workout is one record: its id is the record's client id, so writing it again replaces it.
 *
 * What was written is remembered as workout id to {@link #signature}. A workout that failed to be written
 * is not remembered, so the next run tries it again.
 */
public final class SharedWorkout {
    private static final long MINUTE = 60000;

    /** What one run has to do. */
    public static final class Changes {
        public final List<Workout> write = new ArrayList<>();
        public final List<String> delete = new ArrayList<>();

        public boolean isEmpty() {
            return write.isEmpty() && delete.isEmpty();
        }
    }

    private SharedWorkout() {
    }

    /**
     * @param written      what is in Health Connect now
     * @param sinceMillis  the moment sharing was turned on: older workouts are not sent
     * @param wholeHistory false while older workouts are still on their way: then a missing one is not a deleted one
     */
    public static Changes changes(List<Workout> workouts, Map<String, String> written, long sinceMillis,
                                  boolean wholeHistory) {
        Changes changes = new Changes();
        List<String> present = new ArrayList<>();
        for (Workout workout : workouts) {
            boolean shown = workout.isFinished() && !workout.getSets().isEmpty();
            if (!shown) {
                continue;
            }
            present.add(workout.getId());
            String before = written.get(workout.getId());
            boolean known = before != null || end(workout) >= sinceMillis;
            if (known && !signature(workout).equals(before)) {
                changes.write.add(workout);
            }
        }
        if (wholeHistory) {
            for (String id : written.keySet()) {
                if (!present.contains(id)) {
                    changes.delete.add(id);
                }
            }
        }
        return changes;
    }

    /** Changes when something that is written changes. */
    public static String signature(Workout workout) {
        return workout.getDateMillis() + ";" + end(workout) + ";" + title(workout).replace('\n', ' ');
    }

    /** The end of the workout. A record needs a length, so a workout without one gets a minute. */
    public static long end(Workout workout) {
        long byDuration = workout.getDateMillis() + workout.getDurationSeconds() * 1000L;
        long end = workout.getDurationSeconds() > 0 ? byDuration : workout.getFinishedAtMillis();
        return Math.max(end, workout.getDateMillis() + MINUTE);
    }

    public static String title(Workout workout) {
        String title = workout.getPlanTitle();
        return title == null ? "" : title.trim();
    }

    public static String toText(Map<String, String> written) {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> entry : written.entrySet()) {
            text.append(entry.getKey()).append('\t').append(entry.getValue()).append('\n');
        }
        return text.toString();
    }

    public static Map<String, String> fromText(String text) {
        Map<String, String> written = new LinkedHashMap<>();
        if (text != null) {
            for (String line : text.split("\n")) {
                int tab = line.indexOf('\t');
                if (tab > 0) {
                    written.put(line.substring(0, tab), line.substring(tab + 1));
                }
            }
        }
        return written;
    }
}
