package com.liftlogic.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.liftlogic.app.R;

/** The two kinds of questions of the check-in. Both can stay without an answer. */
final class CheckInQuestions {
    private CheckInQuestions() {
    }

    /** A 1-5 question: both ends named, nothing selected until touched, tap again to clear. */
    static MaterialButtonToggleGroup scale(Context context, LinearLayout content, int question, int name, int low, int high,
            int answer) {
        TextView label = PageUi.text(context, context.getString(question), R.style.Text_Title);
        content.addView(label);
        MaterialButtonToggleGroup group = new MaterialButtonToggleGroup(context);
        group.setSingleSelection(true);
        group.setSelectionRequired(false);
        String[] words = {context.getString(R.string.gx_scale_word_1), context.getString(R.string.gx_scale_word_2),
                context.getString(R.string.gx_scale_word_3), context.getString(R.string.gx_scale_word_4),
                context.getString(R.string.gx_scale_word_5)};
        for (int value = 1; value <= 5; value++) {
            MaterialButton option = segment(context);
            option.setId(View.generateViewId());
            option.setText(String.valueOf(value));
            option.setTag(value);
            option.setContentDescription(
                    context.getString(R.string.gx_scale_button, context.getString(name), value) + ", " + words[value - 1]);
            group.addView(option,
                    new LinearLayout.LayoutParams(0, context.getResources().getDimensionPixelSize(R.dimen.touch_target), 1));
            if (value == answer) {
                group.check(option.getId());
            }
        }
        content.addView(group, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout ends = new LinearLayout(context);
        TextView left = PageUi.text(context, context.getString(low), R.style.Text_Caption);
        TextView right = PageUi.text(context, context.getString(high), R.style.Text_Caption);
        right.setGravity(Gravity.END);
        ends.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        ends.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(ends);
        return group;
    }

    static int answer(MaterialButtonToggleGroup group) {
        int id = group.getCheckedButtonId();
        if (id == View.NO_ID) {
            return 0;
        }
        Object tag = group.findViewById(id).getTag();
        return tag instanceof Integer ? (Integer) tag : 0;
    }

    /** Yes / No; neither selected means Not answered. */
    static MaterialButtonToggleGroup yesNo(Context context, LinearLayout content, int question, Boolean current) {
        content.addView(PageUi.text(context, context.getString(question), R.style.Text_Body));
        MaterialButtonToggleGroup group = new MaterialButtonToggleGroup(context);
        group.setSingleSelection(true);
        group.setSelectionRequired(false);
        String[] labels = {context.getString(R.string.gx_answer_yes), context.getString(R.string.gx_answer_no)};
        for (int i = 0; i < 2; i++) {
            MaterialButton option = segment(context);
            option.setId(View.generateViewId());
            option.setText(labels[i]);
            option.setTag(i == 0);
            group.addView(option,
                    new LinearLayout.LayoutParams(0, context.getResources().getDimensionPixelSize(R.dimen.touch_target), 1));
            if (current != null && current == (i == 0)) {
                group.check(option.getId());
            }
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = PageUi.dp(context, 8);
        content.addView(group, params);
        return group;
    }

    /** True, false or null (not answered). */
    static Boolean yesNoAnswer(MaterialButtonToggleGroup group) {
        int id = group.getCheckedButtonId();
        return id == View.NO_ID ? null : (Boolean) group.findViewById(id).getTag();
    }

    private static MaterialButton segment(Context context) {
        MaterialButton option =
                new MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        option.setBackgroundTintList(context.getColorStateList(R.color.segment_bg));
        option.setTextColor(context.getColorStateList(R.color.segment_text));
        option.setStrokeColor(context.getColorStateList(R.color.chip_stroke));
        option.setStrokeWidth(PageUi.dp(context, 1));
        option.setRippleColor(ColorStateList.valueOf(context.getColor(R.color.ripple)));
        option.setInsetTop(0);
        option.setInsetBottom(0);
        option.setMinWidth(0);
        option.setPadding(0, 0, 0, 0);
        option.setTextAppearance(R.style.Text_Chip);
        return option;
    }
}
