package com.liftlogic.app.ui;

import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.OpenSets;
import com.liftlogic.app.core.engine.WarmUpLadder;
import com.liftlogic.app.core.model.SetDraft;
import com.liftlogic.app.core.model.SetEntry;

import java.util.ArrayList;
import java.util.List;

/** What a set can say beyond weight and reps: its kind and the reps left. The voice starts here too. */
final class SetOptions {
    private static final int MAX_RIR = 10;
    /** Where the first tap on the reps left starts when the plan names no number. */
    private static final int USUAL_RIR = 2;

    private final WorkoutActivity screen;
    private final WorkoutRow row;
    /** Exactly one of the two is there. */
    private final SetEntry logged;
    private final SetDraft draft;
    private TextView note;
    private StepRow repsLeft;
    /** The answer of the user, kept while a kind that asks for none is chosen. */
    private int ownAnswer;

    private SetOptions(WorkoutActivity screen, WorkoutRow row, SetEntry logged, SetDraft draft) {
        this.screen = screen;
        this.row = row;
        this.logged = logged;
        this.draft = draft;
        ownAnswer = SetTypePicker.asksEffort(type()) ? rir() : SetDraft.NO_RIR;
    }

    /** The sheet behind the number of a set. */
    static void show(WorkoutActivity screen, WorkoutRow row, SetEntry logged, SetDraft draft, String title) {
        LinearLayout content = PageUi.column(screen);
        int margin = screen.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(margin, 0, margin, margin);
        TextView heading = PageUi.text(screen, title, R.style.Text_CardTitle);
        ViewCompat.setAccessibilityHeading(heading, true);
        content.addView(heading);
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        add(screen, row, logged, draft, content, () -> sheet[0].dismiss());
        sheet[0] = Sheets.show(screen, content, null);
    }

    /** @param close closes the sheet these rows are in */
    static void add(WorkoutActivity screen, WorkoutRow row, SetEntry logged, SetDraft draft, LinearLayout content,
            Runnable close) {
        SetOptions options = new SetOptions(screen, row, logged, draft);
        new SetTypePicker(content, options.type(), options::choose);
        options.note = PageUi.text(screen, "", R.style.Text_Secondary);
        content.addView(options.note);
        options.repsLeft = new StepRow(content, screen.getString(R.string.ux_rir),
                () -> options.rir() == SetDraft.NO_RIR ? screen.getString(R.string.no_value)
                        : String.valueOf(options.rir()), options::step)
                .hint(screen.getString(R.string.ux_reps_left_hint))
                .say(() -> options.rir() == SetDraft.NO_RIR ? screen.getString(R.string.set_rir_none)
                        : TargetText.repsLeft(screen, options.rir()));
        LinearLayout group = Rows.group(content);
        Rows.add(group, R.drawable.ic_mic, screen.getString(R.string.set_say), screen.getString(R.string.set_say_note),
                null, () -> {
                    close.run();
                    screen.voice().listen(logged != null ? logged.getId() : draft.getId());
                });
        if (logged != null) {
            Rows.add(group, R.drawable.ic_remove, screen.getString(R.string.set_delete), null, null, () -> {
                close.run();
                screen.takeBack(logged);
            });
        }
        options.explain();
    }

    private String type() {
        String type = logged != null ? logged.getType() : draft.getType();
        return type == null ? SetEntry.TYPE_WORK : type;
    }

    private int rir() {
        return logged == null ? draft.getRir() : logged.effortKnown() ? logged.getRir() : SetDraft.NO_RIR;
    }

    private void choose(String type) {
        // A set to failure has nothing left, and the effort of a warm-up says nothing.
        save(type, SetTypePicker.asksEffort(type) ? ownAnswer
                : SetEntry.TYPE_FAILURE.equals(type) ? 0 : SetDraft.NO_RIR);
        explain();
    }

    /** The first tap gives the usual answer, and one step below 0 takes the answer back. */
    private void step(int direction) {
        int usual = row.target.getRir() >= 0 ? row.target.getRir() : USUAL_RIR;
        ownAnswer = rir() == SetDraft.NO_RIR ? usual : Math.min(MAX_RIR, rir() + direction);
        save(type(), ownAnswer);
    }

    private void save(String type, int rir) {
        if (logged != null) {
            screen.sets().update(logged, type, logged.getWeight(), logged.getReps(), rir);
        } else {
            draft.setType(type);
            draft.setRir(rir);
            screen.openSets().save(row.exercise.getId());
        }
        screen.setsChanged();
    }

    private void explain() {
        String type = type();
        String text = null;
        if (SetEntry.TYPE_WARMUP.equals(type)) {
            text = ladder();
        } else if (SetEntry.TYPE_DROP.equals(type)) {
            text = screen.getString(R.string.set_note_drop);
        } else if (SetEntry.TYPE_FAILURE.equals(type)) {
            text = screen.getString(R.string.set_note_failure);
        }
        note.setText(text);
        note.setVisibility(text == null ? View.GONE : View.VISIBLE);
        repsLeft.view.setVisibility(SetTypePicker.asksEffort(type) ? View.VISIBLE : View.GONE);
        repsLeft.refresh();
    }

    /** The suggested warm-up on the way to the working weight. */
    private String ladder() {
        List<WarmUpLadder.Step> steps = OpenSets.warmUps(screen.workout(), row.exercise, row.target, screen.gym());
        if (steps.isEmpty()) {
            return screen.getString(R.string.set_note_warm_up);
        }
        List<String> words = new ArrayList<>();
        for (WarmUpLadder.Step step : steps) {
            words.add(screen.getString(R.string.set_ladder_step, Formats.weight(WeightUnits.display(step.weight)),
                    step.reps));
        }
        double working = OpenSets.workingWeight(screen.workout(), row.exercise, row.target);
        return screen.getString(R.string.set_note_ladder,
                Formats.weight(WeightUnits.display(working)) + " " + WeightUnits.unit(), TextUtils.join(", ", words));
    }
}
