package com.liftlogic.app.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;

/**
 * The quick technique sheet of the workout: the exact variant, its stage, the cues and a
 * compact Primary / Secondary summary. Longer information lives in Exercise details.
 * <p>
 * Opening it is read-only: it never logs a set, changes the load or the exercise, touches
 * the rest clock or ends the session. It is a sheet over the workout, so the screen behind
 * keeps its scroll position, the open set inputs and the running timer.
 */
public final class TechniqueSheet {

    private TechniqueSheet() {
    }

    /** Opens the sheet once; a second tap while it is open does nothing. */
    public static void show(BaseActivity activity, Exercise exercise, Runnable openDetails) {
        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        LinearLayout content = PageUi.column(activity);
        int margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(margin, PageUi.dp(activity, 4), margin, PageUi.dp(activity, 24));

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(activity);
        title.setTextAppearance(R.style.Text_Feature);
        PageUi.fitLineHeight(title);
        title.setText(ExerciseWords.title(activity, exercise));
        ViewCompat.setAccessibilityHeading(title, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton close = new ImageButton(activity);
        close.setImageResource(R.drawable.ic_close);
        close.setColorFilter(activity.getColor(R.color.text_secondary));
        close.setBackgroundResource(R.drawable.bg_circle_surface);
        close.setContentDescription(activity.getString(R.string.gx_close));
        int touch = activity.getResources().getDimensionPixelSize(R.dimen.touch_target);
        header.addView(close, new LinearLayout.LayoutParams(touch, touch));
        content.addView(header);

        addSubtitle(content, exercise);

        ExerciseContent.addStage(content, exercise, true);
        ExerciseContent.addSteps(content, exercise);
        ExerciseContent.addMuscles(content, exercise);

        if (openDetails != null) {
            View details = PageUi.action(activity, activity.getString(R.string.gx_details), false, () -> {
                sheet.dismiss();
                openDetails.run();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = PageUi.dp(activity, 16);
            content.addView(details, params);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        Sheets.fill(sheet, scroll);
        SystemBars.padBottom(scroll);
        sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        sheet.getBehavior().setSkipCollapsed(true);
        close.setOnClickListener(view -> sheet.dismiss());
        sheet.show();
    }

    private static void addSubtitle(LinearLayout content, Exercise exercise) {
        ExerciseNote.addTo(content, exercise);
        Context context = content.getContext();
        TextView subtitle = PageUi.text(context, context.getString(R.string.gx_technique), R.style.Text_Secondary);
        subtitle.setPadding(0, 0, 0, PageUi.dp(context, 12));
        content.addView(subtitle);
    }
}
