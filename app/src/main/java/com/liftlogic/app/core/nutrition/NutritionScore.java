package com.liftlogic.app.core.nutrition;

/**
 * "Alignment with the food targets" for one finished day, from 0 to 100.
 *
 *   delta        = |intake - target| / target
 *   EnergyScore  = 100 when delta <= 0.10, else max(0, 100 - 250 * (delta - 0.10))
 *   ProteinScore = 100 * min(protein / proteinTarget, 1)
 *   Alignment    = round(0.60 * EnergyScore + 0.40 * ProteinScore)
 *
 * It is a simple, open product index: how close the day was to two targets.
 * It is NOT a score of diet quality or health. It exists only when the user
 * confirmed that the day is complete and both calories and protein are known.
 */
public final class NutritionScore {

    public static final double ENERGY_TOLERANCE = 0.10;
    public static final double ENERGY_SLOPE = 250;
    public static final double ENERGY_WEIGHT = 0.60;
    public static final double PROTEIN_WEIGHT = 0.40;
    /** A big gap between the macros and the stated energy is shown to the user as a likely typing error. */
    public static final double MACRO_MISMATCH_SHARE = 0.25;

    private NutritionScore() {
    }

    public static double energyScore(double intakeKcal, double targetKcal) {
        double delta = Math.abs(intakeKcal - targetKcal) / targetKcal;
        if (delta <= ENERGY_TOLERANCE) {
            return 100;
        }
        return Math.max(0, 100 - ENERGY_SLOPE * (delta - ENERGY_TOLERANCE));
    }

    /** Protein above the target gives no extra points. */
    public static double proteinScore(double proteinG, double targetG) {
        return 100 * Math.min(proteinG / targetG, 1);
    }

    /**
     * @return the index, or null when it must not be shown: the day is not
     *         confirmed as complete, a number is unknown, or a target is missing
     */
    public static Integer alignment(NutritionDay day, NutritionTargets.Result targets) {
        if (day == null || targets == null || !day.isComplete() || !targets.canScore()
                || day.getKcal() == null || day.getProteinG() == null
                || day.getKcal() < 0 || day.getProteinG() < 0) {
            return null;
        }
        double energy = energyScore(day.getKcal(), targets.kcal);
        double protein = proteinScore(day.getProteinG(), targets.proteinG);
        return (int) Math.round(ENERGY_WEIGHT * energy + PROTEIN_WEIGHT * protein);
    }

    /**
     * True when all three macros are known and their energy is far from the
     * stated calories. Small gaps (fiber, alcohol, rounding) are normal.
     */
    public static boolean macrosDisagree(NutritionDay day) {
        if (day.getKcal() == null || day.getKcal() <= 0 || day.getProteinG() == null
                || day.getCarbsG() == null || day.getFatG() == null) {
            return false;
        }
        double fromMacros = NutritionTargets.energyOf(day.getProteinG(), day.getCarbsG(), day.getFatG());
        return Math.abs(fromMacros - day.getKcal()) / day.getKcal() > MACRO_MISMATCH_SHARE;
    }
}
