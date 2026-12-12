package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.WarmUpLadder;
import com.liftlogic.app.core.model.BarbellExercise;
import com.liftlogic.app.core.model.SetDraft;
import com.liftlogic.app.core.model.SetEntry;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** The warm-up sets of one exercise, from light to heavy, with the plates of each. One tap logs the next one. */
final class WarmUpSheet {
    private WarmUpSheet() {
    }

    /** "Warm-up: 3 sets", or null when there is nothing to warm up for. */
    static String label(WorkoutActivity screen, WorkoutRow row) {
        int all = steps(screen, row).size();
        int done = WarmUpLadder.done(screen.workout(), row.exercise);
        if (done >= all) {
            return null;
        }
        return done == 0 ? Formats.count(screen, R.plurals.warm_up_sets, all)
                : screen.getString(R.string.warm_up_progress, done, all);
    }

    /** Empty after the first working set: from then on the muscle is warm. */
    private static List<WarmUpLadder.Step> steps(WorkoutActivity screen, WorkoutRow row) {
        if (!screen.workout().setsOf(row.exercise.getId()).isEmpty()) {
            return Collections.emptyList();
        }
        return WarmUpLadder.steps(row.exercise, row.target.getWeight(), row.target.getReps(), screen.gym(),
                WarmUpLadder.alreadyWarm(screen.workout(), row.exercise));
    }

    static void show(WorkoutActivity screen, WorkoutRow row) {
        List<WarmUpLadder.Step> steps = steps(screen, row);
        int next = WarmUpLadder.done(screen.workout(), row.exercise);
        if (next >= steps.size()) {
            return;
        }
        LinearLayout content = PageUi.column(screen);
        int margin = screen.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(margin, 0, margin, margin);
        content.addView(PageUi.text(screen, ExerciseWords.name(screen, row.exercise), R.style.Text_CardTitle));
        content.addView(PageUi.text(screen, screen.getString(R.string.warm_up_for,
                ProgressText.weight(screen, row.target.getWeight())), R.style.Text_Secondary));
        LinearLayout group = Rows.group(content);
        for (int i = 0; i < steps.size(); i++) {
            WarmUpLadder.Step step = steps.get(i);
            String plates = row.exercise instanceof BarbellExercise
                    ? PlateDialog.describe(screen, screen.gym(), step.weight) : null;
            Rows.add(group, 0, name(screen, step), plates, i > next ? null
                    : screen.getString(i < next ? R.string.warm_up_done : R.string.warm_up_next), null);
        }
        content.addView(PageUi.text(screen, screen.getString(R.string.set_note_warm_up), R.style.Text_Caption));
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        WarmUpLadder.Step step = steps.get(next);
        content.addView(PageUi.action(screen, screen.getString(R.string.warm_up_log, name(screen, step)), true, () -> {
            sheet[0].dismiss();
            if (screen.sets().add(row, UUID.randomUUID().toString(), SetEntry.TYPE_WARMUP, step.weight, step.reps,
                    SetDraft.NO_RIR)) {
                screen.setLogged(row, true);
            }
        }));
        sheet[0] = Sheets.show(screen, content, null);
    }

    private static String name(WorkoutActivity screen, WarmUpLadder.Step step) {
        String weight = screen.getString(R.string.rd_value_unit,
                Formats.weight(WeightUnits.display(step.weight)), WeightUnits.unit());
        return screen.getString(R.string.rd_weight_reps, weight, step.reps);
    }
}
