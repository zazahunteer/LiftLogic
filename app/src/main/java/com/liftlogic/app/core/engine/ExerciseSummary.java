package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * A short, honest summary of one exact exercise over a period, built only from the
 * logged sets of finished workouts (the same source as Progress). Plan targets and
 * manual strength records are never part of it.
 *
 * The rules:
 * - Only the exercise id itself counts. Another variant (dumbbell vs barbell, incline vs
 *   flat, another machine) has its own id and is never mixed in. After a replacement the
 *   sets keep the id of the exercise that was really performed.
 * - A qualifying set is a working set (no warm-ups), with reps, without an open sync
 *   conflict. With a load: a real load above zero. Without a load: no added weight.
 * - A change is claimed only between like and like. With a load: the heaviest load at the
 *   same number of reps as the latest top set, against the most recent earlier session
 *   that has a set with exactly those reps ("+5 kg at 8 reps"). Without a load: the most
 *   reps against the session before. One session is only a first result, never a change.
 */
public final class ExerciseSummary {

    /** What can honestly be said. */
    public enum State {
        /** No qualifying session in the period. */
        NONE,
        /** Exactly one: a first known result, no change. */
        FIRST,
        /** Two or more, and an earlier session is comparable: a change is shown. */
        COMPARED,
        /** Two or more, but no earlier session at the same reps: no change is claimed. */
        NOT_COMPARABLE
    }

    public final State state;
    public final boolean weighted;
    /** Finished workouts in the period with at least one qualifying set. */
    public final int sessions;
    /** The latest qualifying session: its workout, local day and top set. Null when NONE. */
    public final Workout latestWorkout;
    public final long latestDay;
    public final SetEntry latestTop;
    /** The comparable earlier session, only when COMPARED. */
    public final Workout previousWorkout;
    public final long previousDay;
    public final SetEntry previousTop;
    /** Kilograms with a load, reps without. Only meaningful when COMPARED. */
    public final double change;
    /** The heaviest load (or most reps) of the period, with its day. Null when NONE. */
    public final SetEntry best;
    public final long bestDay;

    private ExerciseSummary(State state, boolean weighted, int sessions, Workout latestWorkout, long latestDay,
                            SetEntry latestTop, Workout previousWorkout, long previousDay, SetEntry previousTop,
                            double change, SetEntry best, long bestDay) {
        this.state = state;
        this.weighted = weighted;
        this.sessions = sessions;
        this.latestWorkout = latestWorkout;
        this.latestDay = latestDay;
        this.latestTop = latestTop;
        this.previousWorkout = previousWorkout;
        this.previousDay = previousDay;
        this.previousTop = previousTop;
        this.change = change;
        this.best = best;
        this.bestDay = bestDay;
    }

    /** True when the set may be used for this kind of exercise. */
    public static boolean qualifies(SetEntry set, boolean weighted) {
        if (!set.countsAsWork() || set.isSyncConflict() || set.getReps() <= 0 || !Double.isFinite(set.getWeight())) {
            return false;
        }
        return weighted ? set.getWeight() > 0 : set.getWeight() == 0;
    }

    /** One finished session of the exercise with its qualifying sets. */
    private static final class Session {
        final Workout workout;
        final long day;
        final List<SetEntry> sets;

        Session(Workout workout, long day, List<SetEntry> sets) {
            this.workout = workout;
            this.day = day;
            this.sets = sets;
        }
    }

    /**
     * @param from first local day of the period, inclusive
     * @param to   last local day of the period, inclusive
     */
    public static ExerciseSummary of(List<Workout> all, String exerciseId, boolean weighted,
                                     long from, long to, ZoneId zone) {
        List<Session> sessions = new ArrayList<>();
        for (Workout workout : all) {
            if (!workout.isFinished()) {
                continue;
            }
            long day = ProgressData.day(workout, zone);
            if (day < from || day > to) {
                continue;
            }
            List<SetEntry> sets = new ArrayList<>();
            for (SetEntry set : workout.setsOf(exerciseId)) {
                if (qualifies(set, weighted)) {
                    sets.add(set);
                }
            }
            if (!sets.isEmpty()) {
                sessions.add(new Session(workout, day, sets));
            }
        }
        // Oldest first: by local day, then by start time for two workouts on one day.
        sessions.sort((a, b) -> a.day != b.day ? Long.compare(a.day, b.day)
                : Long.compare(a.workout.getDateMillis(), b.workout.getDateMillis()));
        if (sessions.isEmpty()) {
            return new ExerciseSummary(State.NONE, weighted, 0, null, 0, null, null, 0, null, 0, null, 0);
        }

        SetEntry best = null;
        long bestDay = 0;
        for (Session session : sessions) {
            SetEntry top = top(session.sets, weighted, -1);
            if (best == null || better(top, best, weighted)) {
                best = top;
                bestDay = session.day;
            }
        }

        Session latest = sessions.get(sessions.size() - 1);
        SetEntry latestTop = top(latest.sets, weighted, -1);
        if (sessions.size() == 1) {
            return new ExerciseSummary(State.FIRST, weighted, 1, latest.workout, latest.day, latestTop,
                    null, 0, null, 0, best, bestDay);
        }
        int sameReps = weighted ? latestTop.getReps() : -1;
        for (int i = sessions.size() - 2; i >= 0; i--) {
            Session earlier = sessions.get(i);
            SetEntry previousTop = top(earlier.sets, weighted, sameReps);
            if (previousTop != null) {
                double change = weighted ? latestTop.getWeight() - previousTop.getWeight()
                        : latestTop.getReps() - previousTop.getReps();
                return new ExerciseSummary(State.COMPARED, weighted, sessions.size(), latest.workout, latest.day,
                        latestTop, earlier.workout, earlier.day, previousTop, change, best, bestDay);
            }
        }
        return new ExerciseSummary(State.NOT_COMPARABLE, weighted, sessions.size(), latest.workout, latest.day,
                latestTop, null, 0, null, 0, best, bestDay);
    }

    /**
     * The top set: the heaviest load (more reps on a tie), or the most reps without a load.
     *
     * @param reps only sets with exactly these reps, or -1 for all
     */
    private static SetEntry top(List<SetEntry> sets, boolean weighted, int reps) {
        SetEntry top = null;
        for (SetEntry set : sets) {
            if (reps >= 0 && set.getReps() != reps) {
                continue;
            }
            if (top == null || better(set, top, weighted)) {
                top = set;
            }
        }
        return top;
    }

    private static boolean better(SetEntry set, SetEntry than, boolean weighted) {
        if (weighted) {
            int byWeight = Double.compare(set.getWeight(), than.getWeight());
            return byWeight != 0 ? byWeight > 0 : set.getReps() > than.getReps();
        }
        return set.getReps() > than.getReps();
    }
}
