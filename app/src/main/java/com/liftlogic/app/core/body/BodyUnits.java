package com.liftlogic.app.core.body;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Units of body measurements: kilograms or pounds, centimetres or inches.
 *
 * Inside the app a value is always kg, cm or percent, rounded to a fixed
 * number of decimals so switching units back and forth never drifts. When the
 * user saves the number that was already shown, the original value is kept,
 * so 82.4 kg shown as 181.7 lb and saved again stays 82.4 kg.
 *
 * Input accepts a dot or a comma as the decimal mark ("82,4" and "82.4"),
 * because both are normal on phones. Only one mark is accepted: "1.234,5" is
 * rejected instead of guessed, and the range check then catches a value such
 * as "1,234" kg that is clearly not a body measurement.
 */
public final class BodyUnits {

    public static final double KG_PER_LB = 0.45359237;
    public static final double CM_PER_IN = 2.54;
    /** Internal precision: grams and tenths of a millimetre. */
    private static final int INTERNAL_DECIMALS = 3;

    private BodyUnits() {
    }

    /** The unit shown for a metric: "kg", "lb", "cm", "in" or "%". */
    public static String unit(BodyMetric metric, boolean pounds, boolean inches) {
        switch (metric.dimension) {
            case MASS:
                return pounds ? "lb" : "kg";
            case LENGTH:
                return inches ? "in" : "cm";
            default:
                return "%";
        }
    }

    public static double toDisplay(BodyMetric metric, double internal, boolean pounds, boolean inches) {
        switch (metric.dimension) {
            case MASS:
                return pounds ? internal / KG_PER_LB : internal;
            case LENGTH:
                return inches ? internal / CM_PER_IN : internal;
            default:
                return internal;
        }
    }

    public static double toInternal(BodyMetric metric, double display, boolean pounds, boolean inches) {
        double value;
        switch (metric.dimension) {
            case MASS:
                value = pounds ? display * KG_PER_LB : display;
                break;
            case LENGTH:
                value = inches ? display * CM_PER_IN : display;
                break;
            default:
                value = display;
        }
        return round(value, INTERNAL_DECIMALS);
    }

    /** The value a screen shows, with one decimal: 82.4, 181.7. */
    public static double shown(BodyMetric metric, double internal, boolean pounds, boolean inches) {
        return round(toDisplay(metric, internal, pounds, inches), 1);
    }

    /**
     * The internal value for what the user typed. When the text is exactly
     * the value that was shown, the original internal value is returned.
     *
     * @param original the stored value, or null for a new reading
     */
    public static double fromInput(BodyMetric metric, double typed, Double original, boolean pounds, boolean inches) {
        if (original != null) {
            double shown = shown(metric, original, pounds, inches);
            if (Double.compare(shown, round(typed, 1)) == 0) {
                return original;
            }
        }
        return toInternal(metric, typed, pounds, inches);
    }

    /**
     * Reads a typed decimal number. Returns null for an empty field and
     * throws NumberFormatException for text that is not one plain number.
     */
    public static Double parse(String text) {
        if (text == null) {
            return null;
        }
        String clean = text.trim().replace(' ', ' ');
        if (clean.isEmpty()) {
            return null;
        }
        int marks = 0;
        for (char c : clean.toCharArray()) {
            if (c == ',' || c == '.') {
                marks++;
            } else if (c < '0' || c > '9') {
                throw new NumberFormatException(text);
            }
        }
        if (marks > 1) {
            throw new NumberFormatException(text);
        }
        String normalized = clean.replace(',', '.');
        if (normalized.startsWith(".") || normalized.endsWith(".")) {
            throw new NumberFormatException(text);
        }
        double value = Double.parseDouble(normalized);
        if (!Double.isFinite(value)) {
            throw new NumberFormatException(text);
        }
        return value;
    }

    static double round(double value, int decimals) {
        return new BigDecimal(Double.toString(value)).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }
}
