package com.liftlogic.app.ui;

import java.time.LocalDate;

/**
 * The texts of weights, tonnage, metrics and date ranges. Values stay in
 * kilograms until this last step, so changing units never adds a rounding error.
 */
public final class ProgressText {

    private static final String DAY_MONTH = "d MMM";

    private ProgressText() {
    }

    public static String day(long epochDay) {
        return AppLanguage.date(DAY_MONTH).format(LocalDate.ofEpochDay(epochDay));
    }
}
