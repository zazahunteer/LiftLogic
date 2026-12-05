package com.liftlogic.app.core.strength;

/**
 * Turns "about 5 reps with 2 left" into a weight that can really be put on this bar.
 * With big plate steps the weight stays and the reps move, so progress never waits for a 5 kg jump.
 */
public final class LoadPicker {

    public static final class Target {
        public final double kg;
        public final int reps;

        Target(double kg, int reps) {
            this.kg = kg;
            this.reps = reps;
        }
    }

    private LoadPicker() {
    }

    /** Every next set is a little harder, so the last planned set must still fit the plan. */
    public static double forSets(double maxToday, int sets) {
        return maxToday * (1 - StrengthConfig.SET_FATIGUE * (Math.max(1, sets) - 1));
    }

    /**
     * @param maxToday the estimated max multiplied by the form of the day
     * @param aimReps  the middle of what the plan wants
     * @param lowReps  the fewest reps this line allows
     * @param highReps the most reps this line allows
     * @param step     the smallest real jump in this gym
     * @param capKg    the heaviest weight allowed today, 0 for no cap
     */
    public static Target pick(double maxToday, double k, int aimReps, int lowReps, int highReps, int rir,
                              double barKg, double step, double capKg) {
        double wanted = RepCurve.weight(maxToday, aimReps + rir, k);
        if (capKg > 0) {
            wanted = Math.min(wanted, capKg);
        }
        double low = barKg + Math.floor(Math.max(0, wanted - barKg) / step + 1e-9) * step;
        Target best = null;
        double bestScore = Double.MAX_VALUE;
        for (double kg = Math.max(barKg, low - step); kg <= low + step + 1e-9; kg += step) {
            if (capKg > 0 && kg > capKg + 1e-9) {
                continue;
            }
            int possible = (int) Math.floor(RepCurve.repsToFailure(maxToday, kg, k) - rir + 0.35);
            int reps = Math.min(highReps, possible);
            if (reps < lowReps) {
                continue;
            }
            double score = Math.abs(reps - aimReps) + 0.5 * Math.max(0, possible - highReps);
            if (score < bestScore - 1e-9 || Math.abs(score - bestScore) < 1e-9 && kg > best.kg) {
                best = new Target(kg, reps);
                bestScore = score;
            }
        }
        return best != null ? best : new Target(Math.max(barKg, low - step), lowReps);
    }
}
