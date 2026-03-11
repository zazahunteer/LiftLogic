package com.liftlogic.app.core.model;

/** The other unit of weight. Everything is stored in kilograms and turned into pounds only to be shown. */
public final class Pounds {
    public static final double PER_KILOGRAM = 2.20462262185;

    private Pounds() {
    }

    /** @param units the setting of the profile, "kg" or "lb" */
    public static boolean chosen(String units) {
        return "lb".equalsIgnoreCase(units);
    }

    public static double toKilograms(double pounds) {
        return pounds / PER_KILOGRAM;
    }

    public static double fromKilograms(double kilograms) {
        return kilograms * PER_KILOGRAM;
    }
}
