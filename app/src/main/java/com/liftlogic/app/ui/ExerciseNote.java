package com.liftlogic.app.ui;

import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ExerciseNotes;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.data.NoteStore;

/**
 * The user's own note on an exercise: where it is shown and the one dialog that changes it. The user may
 * write in another language than the app, so the first letter decides the direction of the text.
 */
final class ExerciseNote {
    private static final int LINES = 6;

    private ExerciseNote() {
    }

    /** The line on the open card. Without a note nothing is there. */
    static void bind(BaseActivity activity, TextView line, Exercise exercise) {
        String note = NoteStore.of(exercise.getId());
        line.setTag(exercise.getId());
        show(line, note);
        Spoken.clickLabel(line, R.string.note_edit);
        line.setOnClickListener(view -> edit(activity, exercise, () -> redraw(activity, line, exercise)));
    }

    /** The card may hold another exercise by now: then the line is not ours any more. */
    private static void redraw(BaseActivity activity, TextView line, Exercise exercise) {
        if (line != null && exercise.getId().equals(line.getTag())) {
            bind(activity, line, exercise);
        }
    }

    /** The user is back in the workout. The note may have been changed on the page of the exercise. */
    static void refresh(BaseActivity activity) {
        TextView line = activity.findViewById(R.id.exerciseNote);
        Exercise exercise = line == null ? null : ExerciseCatalog.byId((String) line.getTag());
        if (exercise != null) {
            bind(activity, line, exercise);
        }
    }

    /** The name of the action in the menu of the open card. */
    @StringRes
    static int action(Exercise exercise) {
        return NoteStore.of(exercise.getId()) == null ? R.string.note_add : R.string.note_mine;
    }

    static void editOnCard(BaseActivity activity, Exercise exercise) {
        TextView line = activity.findViewById(R.id.exerciseNote);
        edit(activity, exercise, () -> redraw(activity, line, exercise));
    }

    /** Only to read, under the name in the technique sheet. */
    static void addTo(ViewGroup parent, Exercise exercise) {
        String note = NoteStore.of(exercise.getId());
        if (note != null) {
            TextView line = PageUi.text(parent.getContext(), "", R.style.Text_Body);
            show(line, note);
            parent.addView(line);
        }
    }

    /** The section of the exercise page. */
    static void addSection(BaseActivity activity, ViewGroup parent, Exercise exercise) {
        Rows.section(parent, activity.getString(R.string.note_mine));
        fill(activity, Rows.group(parent), exercise);
    }

    private static void fill(BaseActivity activity, LinearLayout group, Exercise exercise) {
        String note = NoteStore.of(exercise.getId());
        group.removeAllViews();
        View row = Rows.add(group, R.drawable.ic_edit, note == null ? activity.getString(R.string.note_add) : note,
                null, null, () -> edit(activity, exercise, () -> fill(activity, group, exercise)));
        TextView title = row.findViewById(R.id.rowTitle);
        title.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        if (note != null) {
            Spoken.clickLabel(row, R.string.note_edit);
        }
    }

    private static void show(TextView line, String note) {
        line.setVisibility(note == null ? View.GONE : View.VISIBLE);
        line.setText(note);
        line.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        line.setContentDescription(note == null ? null : line.getContext().getString(R.string.note_spoken, note));
    }

    private static void edit(BaseActivity activity, Exercise exercise, Runnable changed) {
        View view = activity.getLayoutInflater().inflate(R.layout.dialog_text_input, null);
        TextInputLayout layout = view.findViewById(R.id.inputLayout);
        layout.setHint(activity.getString(R.string.note_mine));
        layout.setCounterEnabled(true);
        layout.setCounterMaxLength(ExerciseNotes.LONGEST);
        TextInputEditText input = view.findViewById(R.id.input);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(LINES);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ExerciseNotes.LONGEST)});
        input.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        String note = NoteStore.of(exercise.getId());
        input.setText(note);
        input.setSelection(input.length());
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity).setTitle(ExerciseWords.name(activity, exercise))
                .setView(view).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (shown, which) ->
                        save(activity, exercise, String.valueOf(input.getText()), changed)).create();
        dialog.show();
        Sheets.type(dialog, input);
    }

    private static void save(BaseActivity activity, Exercise exercise, String text, Runnable changed) {
        String id = exercise.getId();
        String before = NoteStore.of(id);
        Runnable rejected = () -> {
            changed.run();
            activity.showMessage(R.string.note_not_saved);
        };
        NoteStore.save(id, text, rejected);
        changed.run();
        if (before != null && NoteStore.of(id) == null) {
            Feedback.undo(activity, activity.getString(R.string.note_deleted), () -> {
                NoteStore.save(id, before, rejected);
                changed.run();
            });
        }
    }
}
