package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;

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

    /** The heaviest weight that may be asked for today. */
    private static double cap(LiftTimeline line, double step) {
        return Math.max(line.bestLately() * StrengthConfig.CAP_ABOVE_BEST, line.bestLately() + step);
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
