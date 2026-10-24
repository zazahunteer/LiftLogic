package com.liftlogic.app.ui;

import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * The sheet with the totals of one day. A field that is left empty stays unknown, a typed 0 is kept as 0,
 * and saving never completes the day.
 */
final class NutritionEditor {
    private static final double MAX_KCAL = 10000;
    private static final double MAX_GRAMS = 1000;
    /** Energy, protein, carbs and fat, in the order of the fields. */
    private static final double[] LIMITS = {MAX_KCAL, MAX_GRAMS, MAX_GRAMS, MAX_GRAMS};

    private final BaseActivity activity;
    private final Runnable changed;
    private final List<TextInputLayout> fields = new ArrayList<>();
    private BottomSheetDialog sheet;

    NutritionEditor(BaseActivity activity, Runnable changed) {
        this.activity = activity;
        this.changed = changed;
    }

    void open(long epochDay, NutritionDay current) {
        if (sheet != null && sheet.isShowing()) {
            return;
        }
        LinearLayout form = PageUi.column(activity);
        int margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        form.setPadding(margin, 0, margin, PageUi.dp(activity, 24));
        TextView title = PageUi.text(activity, activity.getString(R.string.gx_totals_title), R.style.Text_Feature);
        ViewCompat.setAccessibilityHeading(title, true);
        form.addView(title);
        form.addView(PageUi.text(activity, activity.getString(R.string.gx_totals_for, ProgressText.dayWithYear(epochDay)),
                R.style.Text_Secondary));
        // An imported total is not pre-entered as the user's own numbers.
        boolean own = current != null && NutritionDay.SOURCE_MANUAL.equals(current.getSource());
        fields.clear();
        addField(form, R.string.gx_field_kcal, own ? current.getKcal() : null);
        addField(form, R.string.gx_field_protein, own ? current.getProteinG() : null);
        addField(form, R.string.gx_field_carbs, own ? current.getCarbsG() : null);
        addField(form, R.string.gx_field_fat, own ? current.getFatG() : null);
        MaterialButton save = PageUi.action(activity, activity.getString(R.string.gx_save_totals), true, null);
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(-1, -2);
        saveParams.topMargin = PageUi.dp(activity, 16);
        form.addView(save, saveParams);
        save.setOnClickListener(button -> save(epochDay, form, save));
        MaterialButton cancel = PageUi.action(activity, activity.getString(R.string.cancel), false, null);
        form.addView(cancel);

        sheet = Sheets.show(activity, form, null);
        String initial = typed();
        cancel.setOnClickListener(button -> leave(initial));
        SystemBars.padBottom(form);
        if (sheet.getWindow() != null) {
            sheet.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        sheet.setCancelable(false);
        sheet.setOnKeyListener((dialog, key, event) -> {
            if (key == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                leave(initial);
                return true;
            }
            return false;
        });
    }

    private void addField(LinearLayout form, @StringRes int hint, Double value) {
        TextInputLayout box = FieldErrors.clearing(new TextInputLayout(activity));
        box.setHint(activity.getString(hint));
        EditText input = new TextInputEditText(box.getContext());
        PageUi.decimal(input);
        input.setSingleLine(true);
        if (value != null) {
            input.setText(Formats.weight(value));
        }
        box.addView(input);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(activity, 10);
        form.addView(box, params);
        fields.add(box);
    }

    private static String text(TextInputLayout box) {
        return box.getEditText() == null ? "" : box.getEditText().getText().toString().trim();
    }

    private String typed() {
        List<String> texts = new ArrayList<>();
        for (TextInputLayout box : fields) {
            texts.add(text(box));
        }
        return String.join("|", texts);
    }

    private void leave(String initial) {
        if (typed().equals(initial)) {
            sheet.dismiss();
            return;
        }
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.gx_discard_changes)
                .setNegativeButton(R.string.gx_keep_editing, null)
                .setPositiveButton(R.string.gx_discard, (d, w) -> sheet.dismiss()).show();
    }

    private void save(long epochDay, LinearLayout form, MaterialButton button) {
        Double[] values = values();
        if (values == null || !button.isEnabled()) {
            return;
        }
        button.setEnabled(false);
        try {
            store(epochDay, values);
        } catch (RuntimeException failure) {
            button.setEnabled(true);
            Feedback.show(form, null, Feedback.Kind.ERROR, activity.getString(R.string.gx_couldnt_save), 0, null);
            return;
        }
        sheet.dismiss();
        changed.run();
        boolean online = activity.isOnline();
        activity.showFeedback(online ? Feedback.Kind.SAVED : Feedback.Kind.LOCAL,
                activity.getString(online ? R.string.gx_totals_saved : R.string.gx_saved_on_device), 0, null);
    }

    /** The typed numbers, null for an empty field. Null when one is wrong: the draft stays as typed. */
    private Double[] values() {
        Double[] values = new Double[LIMITS.length];
        TextInputLayout firstError = null;
        for (int i = 0; i < LIMITS.length; i++) {
            TextInputLayout box = fields.get(i);
            box.setError(null);
            String raw = text(box).replace(',', '.');
            if (raw.isEmpty()) {
                continue;
            }
            try {
                double value = Double.parseDouble(raw);
                if (!Double.isFinite(value) || value < 0 || value > LIMITS[i]) {
                    throw new NumberFormatException();
                }
                values[i] = value;
            } catch (NumberFormatException wrong) {
                box.setError(activity.getString(R.string.gx_field_range,
                        NumberFormat.getIntegerInstance(AppLanguage.locale()).format(LIMITS[i])));
                firstError = firstError == null ? box : firstError;
            }
        }
        if (firstError != null) {
            firstError.getEditText().requestFocus();
            return null;
        }
        return values;
    }

    private static void store(long epochDay, Double[] values) {
        DayLog log = AppData.get().days().ofOrNew(epochDay);
        NutritionDay day = log.getNutrition();
        if (day == null) {
            day = new NutritionDay();
            log.setNutrition(day);
        }
        // With a food app as the source, typed totals are an explicit day override.
        day.setOverride(AppData.get().getProfile().getNutritionSource() != null);
        day.setSource(NutritionDay.SOURCE_MANUAL);
        day.setKcal(values[0]);
        day.setProteinG(values[1]);
        day.setCarbsG(values[2]);
        day.setFatG(values[3]);
        day.setUpdatedAt(System.currentTimeMillis());
        if (!day.hasAnything()) {
            day.setComplete(false); // nothing known, so it can't be complete
        }
        AppData.get().days().save(log);
    }
}
