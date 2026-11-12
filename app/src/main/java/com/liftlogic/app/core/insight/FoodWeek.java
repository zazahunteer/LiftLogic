package com.liftlogic.app.core.insight;

import com.liftlogic.app.core.nutrition.NutritionDay;

import java.util.function.LongFunction;

/**
 * The weekly food average of one nutrient, counted only over days the user
 * confirmed as complete and that really carry that nutrient.
 *
 * A partial day never counts: a low total on an unfinished day is a missing
 * meal, not under-eating. A day with energy but no protein counts for energy
 * only. Zero is a real number and counts. The denominator is always reported.
 * Pure Java, tested on the computer.
 */
public final class FoodWeek {

    public enum Nutrient { ENERGY, PROTEIN, CARBS, FAT }

    /** The average of one nutrient; {@link #average} is null when it is not eligible. */
    public static final class Average {
        public final Nutrient nutrient;
        public final long fromDay;
        public final long toDay;
        public final int completeDaysWithField;
        public final int completeDays;
        public final int partialDays;
        public final Double average;

        Average(Nutrient nutrient, long fromDay, long toDay, int completeDaysWithField, int completeDays,
                int partialDays, Double average) {
            this.nutrient = nutrient;
            this.fromDay = fromDay;
            this.toDay = toDay;
            this.completeDaysWithField = completeDaysWithField;
            this.completeDays = completeDays;
            this.partialDays = partialDays;
            this.average = average;
        }
    }

    private FoodWeek() {
    }

    /** The 7 days that end on {@code toDay}. */
    public static Average average(LongFunction<NutritionDay> days, Nutrient nutrient, long toDay) {
        long fromDay = toDay - InsightRules.FOOD_WINDOW_DAYS + 1;
        double sum = 0;
        int withField = 0;
        int complete = 0;
        int partial = 0;
        for (long day = fromDay; day <= toDay; day++) {
            NutritionDay food = days.apply(day);
            if (food == null || !food.hasAnything()) {
                continue;
            }
            if (!food.isComplete()) {
                partial++;
                continue;
            }
            complete++;
            Double value = valueOf(food, nutrient);
            if (value != null) {
                sum += value;
                withField++;
            }
        }
        Double average = withField >= InsightRules.FOOD_MIN_COMPLETE_DAYS ? sum / withField : null;
        return new Average(nutrient, fromDay, toDay, withField, complete, partial, average);
    }

    public static Double valueOf(NutritionDay day, Nutrient nutrient) {
        switch (nutrient) {
            case ENERGY:
                return day.getKcal();
            case PROTEIN:
                return day.getProteinG();
            case CARBS:
                return day.getCarbsG();
            default:
                return day.getFatG();
        }
    }
}
