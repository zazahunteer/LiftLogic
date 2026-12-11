package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.OneRepMax;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.RangedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;
import com.liftlogic.app.core.strength.BenchBlock;
import com.liftlogic.app.core.strength.LiftTimeline;
import com.liftlogic.app.core.strength.StrengthContext;
import com.liftlogic.app.core.strength.StrengthPlanner;
import com.liftlogic.app.core.strength.StrengthTrend;

import java.util.List;

/**
 * The "brain" of the app: decides the weight, reps and sets of an exercise
 * for the next workout.
 *
 * The steps: find the last sessions of the exercise, check for a plateau,
 * pick the progression rule that fits the exercise, and then adjust the
 * result to how ready the body is today.
 */
public class ProgressionEngine {

    /** In a deload workout the weight is cut by 10 percent. */
    private static final double DELOAD_MULTIPLIER = 0.9;

    /** A guessed weight should leave this many reps in reserve. */
    private static final int ESTIMATE_RESERVE = 2;

    /** The estimate is cut, because the formula does not know this person. */
    private static final double ESTIMATE_SHARE = 0.9;

    /** The estimate looks at the best set of this many sessions. */
    private static final int ESTIMATE_SESSIONS = 3;

    /** Doing more reps than before is the less certain direction, so it is cut a little more. */
    private static final double ESTIMATE_SHARE_MORE_REPS = 0.85;

    /** After a deload the plateau check waits this many sessions. */
    private static final int DELOAD_COOLDOWN = 3;

    private final ProgressionStrategy weighted = new DoubleProgression();
    private final ProgressionStrategy unweighted = new RepsProgression();
    /** What the strength model needs to know, or null to plan by the rules of double progression only. */
    private final StrengthContext strength;

    public ProgressionEngine() {
        this(null);
    }

    /** With a context a lift of up to 12 reps is planned from its estimated max. */
    public ProgressionEngine(StrengthContext strength) {
        this.strength = strength;
    }

    /**
     * @param exercise    the exercise to plan, with the rep range of the next workout
     * @param history     past workouts in any order; only those in a close rep range count
     * @param gym         the gym of the next workout
     * @param plannedSets how many sets the plan asks for
     * @param advice      the readiness advice of today, or null to ignore readiness
     * @return the target for the next workout
     */
    public Prescription prescribe(Exercise exercise, List<Workout> history, Gym gym,
                                  int plannedSets, TrainingAdvice advice) {
        String id = exercise.getId();
        List<Workout> all = ExerciseHistory.sessions(exercise, history);
        if (all.isEmpty()) {
            return ranged(new Prescription(id, 0, exercise.getMinReps(), plannedSets,
                    Prescription.Reason.FIRST_TIME), exercise);
        }
        List<Workout> sessions = ExerciseHistory.withoutLightDays(id, ExerciseHistory.inRange(exercise, all));
        if (sessions.isEmpty()) {
            if (exercise.isWeighted()) {
                Prescription start = new Prescription(id, estimatedStart(exercise, all, gym),
                        exercise.getMinReps(), plannedSets, Prescription.Reason.ESTIMATED_START);
                return ranged(applyAdvice(start, exercise, null, gym, advice), exercise);
            }
            sessions = all; // the load of a bodyweight exercise is the same in every range
        }

        Workout last = sessions.get(sessions.size() - 1);
        Prescription result;
        if (!exercise.isWeighted()) {
            result = unweighted.next(exercise, last.progressSets(id), gym, plannedSets);
        } else if (wasDeload(last, id)) {
            result = afterDeload(exercise, sessions, plannedSets);
        } else if (!hadRecentDeload(sessions, id) && isStuck(id, sessions)) {
            double lighter = lighter(exercise, last.progressWeight(id), DELOAD_MULTIPLIER, gym);
            result = new Prescription(id, lighter, exercise.getMinReps(),
                    Math.max(1, plannedSets - 1), Prescription.Reason.DELOAD);
        } else {
            result = weighted.next(exercise, last.progressSets(id), gym, plannedSets);
        }
        return ranged(applyAdvice(result, exercise, last, gym, advice), exercise);
    }

    /**
     * The target for one line of the plan. The line may carry its own rep
     * range, effort and rest (bench press 3-5 reps on the strength day).
     *
     * @param locked true for the user's own locked program: the target is
     *               exactly what the plan says and nothing adjusts it
     */
    public Prescription prescribe(Exercise exercise, PlannedExercise planned, boolean locked,
                                  List<Workout> history, Gym gym, TrainingAdvice advice) {
        Exercise ranged = RangedExercise.of(exercise, planned);
        String id = exercise.getId();
        Prescription result;
        if (locked) {
            double weight = planned.getWeight();
            if (weight <= 0 && exercise.isWeighted()) {
                // The plan fixes no weight: the last used one is offered as a draft.
                List<Workout> all = ExerciseHistory.sessions(exercise, history);
                List<Workout> sessions = ExerciseHistory.withoutLightDays(id, ExerciseHistory.inRange(ranged, all));
                weight = !sessions.isEmpty() ? sessions.get(sessions.size() - 1).progressWeight(id)
                        : all.isEmpty() ? 0 : estimatedStart(ranged, all, gym);
            }
            result = new Prescription(id, weight, ranged.getMinReps(), planned.getSets(),
                    Prescription.Reason.AS_WRITTEN);
        } else {
            result = fromEstimate(ranged, planned, history, gym, advice);
            if (result == null) {
                result = prescribe(ranged, history, gym, planned.getSets(), advice);
            }
            if (result.getReason() == Prescription.Reason.FIRST_TIME && planned.getWeight() > 0) {
                result = new Prescription(id, planned.getWeight(), result.getReps(), result.getSets(),
                        Prescription.Reason.FIRST_TIME);
            }
        }
        return ranged(result, ranged).withPlan(planned.ownRange() ? planned.getRepsMax() : 0,
                planned.getRir(), planned.getRestSeconds()).withRole(planned.getRole());
    }

    /** The target of the strength model, or null when this line keeps the older rules. */
    private Prescription fromEstimate(Exercise ranged, PlannedExercise planned, List<Workout> history, Gym gym,
                                      TrainingAdvice advice) {
        if (strength == null || !StrengthPlanner.handles(ranged)) {
            return null;
        }
        LiftTimeline line = LiftTimeline.of(ranged, history, strength);
        BenchBlock block = strength.block();
        PlannedExercise.Role role = planned.roleValue();
        if (block != null && block.covers(ranged, role)) {
            return StrengthPlanner.next(ranged, role, block, line, gym, advice, strength);
        }
        if (line.isEmpty() && ExerciseCatalog.PAUSED_BENCH.equals(ranged.getId())) {
            // The first paused workout starts from the usual bench press. After it the lift has its own numbers.
            line = LiftTimeline.of(ExerciseCatalog.byId(ExerciseCatalog.BENCH), history, strength).asPaused();
        }
        return StrengthPlanner.next(ranged, planned.getSets(), planned.getRir(), line, gym, advice, strength);
    }

    /** What the strength model says about the growth of a lift, or null when it has nothing to judge. */
    private StrengthTrend strengthTrend(Exercise exercise, List<Workout> history) {
        if (strength == null || !exercise.isWeighted()) {
            return null;
        }
        LiftTimeline line = LiftTimeline.of(exercise, history, strength);
        return line.isEmpty() ? null : StrengthTrend.of(line);
    }

    private static Prescription ranged(Prescription target, Exercise exercise) {
        return target.withRange(exercise.getMinReps(), exercise.getMaxReps());
    }

    /**
     * A careful first weight for a rep range the user has not trained yet, from the best
     * estimated max of the last sessions in the other ranges.
     */
    private static double estimatedStart(Exercise exercise, List<Workout> sessions, Gym gym) {
        String id = exercise.getId();
        SetEntry best = null;
        for (Workout session : ExerciseHistory.tail(
                ExerciseHistory.withoutLightDays(id, sessions), ESTIMATE_SESSIONS)) {
            for (SetEntry set : session.progressSets(id)) {
                if (best == null || set.estimatedMax() > best.estimatedMax()) {
                    best = set;
                }
            }
        }
        if (best == null) {
            return 0;
        }
        int reps = exercise.getMinReps() + ESTIMATE_RESERVE;
        double share = exercise.getMinReps() > best.getReps() ? ESTIMATE_SHARE_MORE_REPS : ESTIMATE_SHARE;
        return lighter(exercise, OneRepMax.weightFor(best.estimatedMax(), reps), share, gym);
    }

    /**
     * True when the exercise has stopped improving. The heavy and the volume sessions are judged
     * apart, and progress in one of them is progress.
     */
    public boolean isStuck(Exercise exercise, List<Workout> history) {
        StrengthTrend trend = strengthTrend(exercise, history);
        if (trend != null) {
            return trend.isStuck();
        }
        String id = exercise.getId();
        List<Workout> rest = ExerciseHistory.sessions(exercise, history);
        boolean stuck = false;
        while (!rest.isEmpty()) {
            List<Workout> group = ExerciseHistory.sameRangeAsLast(exercise, rest);
            List<Workout> full = ExerciseHistory.withoutLightDays(id, group);
            if (trend(id, full) == PlateauDetector.Trend.PROGRESSING) {
                return false;
            }
            stuck |= isStuck(id, full);
            rest.removeAll(group);
        }
        return stuck;
    }

    /** True when the exercise improves in at least one of its rep ranges. Both answers are false with too few workouts. */
    public boolean isGrowing(Exercise exercise, List<Workout> history) {
        StrengthTrend trend = strengthTrend(exercise, history);
        if (trend != null) {
            return trend == StrengthTrend.GROWING;
        }
        List<Workout> rest = ExerciseHistory.sessions(exercise, history);
        while (!rest.isEmpty()) {
            List<Workout> group = ExerciseHistory.sameRangeAsLast(exercise, rest);
            List<Workout> full = ExerciseHistory.withoutLightDays(exercise.getId(), group);
            if (trend(exercise.getId(), full) == PlateauDetector.Trend.PROGRESSING) {
                return true;
            }
            rest.removeAll(group);
        }
        return false;
    }

    /** The same question for sessions that are already in one rep range, oldest first. */
    public boolean isStuck(String exerciseId, List<Workout> sessions) {
        PlateauDetector.Trend trend = trend(exerciseId, sessions);
        return trend == PlateauDetector.Trend.PLATEAU || trend == PlateauDetector.Trend.REGRESSING;
    }

    private static PlateauDetector.Trend trend(String exerciseId, List<Workout> sessions) {
        List<Workout> recent = ExerciseHistory.tail(sessions, PlateauDetector.SESSIONS);
        return PlateauDetector.analyze(
                ExerciseHistory.comparableScores(exerciseId, recent),
                ExerciseHistory.topWeights(exerciseId, recent));
    }

    private boolean wasDeload(Workout session, String exerciseId) {
        return Prescription.Reason.DELOAD.name().equals(session.reasonOf(exerciseId));
    }

    private boolean hadRecentDeload(List<Workout> sessions, String exerciseId) {
        for (Workout session : ExerciseHistory.tail(sessions, DELOAD_COOLDOWN)) {
            if (wasDeload(session, exerciseId)) {
                return true;
            }
        }
        return false;
    }

    /** After the light workout the user goes back to the weight from before it. */
    private Prescription afterDeload(Exercise exercise, List<Workout> sessions, int plannedSets) {
        String id = exercise.getId();
        Workout deload = sessions.get(sessions.size() - 1);
        double weight = deload.progressWeight(id);
        if (sessions.size() >= 2) {
            weight = Math.max(weight, sessions.get(sessions.size() - 2).progressWeight(id));
        }
        return new Prescription(id, weight, exercise.getMinReps(), plannedSets,
                Prescription.Reason.AFTER_DELOAD);
    }

    /**
     * A share of a weight that can be set up in the gym. Someone who lifts less than the usual
     * empty bar has a lighter bar, so the result is never rounded up to the usual one.
     */
    static double lighter(Exercise exercise, double weight, double share, Gym gym) {
        double wanted = weight * share;
        double possible = exercise.roundDown(wanted, gym);
        double step = exercise.weightStep(gym);
        return possible <= wanted || step <= 0 ? possible : Math.floor(wanted / step + 1e-9) * step;
    }

    /** Changes the target on days when the body is not fully recovered. */
    private Prescription applyAdvice(Prescription target, Exercise exercise, Workout last,
                                     Gym gym, TrainingAdvice advice) {
        if (advice == null) {
            return target;
        }
        String id = exercise.getId();
        Prescription result = target;

        boolean wouldProgress = target.getReason() == Prescription.Reason.INCREASE_WEIGHT
                || target.getReason() == Prescription.Reason.ADD_REPS;
        if (!advice.isProgressionAllowed() && wouldProgress && last != null) {
            // Repeat the last workout instead of asking for more.
            double top = last.progressWeight(id);
            int lowestReps = exercise.getMaxReps();
            for (SetEntry set : last.progressSets(id)) {
                if (set.getWeight() == top) {
                    lowestReps = Math.min(lowestReps, set.getReps());
                }
            }
            // One rep short of the range is not a target, except for body weight, where three can grow to four.
            int reps = exercise.isWeighted() ? Math.max(lowestReps, exercise.getMinReps()) : lowestReps;
            result = new Prescription(id, top, reps, target.getSets(), Prescription.Reason.HOLD);
        }

        // A deload is already light, it is not cut a second time.
        if (result.getReason() == Prescription.Reason.DELOAD) {
            return result;
        }
        boolean lighterWeight = advice.getWeightMultiplier() < 1;
        // "Accessories only" keeps all sets of the big lifts and trims the single-joint work.
        boolean fewerSets = advice.getSetsChange() != 0
                && (!advice.isAccessoriesOnly() || !exercise.isCompound());
        if (lighterWeight || fewerSets) {
            double weight = result.getWeight();
            if (lighterWeight) {
                weight = exercise.isWeighted()
                        ? lighter(exercise, result.getWeight(), advice.getWeightMultiplier(), gym) : 0;
            }
            int sets = fewerSets ? advice.adjustSets(result.getSets()) : result.getSets();
            boolean easyWeek = advice.getDecision() == TrainingAdvice.Decision.PLANNED_EASY_WEEK;
            result = new Prescription(id, weight, result.getReps(), sets,
                    easyWeek ? Prescription.Reason.PLANNED_EASY_WEEK : Prescription.Reason.LIGHT_DAY);
        }
        return result;
    }
}
