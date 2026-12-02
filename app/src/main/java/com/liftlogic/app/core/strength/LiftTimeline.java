package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The strength of one lift through its whole history. It is counted again from the workouts every time,
 * so a set that was corrected or deleted later leaves no trace.
 */
public final class LiftTimeline {
    /** One workout and what was known after it. */
    public static final class Point {
        public final long day;
        public final Workout workout;
        /** The set the workout is judged by. */
        public final SetEntry set;
        /** The max this one workout says, before it is weighed against the others. */
        public final double result;
        public final StrengthState state;

        private Point(long day, Workout workout, SetEntry set, double result, StrengthState state) {
            this.day = day;
            this.workout = workout;
            this.set = set;
            this.result = result;
            this.state = state;
        }
    }

    private final List<Point> points = new ArrayList<>();
    /** Below 1 when this line stands in for a harder variant that was never done. */
    private double share = 1;

    /** The first work set with the heaviest weight: later sets are tired, lighter ones say less. */
    static SetEntry firstHardSet(Workout workout, String exerciseId) {
        SetEntry best = null;
        for (SetEntry set : workout.progressSets(exerciseId)) {
            if (set.getWeight() > 0 && (best == null || set.getWeight() > best.getWeight())) {
                best = set;
            }
        }
        return best;
    }

    /** The reps left as the user said, or null when nobody said anything. No answer is not "nothing left". */
    private static Integer answer(SetEntry set, boolean oldAnswers) {
        boolean old = set.getEffortRecorded() == null;
        if (set.effortKnown() && (!old || oldAnswers || set.getRir() > 0)) {
            return set.getRir();
        }
        return SetEntry.TYPE_FAILURE.equals(set.getType()) ? 0 : null;
    }

    /**
     * Sets from before the "answered" flag hold a number that somebody typed. When every one of them is a
     * zero, nobody typed it, for example after an import, and the zeros are no answers.
     */
    private static boolean oldAnswersAreReal(List<Workout> history) {
        for (Workout workout : history) {
            for (SetEntry set : workout.getSets()) {
                if (set.getEffortRecorded() == null && set.getRir() > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isEmpty() {
        return points.isEmpty();
    }

    public List<Point> points() {
        return Collections.unmodifiableList(points);
    }

    public Point last() {
        return points.isEmpty() ? null : points.get(points.size() - 1);
    }

    /** The bench press as a careful guess for the paused one. */
    public LiftTimeline asPaused() {
        share = StrengthConfig.PAUSED_SHARE;
        return this;
    }

    /** The heaviest weight that was really lifted for at least this many reps lately, 0 when there is none. */
    double provenFor(int reps) {
        double best = 0;
        return best;
    }

    /** True when the last workouts all came without an answer about the reps left. */
    boolean answersMissing() {
        int from = points.size() - StrengthConfig.WORKOUTS_WITHOUT_ANSWER;
        if (from < 0) {
            return false;
        }
        for (Point point : points.subList(from, points.size())) {
            if (Boolean.TRUE.equals(point.set.getEffortRecorded())) {
                return false;
            }
        }
        return true;
    }
}
