package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.model.Exercise;

/**
 * Links a weight, the reps a person could do with it and the one-rep max.
 * max = kg * (1 + (reps - 1) / k), where reps are counted to failure (done + left in reserve).
 * One rep gives exactly the weight itself, unlike Epley, which adds 3 percent to a single.
 *
 * The k values are fitted to the mean reps at a percent of the max in Nuzzo et al. 2024.
 */
public final class RepCurve {

    public static final double K_BENCH = StrengthConfig.K_BENCH;
    public static final double K_GENERAL = StrengthConfig.K_GENERAL;
    public static final double K_LEG_PRESS = StrengthConfig.K_LEG_PRESS;

    private RepCurve() {
    }

    /** The curve of a lift. All bench presses share one, a paused or a narrow one too. */
    public static double of(Exercise exercise) {
        String id = exercise.getId() == null ? "" : exercise.getId();
        return id.contains("bench_press") ? K_BENCH : id.equals("leg_press") ? K_LEG_PRESS : K_GENERAL;
    }

    public static double max(double kg, double repsToFailure, double k) {
        return kg <= 0 || repsToFailure < 1 ? 0 : kg * (1 + (repsToFailure - 1) / k);
    }

    public static double weight(double max, double repsToFailure, double k) {
        return max / (1 + (Math.max(1, repsToFailure) - 1) / k);
    }

    public static double repsToFailure(double max, double kg, double k) {
        return kg <= 0 ? 0 : 1 + k * (max / kg - 1);
    }
}
