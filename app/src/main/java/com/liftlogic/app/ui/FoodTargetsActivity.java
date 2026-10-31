package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.util.function.Consumer;

/** Food > Targets > Edit: the aim, own numbers instead of the estimate, and how strict the food page is. */
public class FoodTargetsActivity extends ProfilePage {
    private static final int HIGHEST_KCAL = 15_000;
    private static final int HIGHEST_PROTEIN_G = 1_000;

    @Override
    int title() {
        return R.string.ux_nutrition_targets;
    }

    @Override
    void draw(LinearLayout content) {
        UserProfile profile = AppData.get().getProfile();
        LinearLayout targets = Rows.group(content);
        ProfileRows.choice(this, targets, R.string.ux_energy_goal, 0, R.array.energy_choices,
                new String[]{"MAINTAIN", "LOSE", "GAIN"}, profile.getNutritionGoal(), goal -> {
                    profile.setNutritionGoal(goal);
                    profile.setNutritionTargetsChangedAt(System.currentTimeMillis());
                });
        own(targets, R.string.target_energy, R.string.ux_daily_energy_kcal_0_uses_estimate, R.string.kcal_short,
                profile.getManualKcal(), HIGHEST_KCAL, profile::setManualKcal);
        own(targets, R.string.target_protein, R.string.ux_daily_protein_g_0_uses_estimate, R.string.gram_short,
                profile.getManualProteinG(), HIGHEST_PROTEIN_G, profile::setManualProteinG);

        LinearLayout look = Rows.nextGroup(content);
        turn(look, R.string.set_gentle, R.string.set_gentle_note, profile.isGentleNutrition(), profile::setGentleNutrition);
        turn(look, R.string.set_score, R.string.set_score_note, profile.isNutritionScoreEnabled(),
                profile::setNutritionScoreEnabled);
    }

    private void turn(LinearLayout group, int title, int note, boolean on, Consumer<Boolean> save) {
        SwitchRow.add(group, getString(title), getString(note), on, now -> {
            save.accept(now);
            AppData.get().saveProfile();
        });
    }

    /** A number of the user, or the estimate while it is 0. */
    private void own(LinearLayout group, int title, int question, int unit, int number, int highest, IntSetter save) {
        String value = number == 0 ? getString(R.string.target_estimated)
                : getString(R.string.rd_value_unit, String.valueOf(number), getString(unit));
        ProfileRows.number(this, group, getString(title), value, getString(question), String.valueOf(number), 0, highest,
                answer -> save.set((int) answer));
    }

    private interface IntSetter {
        void set(int number);
    }
}
