package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetGoal;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import java.util.List;

/**
 * Today's target of a lift from its one estimated max. The heavy, the volume and the light day all read the
 * same number, so a good day in one of them moves all of them.
 */
public final class StrengthPlanner {

    private StrengthPlanner() {
    }

    /** True for lifts this model understands. Long sets say little about the max and keep the old rule. */
    public static boolean handles(Exercise exercise) {
        return exercise.isWeighted() && exercise.getMaxReps() <= StrengthConfig.MAX_REPS;
    }

    /**
     * @param exercise the lift with the rep range of this line
     * @param rir      the reserve the plan asks for, or a negative number when it does not say
     * @param advice   the advice of today, or null
     * @return null when there is no workout to start from
     */
    public static Prescription next(Exercise exercise, int sets, int rir, LiftTimeline line, Gym gym,
                                    TrainingAdvice advice, StrengthContext context) {
        double max = maxToday(line, advice, context);
        if (max <= 0) {
            return null;
        }
        int reserve = rir < 0 ? StrengthConfig.DEFAULT_RIR : rir;
        int planned = advice != null && advice.getSetsChange() != 0
                && (!advice.isAccessoriesOnly() || !exercise.isCompound()) ? advice.adjustSets(sets) : sets;
        boolean afterBreak = line.daysSinceLast() > StrengthConfig.BREAK_DAYS;
        boolean easyWeek = advice != null && advice.getWeightMultiplier() < 1;
        max = LoadPicker.forSets(max, sets);

        int low = exercise.getMinReps();
        int high = exercise.getMaxReps();
        int aim = aim(low, high);
        double step = exercise.weightStep(gym);
        double cap = cap(line, step);
        double base = lightest(exercise, gym, RepCurve.weight(max, aim + reserve, line.curve()));
        LoadPicker.Target target = LoadPicker.pick(max, line.curve(), aim, low, high, reserve, base, step, cap);

        Prescription.Reason reason = afterBreak ? Prescription.Reason.AFTER_BREAK
                : easyWeek ? Prescription.Reason.PLANNED_EASY_WEEK : Prescription.Reason.BY_ESTIMATE;
        if (advice != null && !advice.isProgressionAllowed()) {
            double proven = line.provenFor(target.reps);
            if (proven > 0 && target.kg > proven) {
                target = new LoadPicker.Target(proven, target.reps);
                reason = Prescription.Reason.HOLD;
            }
        }
        boolean usual = reason == Prescription.Reason.BY_ESTIMATE;
        if (usual && planned == sets && line.answersMissing() && target.reps >= StrengthConfig.OPEN_SET_MIN_REPS
                && (advice == null || advice.isProgressionAllowed())) {
            reason = Prescription.Reason.OPEN_SET;
        } else if (usual && planned != sets) {
            reason = Prescription.Reason.LIGHT_DAY;
        }
        return new Prescription(exercise.getId(), target.kg, target.reps, planned, reason);
    }

    /** The max to plan today with: the estimate, the form of the day, a long break and an easy week. 0 without one. */
    private static double maxToday(LiftTimeline line, TrainingAdvice advice, StrengthContext context) {
        StrengthState today = line.today();
        return today == null ? 0 : today.max() * context.formOn(context.today())
                * (line.daysSinceLast() > StrengthConfig.BREAK_DAYS ? StrengthConfig.AFTER_BREAK : 1)
                * (advice == null ? 1 : Math.min(1, advice.getWeightMultiplier()));
    }

    /** The heaviest weight that may be asked for today. */
    private static double cap(LiftTimeline line, double step) {
        return Math.max(line.bestLately() * StrengthConfig.CAP_ABOVE_BEST, line.bestLately() + step);
    }

    /**
     * The sets of one day of the bench program, or null when there is no workout to start from. The plain
     * target holds the lighter sets, so a version of the app without different sets asks for something sensible.
     */
    public static Prescription next(Exercise exercise, PlannedExercise.Role role, BenchBlock block, LiftTimeline line,
                                    Gym gym, TrainingAdvice advice, StrengthContext context) {
        double max = maxToday(line, advice, context);
        if (max <= 0) {
            return null;
        }
        List<SetGoal> goals = block.isTestDay(role)
                ? BenchProgram.testDay(max, block.plan().getGoalKg(), exercise, gym)
                : BenchProgram.goals(block.week(role), role, block.plan().isShortOnTime(), max,
                        cap(line, exercise.weightStep(gym)), exercise, gym);
        if (advice != null && !advice.isProgressionAllowed()) {
            for (SetGoal goal : goals) {
                double proven = line.provenFor(goal.getReps());
                goal.setWeight(proven > 0 ? Math.min(proven, goal.getWeight()) : goal.getWeight());
            }
        }
        SetGoal plain = goals.get(block.isTestDay(role) ? 0 : goals.size() - 1);
        return new Prescription(exercise.getId(), plain.getWeight(), plain.getReps(), goals.size(),
                Prescription.Reason.BLOCK_WEEK).withGoals(goals);
    }

    /**
     * The weight for the rest of the sets after the first one went very differently from the plan.
     *
     * @param target the frozen target of this lift
     * @param reps   what was done in the first set with the target weight
     * @param rir    the reps left as the user said, or null
     * @return the other weight, or 0 when the plan still fits
     */
    public static double correction(Exercise exercise, Prescription target, int reps, Integer rir, LiftTimeline line,
                                    Gym gym, StrengthContext context) {
        StrengthState before = line.today();
        if (before == null || target.getWeight() <= 0 || reps < 1 || reps > StrengthConfig.MAX_REPS) {
            return 0;
        }
        int reserve = target.getRir() < 0 ? StrengthConfig.DEFAULT_RIR : target.getRir();
        int wanted = target.getReps() + reserve;
        boolean failed = reps < target.getReps() && (rir == null || rir == 0);
        double could = reps + (failed ? 0 : rir == null ? reserve : rir);
        if (Math.abs(could - wanted) < StrengthConfig.SURPRISE_REPS) {
            return 0;
        }
        // Today counts more than the months before it: the set itself says what is possible today.
        double max = LoadPicker.forSets(RepCurve.max(target.getWeight(), Math.max(1, could), line.curve()), 2);
        double step = exercise.weightStep(gym);
        double cap = Math.max(target.getWeight() * StrengthConfig.CAP_ABOVE_BEST, target.getWeight() + step);
        double weight = RepCurve.weight(max, wanted, line.curve());
        double base = lightest(exercise, gym, weight);
        double kg = base + Math.max(0, Math.floor((Math.min(weight, cap) - base) / step + 1e-9)) * step;
        boolean sameWay = could > wanted ? kg > target.getWeight() : kg < target.getWeight();
        return sameWay ? kg : 0;
    }

    /** The middle of a range, rounded up: 3-5 aims at 4 and 1-2 at 2. */
    static int aim(int low, int high) {
        return (low + high + 1) / 2;
    }

    /** The empty bar, or the smallest step for a machine, dumbbells and for someone with a lighter bar. */
    static double lightest(Exercise exercise, Gym gym, double wanted) {
        double step = exercise.weightStep(gym);
        double bar = exercise.getEquipment() == Equipment.BARBELL && gym != null ? gym.getBarWeight() : step;
        return wanted < bar ? step : bar;
    }
}
