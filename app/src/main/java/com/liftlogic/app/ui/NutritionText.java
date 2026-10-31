package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.nutrition.NutritionScore;
import com.liftlogic.app.core.nutrition.NutritionTargets;

/**
 * The words for food numbers. An unknown value is written as "unknown",
 * never as 0, and a target is written as "about", because it is an estimate.
 */
public final class NutritionText {

    private NutritionText() {
    }

    /** For example "1450 / about 2500 kcal · protein 95 / 150 g". */
    public static String summary(Context context, NutritionDay day, NutritionTargets.Result targets) {
        if (day == null || !day.hasAnything()) {
            return context.getString(R.string.food_nothing);
        }
        String energy = day.getKcal() == null ? context.getString(R.string.food_kcal_unknown)
                : targets.kcal == null ? context.getString(R.string.food_kcal, round(day.getKcal()))
                : context.getString(R.string.food_kcal_of, round(day.getKcal()), targets.kcal);
        String protein = day.getProteinG() == null ? context.getString(R.string.food_protein_unknown)
                : targets.proteinG == null ? context.getString(R.string.food_protein, round(day.getProteinG()))
                : context.getString(R.string.food_protein_of, round(day.getProteinG()), targets.proteinG);
        return energy + " · " + protein;
    }

    /** The state of the day: still open, or complete with the alignment number when it exists. */
    public static String state(Context context, NutritionDay day, NutritionTargets.Result targets,
                               boolean scoreEnabled) {
        if (day == null || !day.hasAnything()) {
            return context.getString(R.string.food_nothing_hint);
        }
        if (!day.isComplete()) {
            return context.getString(R.string.food_day_open);
        }
        Integer alignment = scoreEnabled && !targets.has(NutritionTargets.Limit.GENTLE_MODE)
                && !targets.has(NutritionTargets.Limit.UNDER_18) ? NutritionScore.alignment(day, targets) : null;
        return alignment == null ? context.getString(R.string.food_day_complete)
                : context.getString(R.string.food_day_complete_score, alignment);
    }

    /** "typed by hand" or the name of the app that gave the numbers. */
    public static String source(Context context, String source) {
        if (source == null || NutritionDay.SOURCE_MANUAL.equals(source)) {
            return context.getString(R.string.food_source_manual);
        }
        try {
            return context.getPackageManager().getApplicationLabel(
                    context.getPackageManager().getApplicationInfo(source, 0)).toString();
        } catch (Exception notInstalled) {
            return source;
        }
    }

    public static int round(double value) {
        return (int) Math.round(value);
    }
}
