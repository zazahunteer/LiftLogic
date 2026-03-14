package com.liftlogic.app.core.model;

/**
 * Estimates the heaviest weight a person can lift once (one-rep max).
 */
public final class OneRepMax {

    private OneRepMax() {
    }

    /**
     * Epley formula: weight * (1 + reps / 30).
     *
     * @return the estimated max, or 0 when the weight or the reps are not positive
     */
    public static double epley(double weight, int reps) {
        if (weight <= 0 || reps <= 0) {
            return 0;
        }
        return weight * (1 + reps / 30.0);
    }

    /** The Epley formula turned around: the weight that allows this many reps at most. */
    public static double weightFor(double oneRepMax, int reps) {
        return oneRepMax <= 0 || reps <= 0 ? 0 : oneRepMax / (1 + reps / 30.0);
    }
}
