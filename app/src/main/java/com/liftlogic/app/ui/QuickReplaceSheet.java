package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.gson.Gson;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PainGuide;
import com.liftlogic.app.core.engine.QuickReplacement;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;

import java.util.HashSet;
import java.util.Set;

/** The machine is busy: a similar exercise in one tap, this one later, or the whole library. */
final class QuickReplaceSheet {
    private static final int SHOWN = 4;

    /** Takes a replacement back: the new exercise and the target of the old one. */
    interface Undo {
        void run(String newId, String originalJson);
    }

    private QuickReplaceSheet() {
    }

    static void show(WorkoutActivity screen, WorkoutRow row, Undo undo, Runnable library) {
        LinearLayout content = PageUi.column(screen);
        int pad = screen.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        Rows.section(content, screen.getString(R.string.swap_title, ExerciseWords.name(screen, row.exercise)));
        content.addView(PageUi.text(screen, screen.getString(R.string.swap_text), R.style.Text_Secondary));
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        Workout workout = screen.workout();
        LinearLayout similar = Rows.newGroup(screen);
        for (QuickReplacement.Option option : SessionSetup.replacements(workout)
                .options(workout, row.exercise, blocked(workout, row.exercise), SHOWN)) {
            ExerciseRows.add(similar, option.exercise, TargetText.target(screen, option.exercise, option.target),
                    screen.getString(hint(option)), R.drawable.ic_chevron_right, () -> {
                        sheet[0].dismiss();
                        replace(screen, row.exercise, option.exercise, undo);
                    });
        }
        if (similar.getChildCount() > 0) {
            content.addView(similar);
        }
        LinearLayout other = Rows.nextGroup(content);
        String id = row.exercise.getId();
        int place = workout.getExerciseOrder().indexOf(id);
        if (place >= 0 && place < workout.getExerciseOrder().size() - 1) {
            Rows.add(other, 0, screen.getString(R.string.swap_later), screen.getString(R.string.swap_later_text), null,
                    () -> {
                        sheet[0].dismiss();
                        later(screen, row.exercise);
                    });
        }
        Rows.add(other, 0, screen.getString(R.string.swap_all), null, null, () -> {
            sheet[0].dismiss();
            library.run();
        });
        sheet[0] = Sheets.show(screen, content, null);
    }

    private static int hint(QuickReplacement.Option option) {
        if (option.target.getReason() == Prescription.Reason.SIMILAR_START) {
            return R.string.swap_careful;
        }
        if (option.target.getReason() != Prescription.Reason.FIRST_TIME && option.target.getWeight() > 0) {
            return R.string.swap_known;
        }
        return option.exercise.isWeighted() ? R.string.swap_unknown : R.string.swap_body_weight;
    }

    /** Excluded exercises, those of this workout, and what loads a place that hurts today. */
    private static Set<String> blocked(Workout workout, Exercise current) {
        Set<String> blocked = new HashSet<>(AppData.get().getProfile().getExcludedExercises());
        blocked.addAll(workout.getExerciseOrder());
        for (Exercise exercise : ExerciseCatalog.all()) {
            if (!PainGuide.loaded(exercise, AppData.get().getReadiness().painAreas).isEmpty()) {
                blocked.add(exercise.getId());
            }
        }
        blocked.remove(current.getId());
        return blocked;
    }

    private static void replace(WorkoutActivity screen, Exercise current, Exercise replacement, Undo undo) {
        Workout workout = screen.workout();
        PlannedExercise original = workout.getPrescriptions().get(current.getId());
        String json = original == null ? null : new Gson().toJson(original);
        if (!SessionSetup.replacements(workout).apply(workout, current, replacement).changed()) {
            screen.showMessage(R.string.gx_slot_changed);
            return;
        }
        screen.rebuild();
        screen.open(screen.rowOf(replacement.getId()));
        screen.showFeedback(Feedback.Kind.REPLACED, screen.getString(R.string.gx_replaced_workout), R.string.gx_undo,
                () -> undo.run(replacement.getId(), json));
    }

    private static void later(WorkoutActivity screen, Exercise exercise) {
        Workout workout = screen.workout();
        QuickReplacement.doLater(workout, exercise.getId());
        screen.rebuild();
        String next = Supersets.current(workout);
        screen.open(next == null ? null : screen.rowOf(next));
        screen.showMessage(screen.getString(R.string.swap_moved, ExerciseWords.name(screen, exercise)));
    }
}
