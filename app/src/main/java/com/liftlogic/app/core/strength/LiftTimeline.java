package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.engine.ExerciseHistory;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.SetGoal;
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

    private final String exerciseId;
    private final double k;
    private final StrengthContext context;
    private final List<Point> points = new ArrayList<>();
    /** All workouts with this lift, also those with long sets that say nothing about the max. */
    private final List<Workout> sessions;
    /** Below 1 when this line stands in for a harder variant that was never done. */
    private double share = 1;

    private LiftTimeline(Exercise exercise, List<Workout> history, StrengthContext context) {
        exerciseId = exercise.getId();
        k = RepCurve.of(exercise);
        this.context = context;
        sessions = ExerciseHistory.sessions(exercise, history);
    }

    /** @param history finished workouts in any order */
    public static LiftTimeline of(Exercise exercise, List<Workout> history, StrengthContext context) {
        LiftTimeline line = new LiftTimeline(exercise, history, context);
        boolean oldAnswers = oldAnswersAreReal(history);
        StrengthState state = null;
        for (Workout workout : line.sessions) {
            SetEntry set = firstHardSet(workout, line.exerciseId);
            if (set == null || set.getReps() > StrengthConfig.MAX_REPS) {
                continue;
            }
            Integer said = answer(set, oldAnswers);
            state = line.observe(state, workout, set, said == null ? line.openSetAnswer(workout, set) : said);
        }
        return line;
    }

    private StrengthState observe(StrengthState before, Workout workout, SetEntry set, Integer rir) {
        long day = context.dayOf(workout);
        boolean failed = failed(workout, set, rir);
        double form = context.formOn(day);
        int planned = Math.max(plannedReserve(workout), expectedReserve(before, set, form, day));
        double left = failed ? 0.5 : rir == null ? planned
                : rir + (rir > 0 ? StrengthConfig.REPS_IN_RESERVE_BIAS : 0);
        double result = RepCurve.max(set.getWeight(), set.getReps() + left, k) / form;
        StrengthState state = before == null
                ? start(result, rir == null && !failed, day)
                : StrengthEstimator.observe(before, set.getWeight(), set.getReps(), rir, planned, failed, form, k, day);
        points.add(new Point(day, workout, set, result, state));
        return state;
    }

    private StrengthState start(double result, boolean guessed, long day) {
        StrengthState state = StrengthEstimator.start(result, guessed ? StrengthConfig.START_DOUBT_NO_ANSWER
                : StrengthConfig.START_DOUBT, context.usualGrowth(), day);
        if (context.usualGrowth() >= StrengthConfig.GROWTH_BEGINNER) {
            state.p11 = StrengthConfig.GROWTH_DOUBT_BEGINNER * StrengthConfig.GROWTH_DOUBT_BEGINNER;
        }
        return state;
    }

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

    /** Who went on after the asked reps of an open set stopped with one left, because the screen asked for it. */
    private Integer openSetAnswer(Workout workout, SetEntry set) {
        SetGoal target = asked(workout);
        boolean open = Prescription.Reason.OPEN_SET.name().equals(workout.reasonOf(exerciseId));
        return open && target != null && set.getReps() > target.getReps() ? StrengthConfig.OPEN_SET_RESERVE : null;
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

    /**
     * The reserve this set should have had by the estimate. Without an answer a set that went as asked is no
     * reason to believe less than before, or every weight rounded down would lower the estimate a little.
     */
    private int expectedReserve(StrengthState before, SetEntry set, double form, long day) {
        if (before == null) {
            return 0;
        }
        double max = StrengthEstimator.predict(before, day).max() * form;
        return (int) Math.round(RepCurve.repsToFailure(max, set.getWeight(), k) - set.getReps());
    }

    private int plannedReserve(Workout workout) {
        SetGoal target = asked(workout);
        int planned = target == null || target.getRir() < 0 ? StrengthConfig.DEFAULT_RIR : target.getRir();
        return easyDay(workout) ? planned + StrengthConfig.EASY_DAY_EXTRA_RESERVE : planned;
    }

    /** The app itself took weight off, so the reserve was bigger than on a usual day. */
    private boolean easyDay(Workout workout) {
        String reason = workout.reasonOf(exerciseId);
        return Prescription.Reason.DELOAD.name().equals(reason) || Prescription.Reason.AFTER_BREAK.name().equals(reason)
                || Prescription.Reason.PLANNED_EASY_WEEK.name().equals(reason);
    }

    /** Fewer reps than asked with the asked weight, and nobody said that some were left on purpose. */
    private boolean failed(Workout workout, SetEntry set, Integer rir) {
        SetGoal target = asked(workout);
        return target != null && target.getWeight() > 0 && set.getWeight() >= target.getWeight()
                && set.getReps() < target.getReps() && (rir == null || rir == 0);
    }

    /** What the workout asked for in its heaviest set, or null without a saved target. */
    private SetGoal asked(Workout workout) {
        PlannedExercise target = workout.getPrescriptions().get(exerciseId);
        if (target == null) {
            return null;
        }
        SetGoal heaviest = null;
        for (SetGoal goal : target.getSetGoals() == null ? Collections.<SetGoal>emptyList() : target.getSetGoals()) {
            heaviest = heaviest == null || goal.getWeight() > heaviest.getWeight() ? goal : heaviest;
        }
        return heaviest != null ? heaviest : new SetGoal(target.getWeight(), target.getRepsMin(), target.getRir());
    }

    /**
     * How much the estimate changed in the last days, as a share: 0.03 is 3 percent.
     *
     * @return null when the lift was not trained both before and during this time
     */
    public Double change(int days) {
        long from = context.today() - days;
        StrengthState before = null;
        for (Point point : points) {
            before = point.day <= from ? point.state : before;
        }
        return before == null || last().day <= from ? null
                : Math.exp(last().state.level - StrengthEstimator.predict(before, from).level) - 1;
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

    /** What is expected today, before the form of the day. Null without any usable workout. */
    public StrengthState today() {
        if (points.isEmpty()) {
            return null;
        }
        StrengthState state = StrengthEstimator.predict(last().state, context.today());
        state.level += Math.log(share);
        return state;
    }

    /** The bench press as a careful guess for the paused one. */
    public LiftTimeline asPaused() {
        share = StrengthConfig.PAUSED_SHARE;
        return this;
    }

    long day() {
        return context.today();
    }

    double curve() {
        return k;
    }

    /** Days since this lift was done the last time, in any rep range. */
    long daysSinceLast() {
        return sessions.isEmpty() ? 0 : context.today() - context.dayOf(sessions.get(sessions.size() - 1));
    }

    /** The heaviest weight of the last weeks, or of the last workout when these weeks are empty. */
    double bestLately() {
        double best = 0;
        for (Workout workout : sessions) {
            if (context.today() - context.dayOf(workout) <= StrengthConfig.CAP_DAYS) {
                best = Math.max(best, workout.progressWeight(exerciseId));
            }
        }
        return best > 0 || sessions.isEmpty() ? best
                : sessions.get(sessions.size() - 1).progressWeight(exerciseId);
    }

    /** The heaviest weight that was really lifted for at least this many reps lately, 0 when there is none. */
    double provenFor(int reps) {
        double best = 0;
        for (Workout workout : sessions) {
            if (context.today() - context.dayOf(workout) > StrengthConfig.CAP_DAYS) {
                continue;
            }
            for (SetEntry set : workout.progressSets(exerciseId)) {
                best = set.getReps() >= reps ? Math.max(best, set.getWeight()) : best;
            }
        }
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
