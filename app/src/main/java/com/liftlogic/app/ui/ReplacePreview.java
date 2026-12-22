package com.liftlogic.app.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ExerciseFit;
import com.liftlogic.app.core.model.Exercise;

import java.util.List;

/**
 * One possible replacement: how it looks, why it fits and what changes. The buttons are always in sight,
 * and each says what it changes: only this workout, or the plan.
 */
final class ReplacePreview {
    private final ReplaceExerciseActivity screen;
    private final ReplaceSlot slot;
    private final Exercise candidate;
    private final TextView error;
    private final LinearLayout bar;
    private BottomSheetDialog sheet;
    private boolean applying;

    private ReplacePreview(ReplaceExerciseActivity screen, ReplaceSlot slot, Exercise candidate) {
        this.screen = screen;
        this.slot = slot;
        this.candidate = candidate;
        error = PageUi.text(screen, "", R.style.Text_Body);
        error.setTextColor(screen.getColor(R.color.danger));
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        error.setVisibility(View.GONE);
        bar = PageUi.column(screen);
    }

    /** @param rating how well it fits, or null for an exercise the catalog knows nothing about */
    static void show(ReplaceExerciseActivity screen, ReplaceSlot slot, Exercise candidate, ExerciseFit.Candidate rating) {
        new ReplacePreview(screen, slot, candidate).open(rating);
    }

    private void open(ExerciseFit.Candidate rating) {
        int margin = screen.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        LinearLayout content = PageUi.column(screen);
        content.setPadding(margin, 0, margin, margin);
        TextView title = PageUi.text(screen, ExerciseWords.title(screen, candidate), R.style.Text_Feature);
        ViewCompat.setAccessibilityHeading(title, true);
        content.addView(title);
        content.addView(PageUi.text(screen, ExerciseRows.meta(screen, candidate), R.style.Text_Secondary));
        ExerciseContent.addStage(content, candidate, true);
        if (rating != null) {
            addNotes(content, screen.getString(R.string.gx_why) + " · " + ExerciseRows.label(screen, rating.label),
                    rating.reasons);
            addNotes(content, screen.getString(R.string.gx_what_changes), rating.differences);
        }
        if (slot.current().isWeighted() || candidate.isWeighted()) {
            content.addView(PageUi.text(screen, screen.getString(R.string.gx_no_load_transfer), R.style.Text_Secondary));
        }
        ExerciseContent.addSteps(content, candidate);
        ExerciseContent.addMuscles(content, candidate);
        addButtons(margin);
        sheet = Sheets.showWithButtons(screen, content, bar);
    }

    private void addNotes(LinearLayout content, String title, List<ExerciseFit.Note> notes) {
        if (!notes.isEmpty()) {
            Rows.section(content, title);
        }
        for (ExerciseFit.Note note : notes) {
            content.addView(PageUi.text(screen, Labels.of(screen, note), R.style.Text_Body));
        }
    }

    private void addButtons(int margin) {
        Context context = screen;
        bar.setPadding(margin, PageUi.dp(context, 8), margin, PageUi.dp(context, 12));
        bar.addView(error);
        if (slot.isForPlan()) {
            bar.addView(PageUi.action(context, context.getString(R.string.gx_confirm_replace), true, () -> apply(false)));
            return;
        }
        bar.addView(PageUi.action(context, context.getString(R.string.replace_this_workout), true, () -> apply(false)));
        if (slot.isInPlan()) {
            bar.addView(PageUi.action(context, context.getString(R.string.replace_plan_too), false, this::askForPlan));
        }
    }

    /** The plan is changed for all weeks from inside a workout, where nobody sees it, so this is asked once. */
    private void askForPlan() {
        new MaterialAlertDialogBuilder(screen).setTitle(R.string.gx_confirm_program_title)
                .setMessage(screen.getString(R.string.gx_confirm_program_body, ExerciseWords.name(screen, candidate),
                        ExerciseWords.name(screen, slot.current()), slot.planDayName()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.gx_confirm_replace, (dialog, which) -> apply(true))
                .show();
    }

    /** Applies once. A repeated tap changes nothing. */
    private void apply(boolean planToo) {
        if (applying) {
            return;
        }
        applying = true;
        String problem = slot.isForPlan() ? slot.replaceInPlan(candidate) : slot.replaceInWorkout(candidate, planToo);
        if (problem == null) {
            sheet.dismiss();
            screen.finish();
            return;
        }
        applying = false;
        error.setText(problem);
        error.setVisibility(View.VISIBLE);
    }
}
