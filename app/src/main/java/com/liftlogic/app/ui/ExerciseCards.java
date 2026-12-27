package com.liftlogic.app.ui;

import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.gson.Gson;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.OpenSets;
import com.liftlogic.app.core.engine.SlotReplacement;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.model.BarbellExercise;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetDraft;
import com.liftlogic.app.core.model.Workout;

import java.util.List;

/** What the buttons of the open exercise do, and the changes of the list of exercises. */
final class ExerciseCards {
    private final WorkoutActivity screen;
    private final ActivityResultLauncher<Intent> picker;
    private final ActivityResultLauncher<Intent> replacer;

    /** Created with the activity: it has to register for results before it starts. */
    ExerciseCards(WorkoutActivity screen) {
        this.screen = screen;
        picker = screen.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (WorkoutActivity.hasData(result)) {
                        add(result.getData().getStringExtra(ExerciseLibraryActivity.EXTRA_EXERCISE_ID));
                    }
                });
        replacer = screen.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (WorkoutActivity.hasData(result)) {
                        onReplaced(result.getData());
                    }
                });
    }

    /** "How to do it": a read-only sheet over the workout. It changes neither the sets nor the rest. */
    void showTechnique(WorkoutRow row) {
        TechniqueSheet.show(screen, row.exercise, () -> screen.startActivity(ExerciseDetailActivity.intent(screen,
                row.exercise.getId(), ExerciseDetailActivity.ENTRY_WORKOUT)));
    }

    /** The three dots: the choices of the next set, then those of the exercise. */
    void showMore(WorkoutRow row, View opener) {
        LinearLayout content = PageUi.column(screen);
        int margin = screen.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(margin, 0, margin, margin);
        TextView title = PageUi.text(screen, ExerciseWords.name(screen, row.exercise), R.style.Text_CardTitle);
        ViewCompat.setAccessibilityHeading(title, true);
        content.addView(title);
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        Runnable close = () -> sheet[0].dismiss();
        addActions(Rows.group(content), row, close);
        SetTable table = screen.table();
        SetDraft next = table == null ? null : table.next();
        if (next != null) {
            table.commit(true);
            Rows.section(content, screen.getString(R.string.next_set));
            SetOptions.add(screen, row, null, next, content, close);
        }
        sheet[0] = Sheets.show(screen, content, opener);
    }

    private void addActions(LinearLayout group, WorkoutRow row, Runnable close) {
        String id = row.exercise.getId();
        boolean closed = SlotReplacement.isClosed(screen.workout(), id);
        if (!closed) {
            add(group, R.drawable.ic_swap, R.string.gx_replace, close, () -> replace(row));
        }
        add(group, R.drawable.ic_edit, ExerciseNote.action(row.exercise), close,
                () -> ExerciseNote.editOnCard(screen, row.exercise));
        if (row.exercise instanceof BarbellExercise) {
            add(group, R.drawable.ic_plates, R.string.plates, close, () -> PlateDialog.show(screen, screen.gym(),
                    OpenSets.workingWeight(screen.workout(), row.exercise, row.target)));
        }
        List<PlannedExercise> lines = Supersets.linesOf(screen.workout());
        int line = Supersets.indexOf(lines, id);
        if (Supersets.canLink(lines, line)) {
            add(group, R.drawable.ic_link, R.string.superset_link, close, () -> {
                Supersets.link(screen.workout(), id);
                screen.rebuild();
            });
        }
        if (line >= 0 && lines.get(line).getSupersetGroup() > 0) {
            add(group, R.drawable.ic_link, R.string.superset_unlink, close, () -> {
                Supersets.unlink(screen.workout(), id);
                screen.rebuild();
            });
        }
        add(group, R.drawable.ic_close, R.string.ux_exercise_exclusions, close,
                () -> screen.startActivity(Places.of(screen, "exclusions")));
        add(group, R.drawable.ic_remove, R.string.gx_remove_from_workout, close, () -> {
            if (!screen.workout().allSetsOf(id).isEmpty()) {
                screen.showMessage(R.string.gx_cant_remove_logged);
            } else {
                removeWithUndo(row, R.string.gx_exercise_removed);
            }
        });
    }

    private void add(LinearLayout group, int icon, int label, Runnable close, Runnable run) {
        Rows.add(group, icon, screen.getString(label), null, null, () -> {
            close.run();
            run.run();
        });
    }

    /** Opens the library to add an exercise. */
    void pick() {
        picker.launch(ExerciseLibraryActivity.pick(screen));
    }

    private void add(String exerciseId) {
        if (exerciseId == null) {
            return;
        }
        if (screen.workout().getExerciseOrder().contains(exerciseId)) {
            screen.showMessage(R.string.exercise_already);
        } else {
            screen.workout().getExerciseOrder().add(exerciseId);
            screen.rebuild();
            screen.open(screen.rowOf(exerciseId));
        }
    }

    /** A few similar exercises first, the whole library behind them. */
    void replace(WorkoutRow row) {
        QuickReplaceSheet.show(screen, row, this::undoReplace,
                () -> replacer.launch(ReplaceExerciseActivity.forWorkout(screen, row.exercise.getId())));
    }

    /** The replacement screen changed the session; show it and offer a truthful Undo. */
    private void onReplaced(Intent data) {
        screen.takeFreshCopy();
        screen.rebuild();
        if (data.getBooleanExtra(ReplaceExerciseActivity.RESULT_PROGRAM, false)) {
            // A program change was confirmed explicitly; it is not undone from a snackbar.
            screen.showFeedback(Feedback.Kind.REPLACED, screen.getString(R.string.gx_replaced_both), 0, null);
            return;
        }
        String newId = data.getStringExtra(ReplaceExerciseActivity.RESULT_NEW);
        screen.open(screen.rowOf(newId));
        String originalJson = data.getStringExtra(ReplaceExerciseActivity.RESULT_ORIGINAL);
        screen.showFeedback(Feedback.Kind.REPLACED, screen.getString(R.string.gx_replaced_workout), R.string.gx_undo,
                () -> undoReplace(newId, originalJson));
    }

    private void undoReplace(String newId, String originalJson) {
        PlannedExercise original = originalJson == null ? null
                : new Gson().fromJson(originalJson, PlannedExercise.class);
        if (SlotReplacement.undoInWorkout(screen.workout(), newId, original)) {
            screen.rebuild();
            screen.open(original == null ? null : screen.rowOf(original.getExerciseId()));
        } else {
            screen.showMessage(R.string.gx_undo_unavailable);
        }
    }

    /** Leaves out an exercise that loads a painful place. */
    void skip(WorkoutRow row) {
        removeWithUndo(row, R.string.exercise_skipped);
    }

    /** Takes an exercise without sets out of the workout. Undo puts it back where it was. */
    private void removeWithUndo(WorkoutRow row, int message) {
        String id = row.exercise.getId();
        int index = screen.workout().getExerciseOrder().indexOf(id);
        if (index < 0 || !screen.workout().allSetsOf(id).isEmpty()) {
            return;
        }
        remove(row);
        screen.showFeedback(Feedback.Kind.SAVED, screen.getString(message), R.string.gx_undo, () -> {
            Workout workout = screen.workout();
            if (!workout.getExerciseOrder().contains(id)) {
                workout.getExerciseOrder().add(Math.min(index, workout.getExerciseOrder().size()), id);
                workout.getReasons().put(id, row.target.getReason().name());
                screen.rebuild();
                screen.open(screen.rowOf(id));
            }
        });
    }

    private void remove(WorkoutRow row) {
        screen.workout().getExerciseOrder().remove(row.exercise.getId());
        screen.workout().getReasons().remove(row.exercise.getId());
        screen.rebuild();
    }
}
