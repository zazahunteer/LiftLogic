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

    public static String unit() {
        return AppLanguage.unit(pounds() ? "lb" : "kg");
    }
}
