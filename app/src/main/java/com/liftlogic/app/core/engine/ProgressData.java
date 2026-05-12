package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Workout;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Every summary, series and session list consumes this same completed-only range. */
public final class ProgressData {
    public static long day(Workout w, ZoneId zone) {
        return w.getDateMillis() > 0 ? Instant.ofEpochMilli(w.getDateMillis()).atZone(zone).toLocalDate().toEpochDay()
                : w.getEpochDay();
    }

    public static List<Workout> completed(List<Workout> all, long from, long to, ZoneId zone) {
        List<Workout> result = new ArrayList<>();
        for (Workout w : all) {
            if (w.isFinished() && day(w, zone) >= from && day(w, zone) <= to) {
                result.add(w);
            }
        }
        return result;
    }
}
