package com.liftlogic.app.ui;

import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.OpenSets;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.SetDraft;
import com.liftlogic.app.core.model.SetEntry;

import java.util.function.Consumer;

/** One row of the set table: a logged set, or one that waits for its tick. */
final class SetLine {
    private static final int MAX_REPS = 1000;
    private static final double MAX_WEIGHT = 2000;
    private static final double SMALLEST_STEP = 0.5;
    /** How much of the row a number takes while it is open, next to 1 for the other one. */
    private static final float OPEN_SHARE = 2.2f;

    /** Exactly one of the two is there. */
    final SetEntry logged;
    final SetDraft draft;
    final int number;

    private final WorkoutActivity screen;
    private final WorkoutRow row;
    private final View view;
    private final TextView note;
    private final NumberCell weight;
    private final NumberCell reps;
    /** The new numbers of a logged set until they are saved. */
    private Double newWeight;
    private Integer newReps;
    private boolean wrong;
    private Runnable typingDone = this::closeNumbers;

    SetLine(WorkoutActivity screen, WorkoutRow row, View view, SetEntry logged, SetDraft draft, int number) {
        this.screen = screen;
        this.row = row;
        this.view = view;
        this.logged = logged;
        this.draft = draft;
        this.number = number;
        note = view.findViewById(R.id.setNote);
        weight = new NumberCell(view.findViewById(R.id.weightCell), screen.getString(R.string.set_weight_name),
                () -> kilograms() > 0 ? Formats.weight(WeightUnits.display(kilograms())) : "", this::stepWeight,
                this::typedWeight);
        reps = new NumberCell(view.findViewById(R.id.repsCell), screen.getString(R.string.set_reps_label),
                () -> String.valueOf(count()), this::stepReps, this::typedReps);
        boolean weighted = row.exercise.isWeighted();
        weight.setHidden(!weighted);
        weight.hint(WeightUnits.unit());
        weight.keyboard(false, EditorInfo.IME_ACTION_NEXT, () -> {
            weight.close();
            open(reps, weight);
            reps.type();
        });
        reps.keyboard(true, EditorInfo.IME_ACTION_DONE, () -> {
            reps.hideKeyboard();
            typingDone.run();
        });
        weight.setQuiet(logged != null);
        reps.setQuiet(logged != null);
        weight.weight(1);
        reps.weight(1);
        showNumber();
    }

    void setNext(boolean next) {
        weight.setNext(next);
        reps.setNext(next);
    }

    private void showNumber() {
        TextView badge = view.findViewById(R.id.setNumber);
        String kind = kind();
        boolean counted = logged != null ? logged.fillsPlan() : draft.fillsPlan();
        badge.setText(counted ? String.valueOf(number) : screen.getString(SetEntry.TYPE_DROP.equals(kind)
                ? R.string.set_badge_drop : R.string.set_badge_warm_up));
        badge.setContentDescription(screen.getString(R.string.set_more_of, title()));
    }

    /** "Set 2", or the name of a set without a number. */
    String title() {
        boolean counted = logged != null ? logged.fillsPlan() : draft.fillsPlan();
        return counted ? screen.getString(R.string.rd_set_number, number) : SetTypePicker.name(screen, kind());
    }

    String kind() {
        return logged != null ? logged.getType() : draft.getType();
    }

    double kilograms() {
        if (logged != null) {
            return newWeight != null ? newWeight : logged.getWeight();
        }
        return OpenSets.weight(draft, screen.workout(), row.exercise, row.target, screen.gym());
    }

    int count() {
        if (logged != null) {
            return newReps != null ? newReps : logged.getReps();
        }
        return OpenSets.reps(draft, screen.workout(), row.exercise, row.target, screen.gym());
    }

    private void setKilograms(Double value) {
        if (logged != null) {
            newWeight = value;
        } else {
            draft.setWeight(value);
            screen.openSets().save(row.exercise.getId());
        }
        clearError();
    }

    private void setCount(Integer value) {
        if (logged != null) {
            newReps = value;
        } else {
            draft.setReps(value);
            screen.openSets().save(row.exercise.getId());
        }
        clearError();
    }

    private void stepWeight(int direction) {
        double step = WeightUnits.display(Math.max(SMALLEST_STEP, row.exercise.weightStep(screen.gym())));
        double now = WeightUnits.display(kilograms());
        double next = Math.max(0, Math.min(WeightUnits.display(MAX_WEIGHT), now + direction * step));
        if (now <= 0 && direction > 0) {
            // The first step for a barbell is the empty bar.
            next = Math.max(step, WeightUnits.display(row.exercise.roundDown(0, screen.gym())));
        }
        setKilograms(WeightUnits.kg(next));
    }

    private void stepReps(int direction) {
        setCount(Math.max(1, Math.min(MAX_REPS, count() + direction)));
    }

    private void typedWeight(String text) {
        double number = Formats.number(text, Double.NaN);
        double kilograms = WeightUnits.fromInput(number, kilograms());
        if (text.trim().isEmpty()) {
            setKilograms(null);
        } else if (Double.isFinite(kilograms) && kilograms >= 0 && kilograms <= MAX_WEIGHT) {
            // The same number again is no choice: the row goes on following the last set.
            if (kilograms != kilograms()) {
                setKilograms(kilograms);
            }
        } else {
            error(R.string.error_weight);
        }
    }

    private void typedReps(String text) {
        double number = Formats.number(text, Double.NaN);
        if (text.trim().isEmpty()) {
            setCount(null);
        } else if (number == Math.rint(number) && number >= 1 && number <= MAX_REPS) {
            if ((int) number != count()) {
                setCount((int) number);
            }
        } else {
            error(R.string.error_reps);
        }
    }

    /** Fills in what the voice said. The tick is still the user's. */
    void fill(Double kilograms, Integer repetitions) {
        if (kilograms != null) {
            setKilograms(kilograms);
        }
        if (repetitions != null) {
            setCount(repetitions);
        }
        weight.refresh();
        reps.refresh();
    }

    /** True when a logged set has a number that is not saved yet. */
    boolean isChanged() {
        return logged != null && (newWeight != null && newWeight != logged.getWeight()
                || newReps != null && newReps != logged.getReps());
    }

    void saved() {
        newWeight = null;
        newReps = null;
    }

    /**
     * @param opened called before a number opens, to close the one that is open
     * @param done   called after "Done" on the keyboard, to close and save
     */
    void onNumbers(Consumer<SetLine> opened, Runnable done) {
        typingDone = done;
        weight.onTap(() -> tapped(weight, reps, opened));
        reps.onTap(() -> tapped(reps, weight, opened));
    }

    private void tapped(NumberCell cell, NumberCell other, Consumer<SetLine> opened) {
        if (cell.isOpen()) {
            cell.type();
            return;
        }
        // While the keyboard is open the next number is typed too, so no key goes nowhere.
        // An unknown number has nothing to add to or take from: it is typed at once.
        boolean typing = cell.keyboardShown() || cell.isEmpty();
        opened.accept(this);
        other.close();
        open(cell, other);
        if (typing) {
            cell.type();
        }
    }

    private void open(NumberCell cell, NumberCell other) {
        cell.setHidden(false);
        cell.weight(OPEN_SHARE);
        other.weight(1);
        other.setHidden(Rows.isCompact(screen) || other == weight && !row.exercise.isWeighted());
        cell.open();
    }

    boolean isOpen() {
        return weight.isOpen() || reps.isOpen();
    }

    void finishTyping() {
        weight.finishTyping();
        reps.finishTyping();
    }

    /** A logged set needs no keyboard: it would cover the next one. */
    void hideKeyboard() {
        weight.hideKeyboard();
    }

    void closeNumbers() {
        weight.close();
        reps.close();
        weight.weight(1);
        reps.weight(1);
        weight.setHidden(!row.exercise.isWeighted());
        reps.setHidden(false);
    }

    /** The tick can not take an unknown weight: the field opens and says what it needs. */
    void askWeight() {
        open(weight, reps);
        weight.type();
        error(row.exercise.getEquipment() == Equipment.BARBELL ? R.string.error_weight_bar : R.string.error_weight);
    }

    void showNote(CharSequence text, boolean accent) {
        note.setText(text);
        note.setTextColor(screen.getColor(accent ? R.color.text : R.color.text_muted));
        note.setVisibility(text == null || text.length() == 0 ? View.GONE : View.VISIBLE);
    }

    void error(int text) {
        wrong = true;
        note.setText(text);
        note.setTextColor(screen.getColor(R.color.danger));
        note.setVisibility(View.VISIBLE);
    }

    private void clearError() {
        if (wrong) {
            wrong = false;
            showNote(null, false);
        }
    }
}
