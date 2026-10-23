package com.liftlogic.app.ui;

import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.liftlogic.app.R;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.nutrition.NutritionScore;
import com.liftlogic.app.core.nutrition.NutritionTargets;

import java.text.NumberFormat;

/**
 * The four numbers of a day: energy, protein, carbohydrates and fat. A missing value is "Not logged" and never
 * zero, and a meter is drawn only next to a real target.
 */
final class FoodNumbers {
    private final BaseActivity screen;
    private final NumberFormat whole = NumberFormat.getIntegerInstance(AppLanguage.locale());

    FoodNumbers(BaseActivity screen) {
        this.screen = screen;
    }

    void addTo(LinearLayout page, NutritionDay day, NutritionTargets.Result targets) {
        LinearLayout card = PageUi.column(screen);
        card.setBackgroundResource(R.drawable.bg_group);
        int pad = screen.getResources().getDimensionPixelSize(R.dimen.card_padding);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(screen, 12);
        page.addView(card, params);
        energy(card, day, targets);
        macros(card, day, targets);
    }

    private void energy(LinearLayout content, NutritionDay day, NutritionTargets.Result targets) {
        LinearLayout hero = PageUi.column(screen);
        content.addView(hero);
        boolean empty = day == null || !day.hasAnything();
        if (empty) {
            TextView title = PageUi.text(screen, screen.getString(R.string.gx_nothing_logged),
                    R.style.Text_Feature);
            ViewCompat.setAccessibilityHeading(title, true);
            hero.addView(title);
            hero.addView(PageUi.text(screen, screen.getString(R.string.gx_nothing_logged_body), R.style.Text_Secondary));
            return;
        }
        if (day.getKcal() == null) {
            hero.addView(PageUi.text(screen, screen.getString(R.string.gx_not_logged), R.style.Text_Feature));
            hero.addView(PageUi.text(screen, screen.getString(R.string.gx_energy_not_logged), R.style.Text_Secondary));
            return;
        }
        long kcal = Math.round(day.getKcal());
        LinearLayout line = new LinearLayout(screen);
        line.setGravity(Gravity.BOTTOM);
        TextView number = new TextView(screen);
        number.setTextAppearance(R.style.Text_Hero);
        PageUi.fitLineHeight(number);
        number.setText(whole.format(kcal));
        TextView unit = new TextView(screen);
        unit.setTextAppearance(R.style.Text_HeroUnit);
        unit.setText(R.string.gx_kcal_logged);
        unit.setPaddingRelative(PageUi.dp(screen, 8), 0, 0, PageUi.dp(screen, 9));
        line.addView(number);
        line.addView(unit);
        line.setContentDescription(whole.format(kcal) + " " + screen.getString(R.string.gx_kcal_logged));
        line.setFocusable(true);
        hero.addView(line);

        if (targets.kcal == null) {
            hero.addView(PageUi.text(screen, screen.getString(R.string.gx_no_target), R.style.Text_Secondary));
            return;
        }
        boolean own = targets.has(NutritionTargets.Limit.MANUAL_KCAL);
        String target = own ? screen.getString(R.string.gx_target_kcal, whole.format(targets.kcal))
                : screen.getString(R.string.gx_target_kcal_range, whole.format(targets.kcalLow),
                        whole.format(targets.kcalHigh));
        long difference = targets.kcal - kcal;
        String remaining = difference >= 0 ? screen.getString(R.string.gx_kcal_left, whole.format(difference))
                : screen.getString(R.string.gx_kcal_over, whole.format(-difference));
        hero.addView(PageUi.text(screen, target + " · " + remaining, R.style.Text_Secondary));
        hero.addView(meter(kcal, targets.kcal));
    }

    /** A restrained neutral meter; drawn only with a valid target and quantity. Over target stays full, not red. */
    private View meter(double value, double target) {
        LinearProgressIndicator bar = new LinearProgressIndicator(screen);
        bar.setMax(1000);
        bar.setProgress((int) Math.round(Math.min(1, value / target) * 1000));
        bar.setTrackThickness(PageUi.dp(screen, 4));
        bar.setIndicatorColor(screen.getColor(R.color.text_secondary));
        bar.setTrackColor(screen.getColor(R.color.surface_higher));
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(screen, 10);
        bar.setLayoutParams(params);
        return bar;
    }

    private void macros(LinearLayout content, NutritionDay day, NutritionTargets.Result targets) {
        boolean stacked = Rows.isCompact(screen);
        LinearLayout group = new LinearLayout(screen);
        group.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(screen, 12);
        content.addView(group, params);
        group.addView(macro(R.drawable.ic_macro_protein, R.color.tint_protein, R.string.gx_protein,
                day == null ? null : day.getProteinG(), targets.proteinG, stacked));
        group.addView(macro(R.drawable.ic_macro_carbs, R.color.tint_carbs, R.string.gx_carbs,
                day == null ? null : day.getCarbsG(), targets.carbsG, stacked));
        group.addView(macro(R.drawable.ic_macro_fat, R.color.tint_fat, R.string.gx_fat,
                day == null ? null : day.getFatG(), targets.fatG, stacked));
        if (day != null && NutritionScore.macrosDisagree(day)) {
            content.addView(PageUi.text(screen, screen.getString(R.string.gx_macros_disagree), R.style.Text_Secondary));
        }
    }

    private View macro(int icon, int tint, int name, Double grams, Integer target, boolean stacked) {
        LinearLayout cell = PageUi.column(screen);
        cell.setLayoutParams(stacked ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1));
        cell.setPaddingRelative(0, PageUi.dp(screen, 6), PageUi.dp(screen, 12), PageUi.dp(screen, 10));
        LinearLayout head = new LinearLayout(screen);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView image = new ImageView(screen);
        image.setImageResource(icon);
        image.setColorFilter(screen.getColor(tint));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int size = PageUi.dp(screen, 18);
        head.addView(image, new LinearLayout.LayoutParams(size, size));
        TextView label = PageUi.text(screen, screen.getString(name), R.style.Text_Secondary);
        label.setPaddingRelative(PageUi.dp(screen, 6), 0, 0, 0);
        head.addView(label);
        cell.addView(head);
        String value = grams == null ? screen.getString(R.string.gx_not_logged)
                : screen.getString(R.string.gx_grams, whole.format(Math.round(grams)));
        TextView number = PageUi.text(screen, value, grams == null ? R.style.Text_Body : R.style.Text_Title_Num);
        number.setPadding(0, PageUi.dp(screen, 4), 0, 0);
        if (grams != null) {
            number.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        } else {
            number.setTextColor(screen.getColor(R.color.text_muted));
        }
        cell.addView(number);
        String targetText = target == null ? screen.getString(R.string.gx_no_macro_target)
                : screen.getString(R.string.gx_of_grams, whole.format(target));
        TextView of = PageUi.text(screen, targetText, R.style.Text_Caption);
        of.setPadding(0, 0, 0, 0);
        cell.addView(of);
        if (grams != null && target != null && target > 0) {
            cell.addView(meter(grams, target));
        }
        cell.setContentDescription(
                screen.getString(R.string.gx_macro_description, screen.getString(name), value + ", " + targetText));
        cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        for (int i = 0; i < cell.getChildCount(); i++) {
            cell.getChildAt(i).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        return cell;
    }
}
