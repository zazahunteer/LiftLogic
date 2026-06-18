package com.liftlogic.app.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;

import java.util.function.IntConsumer;

/**
 * "How hard was it?" from 1 to 10. One tap answers, a second tap on the same
 * number takes the answer back, and no answer is never saved as a number.
 */
public final class EffortScale {

    public static final int NO_ANSWER = -1;
    private static final int HIGHEST = 10;
    private static final int PER_ROW = 5;

    /** The question with its buttons, to put into a dialog. */
    public final LinearLayout view;
    private final MaterialButton[] buttons = new MaterialButton[HIGHEST + 1];
    private final TextView meaning;
    private int answer;
    private IntConsumer answered = value -> { };

    public EffortScale(Context context, int answer) {
        this.answer = answer;
        view = PageUi.column(context);
        int side = PageUi.dp(context, 24);
        view.setPadding(side, PageUi.dp(context, 12), side, 0);
        LinearLayout row = null;
        for (int value = 1; value <= HIGHEST; value++) {
            if ((value - 1) % PER_ROW == 0) {
                row = new LinearLayout(context);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                rowParams.topMargin = PageUi.dp(context, value == 1 ? 0 : 6);
                view.addView(row, rowParams);
            }
            MaterialButton button = button(context, value);
            buttons[value] = button;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                    context.getResources().getDimensionPixelSize(R.dimen.touch_target), 1);
            params.setMarginStart((value - 1) % PER_ROW == 0 ? 0 : PageUi.dp(context, 6));
            row.addView(button, params);
        }
        meaning = PageUi.text(context, "", R.style.Text_Secondary);
        meaning.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        view.addView(meaning);
        render();
    }

    private MaterialButton button(Context context, int value) {
        MaterialButton button = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setBackgroundTintList(context.getColorStateList(R.color.segment_bg));
        button.setTextColor(context.getColorStateList(R.color.segment_text));
        button.setStrokeColor(context.getColorStateList(R.color.chip_stroke));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinWidth(0);
        button.setPadding(0, 0, 0, 0);
        button.setTextAppearance(R.style.Text_Chip);
        button.setText(String.valueOf(value));
        button.setContentDescription(context.getString(R.string.effort_value, value, word(context, value)));
        button.setCheckable(true);
        button.setOnClickListener(tapped -> {
            answer = answer == value ? NO_ANSWER : value;
            render();
            answered.accept(answer);
        });
        return button;
    }

    /** Hears every tap, for a screen that saves the answer at once. */
    void onAnswer(IntConsumer listener) {
        answered = listener;
    }

    private void render() {
        for (int value = 1; value <= HIGHEST; value++) {
            buttons[value].setChecked(value == answer);
        }
        meaning.setText(answer == NO_ANSWER ? view.getContext().getString(R.string.effort_optional)
                : word(view.getContext(), answer));
    }

    /** 1 to 10, or {@link #NO_ANSWER}. */
    public int answer() {
        return answer;
    }

    private static String word(Context context, int value) {
        int[] words = {R.string.effort_1, R.string.effort_3, R.string.effort_5, R.string.effort_7, R.string.effort_9};
        return context.getString(value == HIGHEST ? R.string.effort_10 : words[(value - 1) / 2]);
    }

    /** "7 · Hard", or that there is no answer. */
    public static String label(Context context, Workout workout) {
        int value = workout.getSessionRpe();
        return value < 1 || value > HIGHEST ? context.getString(R.string.effort_not_rated)
                : context.getString(R.string.effort_value, value, word(context, value));
    }

    /** Asks about a finished workout and saves the answer when it changed. */
    public static void edit(BaseActivity activity, Workout workout, Runnable onSaved) {
        EffortScale scale = new EffortScale(activity, workout.getSessionRpe() >= 1 ? workout.getSessionRpe() : NO_ANSWER);
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.effort_question)
                .setView(scale.view)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    if (scale.answer() != workout.getSessionRpe()) {
                        workout.rate(scale.answer(), System.currentTimeMillis());
                        AppData.get().saveWorkout(workout);
                    }
                    onSaved.run();
                })
                .show();
    }
}
