package com.liftlogic.app.ui;

import android.text.TextUtils;
import android.widget.LinearLayout;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liftlogic.app.R;
import com.liftlogic.app.core.nutrition.NutritionTargets;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

/** The daily targets in a sheet: the numbers, where they come from and why one is missing. */
final class NutritionTargetsPanel {
    private final BaseActivity activity;
    private final NumberFormat whole = NumberFormat.getIntegerInstance(AppLanguage.locale());

    NutritionTargetsPanel(BaseActivity activity) {
        this.activity = activity;
    }

    void open(NutritionTargets.Result targets, boolean today) {
        LinearLayout details = PageUi.column(activity);
        int margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        details.setPadding(margin, 0, margin, PageUi.dp(activity, 24));
        details.addView(PageUi.text(activity, activity.getString(R.string.gx_targets), R.style.Text_Feature));
        LinearLayout group = Rows.group(details);
        boolean ownKcal = targets.has(NutritionTargets.Limit.MANUAL_KCAL);
        String energy = targets.kcal == null ? activity.getString(R.string.gx_target_unset)
                : ownKcal ? activity.getString(R.string.gx_target_value_kcal, whole.format(targets.kcal))
                        : activity.getString(R.string.gx_target_value_range, whole.format(targets.kcalLow),
                                whole.format(targets.kcalHigh));
        Rows.add(group, 0, activity.getString(R.string.gx_target_energy), kind(targets.kcal, ownKcal), energy, null);
        boolean ownProtein = targets.has(NutritionTargets.Limit.MANUAL_PROTEIN);
        Rows.add(group, 0, activity.getString(R.string.gx_protein), kind(targets.proteinG, ownProtein), grams(targets.proteinG),
                null);
        Rows.add(group, 0, activity.getString(R.string.gx_carbs), kind(targets.carbsG, false), grams(targets.carbsG), null);
        Rows.add(group, 0, activity.getString(R.string.gx_fat), kind(targets.fatG, false), grams(targets.fatG), null);

        // Why an estimate is missing or limited: one grouped note.
        List<String> notes = new ArrayList<>();
        for (NutritionTargets.Limit limit : targets.limits) {
            String note = limitText(limit);
            if (note != null) {
                notes.add(note);
            }
        }
        if (!today) {
            notes.add(activity.getString(R.string.gx_targets_today_note));
        }
        if (!notes.isEmpty()) {
            details.addView(PageUi.text(activity, TextUtils.join("\n", notes), R.style.Text_Secondary));
        }
        LinearLayout actions = Rows.group(details);
        ((LinearLayout.LayoutParams) actions.getLayoutParams()).topMargin = PageUi.dp(activity, 8);
        BottomSheetDialog sheet = Sheets.show(activity, details, null);
        Rows.add(actions, 0, activity.getString(R.string.gx_edit_targets), null, null, () -> go(sheet, "targets"));
        Rows.add(actions, 0, activity.getString(R.string.gx_personal_details), null, null, () -> go(sheet, "personal"));
    }

    private void go(BottomSheetDialog sheet, String page) {
        sheet.dismiss();
        activity.startActivity(Places.of(activity, page));
    }

    /** "Your own" or "Estimate"; nothing when unset, because the value already says Not set. */
    private String kind(Integer value, boolean own) {
        return value == null ? null : activity.getString(own ? R.string.gx_target_own : R.string.gx_target_estimate);
    }

    private String grams(Integer value) {
        return value == null ? activity.getString(R.string.gx_target_unset)
                : activity.getString(R.string.gx_grams, whole.format(value));
    }

    private String limitText(NutritionTargets.Limit limit) {
        switch (limit) {
            case NEED_BODY_DATA:
                return activity.getString(R.string.limit_need_body);
            case EQUATION_NOT_CHOSEN:
                return activity.getString(R.string.limit_equation);
            case UNDER_18:
                return activity.getString(R.string.limit_under_18);
            case GENTLE_MODE:
                return activity.getString(R.string.limit_gentle);
            case PROTEIN_TOO_HIGH_FOR_ENERGY:
                return activity.getString(R.string.limit_protein_high);
            case WEIGHT_IS_OLD:
                return activity.getString(R.string.limit_weight_old);
            default:
                return null;
        }
    }
}
