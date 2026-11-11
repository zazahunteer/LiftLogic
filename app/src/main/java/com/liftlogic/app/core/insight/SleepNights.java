package com.liftlogic.app.core.insight;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Turns raw sleep sessions into one night per wake-up day.
 *
 * <ul>
 * <li>A night belongs to the local day on which the user woke up, in the time
 *     zone the source recorded for the end of the session, so a flight or a
 *     daylight-saving change never moves it to another day or makes it twice.</li>
 * <li>Lengths are counted between instants, so a night across a clock change
 *     has its real length.</li>
 * <li>The longest session of the day is the main sleep. Other sessions that do
 *     not overlap it are naps and are reported apart, never added to it.
 *     Overlapping sessions of one app (an edit, a re-sync) are one night.</li>
 * <li>"Time asleep" is reported only when the source gave sleep stages;
 *     otherwise the value is the length of the session ("time in bed or
 *     asleep, as the app recorded it").</li>
 * <li>One app per kind of data: the one the user chose, else the one with the
 *     most nights. Two apps are never added together.</li>
 * </ul>
 * Pure Java, tested on the computer.
 */
public final class SleepNights {

    public static final String METHOD_ASLEEP = "asleep";
    public static final String METHOD_SESSION = "session";

    /** One session as Health Connect gave it. */
    public static final class Session {
        public final String origin;
        public final String id;
        public final long startMillis;
        public final long endMillis;
        /** The offset recorded for the end; null means "use the phone's zone". */
        public final ZoneOffset endOffset;
        /** Minutes awake inside the session, from stages; ignored when {@link #hasStages} is false. */
        public final double awakeMinutes;
        public final boolean hasStages;

        public Session(String origin, String id, long startMillis, long endMillis, ZoneOffset endOffset,
                       boolean hasStages, double awakeMinutes) {
            this.origin = origin;
            this.id = id;
            this.startMillis = startMillis;
            this.endMillis = endMillis;
            this.endOffset = endOffset;
            this.hasStages = hasStages;
            this.awakeMinutes = awakeMinutes;
        }

        double lengthMinutes() {
            return (endMillis - startMillis) / 60_000.0;
        }

        double valueMinutes() {
            return Math.max(0, hasStages ? lengthMinutes() - awakeMinutes : lengthMinutes());
        }
    }

    /** The night of one wake-up day. */
    public static final class Night {
        public final long wakeDay;
        public final String origin;
        public final double minutes;
        public final String method;
        public final long endMillis;
        public final double napMinutes;
        public final int naps;

        public Night(long wakeDay, String origin, double minutes, String method, long endMillis, double napMinutes,
              int naps) {
            this.wakeDay = wakeDay;
            this.origin = origin;
            this.minutes = minutes;
            this.method = method;
            this.endMillis = endMillis;
            this.napMinutes = napMinutes;
            this.naps = naps;
        }

        /** The source and method together: a baseline only compares like with like. */
        public String methodKey() {
            return origin + "|" + method;
        }
    }

    /** The result: the nights of the chosen app, and how many nights each app had. */
    public static final class Result {
        public final List<Night> nights = new ArrayList<>();
        public final Map<String, Integer> nightsByOrigin = new HashMap<>();
        public String origin;
    }

    private SleepNights() {
    }

    /**
     * @param preferredOrigin the app the user chose for sleep, or null for "the one with the most nights"
     * @param phoneZone       the zone used when a session has no recorded offset
     */
    public static Result reconcile(List<Session> sessions, String preferredOrigin, ZoneId phoneZone) {
        Map<String, Map<Long, List<Session>>> byOrigin = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (Session session : sessions) {
            if (session.endMillis <= session.startMillis || !seen.add(session.origin + "|" + session.id)) {
                continue;
            }
            ZoneId zone = session.endOffset != null ? session.endOffset : phoneZone;
            long day = Instant.ofEpochMilli(session.endMillis).atZone(zone).toLocalDate().toEpochDay();
            Map<Long, List<Session>> days = byOrigin.get(session.origin);
            if (days == null) {
                days = new TreeMap<>();
                byOrigin.put(session.origin, days);
            }
            List<Session> list = days.get(day);
            if (list == null) {
                list = new ArrayList<>();
                days.put(day, list);
            }
            list.add(session);
        }
        Result result = new Result();
        String chosen = null;
        int most = 0;
        for (Map.Entry<String, Map<Long, List<Session>>> entry : byOrigin.entrySet()) {
            int nights = entry.getValue().size();
            result.nightsByOrigin.put(entry.getKey(), nights);
            if (nights > most || (nights == most && chosen != null && entry.getKey().compareTo(chosen) < 0)) {
                most = nights;
                chosen = entry.getKey();
            }
        }
        if (preferredOrigin != null && byOrigin.containsKey(preferredOrigin)) {
            chosen = preferredOrigin;
        }
        result.origin = chosen;
        if (chosen == null) {
            return result;
        }
        for (Map.Entry<Long, List<Session>> day : byOrigin.get(chosen).entrySet()) {
            result.nights.add(night(day.getKey(), chosen, day.getValue()));
        }
        return result;
    }

    private static Night night(long wakeDay, String origin, List<Session> sessions) {
        List<Session> sorted = new ArrayList<>(sessions);
        Collections.sort(sorted, (a, b) -> Double.compare(b.lengthMinutes(), a.lengthMinutes()));
        Session main = sorted.get(0);
        double napMinutes = 0;
        int naps = 0;
        List<Session> counted = new ArrayList<>();
        counted.add(main);
        for (int i = 1; i < sorted.size(); i++) {
            Session other = sorted.get(i);
            boolean overlaps = false;
            for (Session c : counted) {
                if (other.startMillis < c.endMillis && c.startMillis < other.endMillis) {
                    overlaps = true; // the same night written twice: counted once
                    break;
                }
            }
            if (!overlaps) {
                napMinutes += other.valueMinutes();
                naps++;
                counted.add(other);
            }
        }
        return new Night(wakeDay, origin, main.valueMinutes(), main.hasStages ? METHOD_ASLEEP : METHOD_SESSION,
                main.endMillis, napMinutes, naps);
    }
}
