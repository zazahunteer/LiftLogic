package com.liftlogic.app.core.body;

/**
 * The kinds of body measurement LiftLogic keeps. Each one has one unit inside
 * the app (kilograms, centimetres or percent); the screen converts to the
 * user's units only for display and input.
 *
 * Body mass is a measurement of the person. It is never the load on a bar and
 * never a strength record, which live in their own classes.
 */
public enum BodyMetric {
    WEIGHT(Dimension.MASS, false, 20, 400),
    WAIST(Dimension.LENGTH, false, 30, 250),
    HIPS(Dimension.LENGTH, false, 30, 250),
    CHEST(Dimension.LENGTH, false, 30, 250),
    NECK(Dimension.LENGTH, false, 15, 80),
    UPPER_ARM(Dimension.LENGTH, true, 10, 80),
    FOREARM(Dimension.LENGTH, true, 10, 60),
    THIGH(Dimension.LENGTH, true, 20, 120),
    CALF(Dimension.LENGTH, true, 15, 80),
    /** A percentage the user read from a device or a test. Always an estimate of that method. */
    BODY_FAT(Dimension.PERCENT, false, 2, 75),
    /** Lean body mass as a device estimates it. It is not skeletal muscle mass. */
    LEAN_MASS(Dimension.MASS, false, 10, 250);

    public enum Dimension { MASS, LENGTH, PERCENT }

    public final Dimension dimension;
    /** True when the user may record a left and a right value. */
    public final boolean sided;
    /** The plausible range in the internal unit; anything outside is a typing mistake. */
    public final double min;
    public final double max;

    BodyMetric(Dimension dimension, boolean sided, double min, double max) {
        this.dimension = dimension;
        this.sided = sided;
        this.min = min;
        this.max = max;
    }

    /** The tape measurements, in the order the entry sheet lists them. */
    public static final BodyMetric[] TAPE = {WAIST, HIPS, CHEST, NECK, UPPER_ARM, FOREARM, THIGH, CALF};

    public boolean valid(double internalValue) {
        return Double.isFinite(internalValue) && internalValue >= min && internalValue <= max;
    }

    /** Null for an unknown name, so an old or damaged row never crashes a screen. */
    public static BodyMetric parse(String name) {
        if (name == null) {
            return null;
        }
        try {
            return valueOf(name);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }
}
