package com.liftlogic.app.ui;

import com.liftlogic.app.core.model.Pounds;
import com.liftlogic.app.data.AppData;

public final class WeightUnits {
    public static boolean pounds() {
        return AppData.get().getProfile() != null && Pounds.chosen(AppData.get().getProfile().getUnits());
    }

    public static double display(double kg) {
        return pounds() ? Pounds.fromKilograms(kg) : kg;
    }

    public static double kg(double display) {
        return pounds() ? Pounds.toKilograms(display) : display;
    }

    public static double fromInput(double input, double originalKg) {
        return fromInput(input, originalKg, pounds());
    }

    public static double fromInput(double input, double originalKg, boolean pounds) {
        return pounds ? Pounds.toKilograms(input) : input;
    }

    public static String unit() {
        return AppLanguage.unit(pounds() ? "lb" : "kg");
    }
}
