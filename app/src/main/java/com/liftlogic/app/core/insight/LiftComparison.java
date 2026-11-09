package com.liftlogic.app.core.insight;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How one exact exercise changed, like with like: the heaviest completed set
 * at one rep count ("heaviest completed set of five"), in the earliest and
 * the latest of the recent sessions that have a set at that rep count.
 *
 * Only finished workouts and working sets count; warm-ups and sets with an
 * unresolved sync conflict do not. The exercise id is the exact variant the
 * user logged, so a flat barbell bench is never compared with an incline or a
 * dumbbell press. A body-weight exercise is compared by reps instead.
 * Pure Java, tested on the computer.
 */
public final class LiftComparison {

    /** How many recent sessions with the exercise are looked at. */
    public static final int RECENT_SESSIONS = 8;

    /** One set that stands for a session. */
    public static final class Point {
        public final long day;
        public final double kg;
        public final int reps;
        public final String workoutId;
        public final String setId;

        Point(long day, double kg, int reps, String workoutId, String setId) {
            this.day = day;
            this.kg = kg;
            this.reps = reps;
            this.workoutId = workoutId;
            this.setId = setId;
        }
    }

    public final String exerciseId;
    /** The rep count the comparison uses, or 0 for "most reps" of a body-weight exercise. */
    public final int repBasis;
    public final boolean byReps;
    public final Point earlier;
    public final Point latest;
    /** Sessions that have a comparable set. Below {@link InsightRules#LIFT_MIN_COMPARABLE_SESSIONS} no change is given. */
    public final int comparableSessions;
    /** Recent sessions of the exercise, comparable or not. */
    public final int sessions;

    private LiftComparison(String exerciseId, int repBasis, boolean byReps, Point earlier, Point latest,
                           int comparableSessions, int sessions) {
        this.exerciseId = exerciseId;
        this.repBasis = repBasis;
        this.byReps = byReps;
        this.earlier = earlier;
        this.latest = latest;
        this.comparableSessions = comparableSessions;
        this.sessions = sessions;
    }

    /** Kilograms (or reps) from the earlier to the latest set; null with too few comparable sessions. */
    public Double change() {
        if (comparableSessions < InsightRules.LIFT_MIN_COMPARABLE_SESSIONS || earlier == null || latest == null) {
            return null;
        }
        return byReps ? (double) (latest.reps - earlier.reps) : latest.kg - earlier.kg;
    }

    /** Null when the exercise was never completed. */
    public static LiftComparison of(List<Workout> workouts, String exerciseId) {
        List<Workout> recent = new ArrayList<>();
        for (Workout workout : workouts) {
            if (workout.isFinished() && !completed(workout, exerciseId).isEmpty()) {
                recent.add(workout);
            }
        }
        if (recent.isEmpty()) {
            return null;
        }
        Collections.sort(recent, (a, b) -> Long.compare(b.getDateMillis(), a.getDateMillis()));
        recent = recent.subList(0, Math.min(RECENT_SESSIONS, recent.size()));
        boolean weighted = false;
        for (Workout workout : recent) {
            for (SetEntry set : completed(workout, exerciseId)) {
                weighted |= set.getWeight() > 0;
            }
        }
        if (!weighted) {
            return byReps(recent, exerciseId);
        }
        // The rep count most sessions share is the basis; a tie goes to the newer usage.
        Map<Integer, Integer> sessionsPerReps = new HashMap<>();
        Map<Integer, Integer> newestUse = new HashMap<>();
        for (int i = 0; i < recent.size(); i++) {
            List<Integer> seen = new ArrayList<>();
            for (SetEntry set : completed(recent.get(i), exerciseId)) {
                if (set.getWeight() > 0 && !seen.contains(set.getReps())) {
                    seen.add(set.getReps());
                    Integer count = sessionsPerReps.get(set.getReps());
                    sessionsPerReps.put(set.getReps(), count == null ? 1 : count + 1);
                    if (!newestUse.containsKey(set.getReps())) {
                        newestUse.put(set.getReps(), i);
                    }
                }
            }
        }
        int basis = 0;
        int best = 0;
        for (Map.Entry<Integer, Integer> entry : sessionsPerReps.entrySet()) {
            int reps = entry.getKey();
            if (entry.getValue() > best || (entry.getValue() == best && newestUse.get(reps) < newestUse.get(basis))) {
                best = entry.getValue();
                basis = reps;
            }
        }
        Point latest = null;
        Point earlier = null;
        int comparable = 0;
        for (Workout workout : recent) {
            Point heaviest = null;
            for (SetEntry set : completed(workout, exerciseId)) {
                if (set.getReps() == basis && set.getWeight() > 0 && (heaviest == null || set.getWeight() > heaviest.kg)) {
                    heaviest = new Point(workout.getEpochDay(), set.getWeight(), set.getReps(), workout.getId(),
                            set.getId());
                }
            }
            if (heaviest != null) {
                comparable++;
                if (latest == null) {
                    latest = heaviest;
                }
                earlier = heaviest;
            }
        }
        return new LiftComparison(exerciseId, basis, false, comparable > 1 ? earlier : null, latest, comparable,
                recent.size());
    }

    private static LiftComparison byReps(List<Workout> recent, String exerciseId) {
        Point latest = null;
        Point earlier = null;
        for (Workout workout : recent) {
            Point most = null;
            for (SetEntry set : completed(workout, exerciseId)) {
                if (most == null || set.getReps() > most.reps) {
                    most = new Point(workout.getEpochDay(), 0, set.getReps(), workout.getId(), set.getId());
                }
            }
            if (latest == null) {
                latest = most;
            }
            earlier = most;
        }
        return new LiftComparison(exerciseId, 0, true, recent.size() > 1 ? earlier : null, latest, recent.size(),
                recent.size());
    }

    private static List<SetEntry> completed(Workout workout, String exerciseId) {
        List<SetEntry> result = new ArrayList<>();
        for (SetEntry set : workout.setsOf(exerciseId)) {
            if (!set.isSyncConflict() && set.getReps() > 0) {
                result.add(set);
            }
        }
        return result;
    }
}
