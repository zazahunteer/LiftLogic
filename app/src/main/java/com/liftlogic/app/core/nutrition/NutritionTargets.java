package com.liftlogic.app.core.nutrition;

import com.liftlogic.app.core.engine.ProfileRules;
import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * Daily food targets, version nutrition_v1: energy, protein, fat and carbs.
 *
 * Energy starts from the Mifflin-St Jeor equation for resting energy:
 *   REE = 10 * weightKg + 6.25 * heightCm - 5 * ageYears + s,   s = +5 or -161
 *   TDEE = REE * PAL
 * This is an ESTIMATE for a healthy adult, not a measured metabolism. The
 * activity factors, the size of the surplus or deficit and the macro split
 * are starting settings of the app, not the one correct diet.
 */
public final class NutritionTargets {

    public static final String VERSION = "nutrition_v1";

    /** Rough activity factors for the day outside the gym. Training is already inside them. */
    public static final double PAL_SEDENTARY = 1.2;
    public static final double PAL_LIGHT = 1.375;
    public static final double PAL_MODERATE = 1.55;
    public static final double PAL_HIGH = 1.725;

    /** A moderate gain is about +5..10%, a moderate loss about -10..15%. The middle is used. */
    public static final double GAIN_FACTOR = 1.075;
    public static final double LOSE_FACTOR = 0.875;

    public static final double PROTEIN_G_PER_KG = 1.8;
    public static final double FAT_ENERGY_SHARE = 0.275;
    /** The range shown around the estimate, because the estimate is not exact. */
    public static final double RANGE_SHARE = 0.05;

    public static final int ADULT_AGE = 18;
    private static final double KCAL_PER_G_PROTEIN = 4;
    private static final double KCAL_PER_G_CARBS = 4;
    private static final double KCAL_PER_G_FAT = 9;

    /** Why a target is missing or limited. The screen turns each into a sentence. */
    public enum Limit {
        NEED_BODY_DATA, EQUATION_NOT_CHOSEN, UNDER_18, GENTLE_MODE, MANUAL_KCAL, MANUAL_PROTEIN,
        PROTEIN_TOO_HIGH_FOR_ENERGY, WEIGHT_IS_OLD
    }

    /** The answer. A null number means "the app can not estimate it from what it knows". */
    public static final class Result {
        public Integer kcal;
        public Integer kcalLow;
        public Integer kcalHigh;
        public Integer proteinG;
        public Integer fatG;
        public Integer carbsG;
        /** Resting energy and the activity factor, for the "how it was calculated" block. */
        public Integer restingKcal;
        public Double activityFactor;
        public final List<Limit> limits = new ArrayList<>();

        public boolean has(Limit limit) {
            return limits.contains(limit);
        }

        /** True when both numbers the daily score needs are known and positive. */
        public boolean canScore() {
            return kcal != null && kcal > 0 && proteinG != null && proteinG > 0;
        }
    }

    private static final long WEIGHT_OLD_MILLIS = 90L * 24 * 3600_000;

    private NutritionTargets() {
    }

    public static double activityFactor(String level) {
        if ("SEDENTARY".equals(level)) {
            return PAL_SEDENTARY;
        }
        if ("MODERATE".equals(level)) {
            return PAL_MODERATE;
        }
        return "HIGH".equals(level) ? PAL_HIGH : PAL_LIGHT;
    }

    /** REE by Mifflin-St Jeor. @param constant +5 or -161 */
    public static double restingEnergy(double weightKg, double heightCm, int ageYears, double constant) {
        return 10 * weightKg + 6.25 * heightCm - 5 * ageYears + constant;
    }

    /**
     * @param currentYear to turn the year of birth into an age
     * @param nowMillis   to notice a body weight that was entered long ago
     */
    public static Result compute(UserProfile profile, int currentYear, long nowMillis) {
        Result result = new Result();
        int age = ProfileRules.ageIn(profile, currentYear);
        boolean minor = age > 0 && age < ADULT_AGE;
        boolean gentle = profile.isGentleNutrition() || minor;
        if (minor) {
            result.limits.add(Limit.UNDER_18);
        }
        if (profile.isGentleNutrition()) {
            result.limits.add(Limit.GENTLE_MODE);
        }

        boolean hasBody = profile.getWeightKg() > 0 && profile.getHeightCm() > 0 && age > 0;
        Double energy = null;
        double spread = RANGE_SHARE;

        if (profile.getManualKcal() > 0) {
            energy = (double) profile.getManualKcal();
            result.limits.add(Limit.MANUAL_KCAL);
        } else if (hasBody && !minor) {
            // The equation is not meant for children, so under 18 gets no automatic number.
            double low = restingEnergy(profile.getWeightKg(), profile.getHeightCm(), age, -161);
            double high = restingEnergy(profile.getWeightKg(), profile.getHeightCm(), age, 5);
            double resting;
            if ("PLUS_5".equals(profile.getEnergyEquation())) {
                resting = high;
            } else if ("MINUS_161".equals(profile.getEnergyEquation())) {
                resting = low;
            } else {
                // The user did not choose the constant: the middle is used and the range gets wider.
                resting = (low + high) / 2;
                spread = Math.max(spread, (high - low) / 2 / resting);
                result.limits.add(Limit.EQUATION_NOT_CHOSEN);
            }
            double factor = activityFactor(profile.getActivityLevel());
            double total = resting * factor;
            // In gentle mode the app never sets a deficit or surplus by itself.
            if (!gentle) {
                if ("GAIN".equals(profile.getNutritionGoal())) {
                    total *= GAIN_FACTOR;
                } else if ("LOSE".equals(profile.getNutritionGoal())) {
                    total *= LOSE_FACTOR;
                }
            }
            energy = total;
            result.restingKcal = (int) Math.round(resting);
            result.activityFactor = factor;
            if (profile.getWeightUpdatedAt() > 0 && nowMillis - profile.getWeightUpdatedAt() > WEIGHT_OLD_MILLIS) {
                result.limits.add(Limit.WEIGHT_IS_OLD);
            }
        } else if (!minor) {
            result.limits.add(Limit.NEED_BODY_DATA);
        }

        if (energy != null) {
            result.kcal = roundTo(energy, 10);
            result.kcalLow = roundTo(energy * (1 - spread), 10);
            result.kcalHigh = roundTo(energy * (1 + spread), 10);
        }

        Double protein = null;
        if (profile.getManualProteinG() > 0) {
            protein = (double) profile.getManualProteinG();
            result.limits.add(Limit.MANUAL_PROTEIN);
        } else if (profile.getWeightKg() > 0 && !minor) {
            protein = profile.getWeightKg() * PROTEIN_G_PER_KG;
        }
        if (protein != null) {
            result.proteinG = (int) Math.round(protein);
        }

        // Fat is a share of the energy, carbs are what is left. The split is checked, not assumed.
        if (energy != null && protein != null) {
            double fat = energy * FAT_ENERGY_SHARE / KCAL_PER_G_FAT;
            double carbs = (energy - protein * KCAL_PER_G_PROTEIN - fat * KCAL_PER_G_FAT) / KCAL_PER_G_CARBS;
            if (carbs < 0) {
                // The protein target does not fit into the energy: no macro plan is invented.
                result.limits.add(Limit.PROTEIN_TOO_HIGH_FOR_ENERGY);
            } else {
                result.fatG = (int) Math.round(fat);
                result.carbsG = (int) Math.round(carbs);
            }
        }
        return result;
    }

    /** 4 * protein + 4 * carbs + 9 * fat, the energy that the macros add up to. */
    public static double energyOf(double proteinG, double carbsG, double fatG) {
        return KCAL_PER_G_PROTEIN * proteinG + KCAL_PER_G_CARBS * carbsG + KCAL_PER_G_FAT * fatG;
    }

    private static int roundTo(double value, int step) {
        return (int) (Math.round(value / step) * step);
    }
}
