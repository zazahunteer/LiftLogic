package com.liftlogic.app.ui;

import android.content.res.ColorStateList;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.OpenSets;
import com.liftlogic.app.core.engine.SetCheck;
import com.liftlogic.app.core.engine.SlotReplacement;
import com.liftlogic.app.core.model.SetDraft;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.data.AppData;

import java.util.ArrayList;
import java.util.List;

/** The sets of the open exercise as a table. One tap on a tick logs the set, a second one takes it back. */
final class SetTable {
    /** A second tap this fast belongs to the first one and must not remove the set again. */
    private static final int DOUBLE_TAP_MILLIS = 700;
    /** The quick answers for the reps left. The rest of the scale is under the number of the set. */
    private static final int QUICK_REPS_LEFT = 4;

    private final WorkoutActivity screen;
    private final WorkoutRow row;
    private final LinearLayout holder;
    private final List<SetDraft> open;
    private final List<SetLine> lines = new ArrayList<>();
    private static long loggedAt;

    SetTable(WorkoutActivity screen, WorkoutRow row, LinearLayout holder) {
        this.screen = screen;
        this.row = row;
        this.holder = holder;
        open = screen.openSets().of(row.exercise.getId());
        draw();
    }

    /** How many sets of the plan are left. A replaced exercise takes no more. */
    private int remaining() {
        return isClosed() ? 0
                : Math.max(0, row.target.getSets() - screen.workout().plannedSetsDone(row.exercise.getId()));
    }

    private boolean isClosed() {
        return SlotReplacement.isClosed(screen.workout(), row.exercise.getId());
    }

    /** The rows are filled again and not made again, so TalkBack stays on the tick that was pressed. */
    void draw() {
        if (isClosed()) {
            open.clear();
        }
        // A set that was stored just before the app was closed still has its open row.
        for (SetEntry set : screen.workout().getSets()) {
            open.removeIf(draft -> draft.getId().equals(set.getId()));
        }
        OpenSets.fit(open, remaining());
        lines.clear();
        int place = 0;
        int number = 1;
        for (SetEntry set : screen.workout().allSetsOf(row.exercise.getId())) {
            lines.add(bind(place++, set, null, number, false));
            number += set.fillsPlan() ? 1 : 0;
        }
        boolean next = true;
        for (SetDraft draft : open) {
            lines.add(bind(place++, null, draft, number, next));
            number += draft.fillsPlan() ? 1 : 0;
            next = false;
        }
        while (holder.getChildCount() > place) {
            holder.removeViewAt(holder.getChildCount() - 1);
        }
    }

    private SetLine bind(int place, SetEntry logged, SetDraft draft, int number, boolean next) {
        View view = holder.getChildAt(place);
        if (view == null) {
            view = LayoutInflater.from(screen).inflate(R.layout.item_set_row, holder, false);
            holder.addView(view);
        }
        SetLine line = new SetLine(screen, row, view, logged, draft, number);
        MaterialButton tick = view.findViewById(R.id.setDone);
        paint(tick, logged != null, next);
        line.setNext(next);
        // Made when it is read: the numbers of the row can change after this.
        Spoken.describe(tick, () -> screen.getString(logged != null ? R.string.set_ticked_spoken
                : R.string.set_tick_spoken, line.title(), numbers(line)));
        boolean record = logged != null && screen.sets().isRecord(logged);
        line.showNote(note(line, record), record);
        askRepsLeft(view.findViewById(R.id.setRepsLeft), line);
        if (logged != null && logged.isSyncConflict()) {
            Runnable resolve = () -> SetConflictDialog.show(screen, screen.workout(), logged, screen::setsChanged);
            tick.setOnClickListener(tapped -> resolve.run());
            view.findViewById(R.id.setNumber).setOnClickListener(tapped -> resolve.run());
            line.onNumbers(other -> resolve.run(), resolve);
            return line;
        }
        tick.setOnClickListener(tapped -> tick(line));
        view.findViewById(R.id.setNumber).setOnClickListener(tapped -> {
            commit(true);
            SetOptions.show(screen, row, logged, draft, line.title());
        });
        line.onNumbers(this::closeOthers, () -> commit(true));
        return line;
    }

    /** "55 kg × 10 reps", or only the reps. */
    private String numbers(SetLine line) {
        String reps = Formats.count(screen, R.plurals.rd_reps, line.count());
        return row.exercise.isWeighted() && line.kilograms() > 0 ? screen.getString(R.string.ux_logged_units,
                Formats.weight(WeightUnits.display(line.kilograms())), WeightUnits.unit(), reps) : reps;
    }

    /** Grey for a logged set, light for the one that comes now, an empty frame for the later ones. */
    private void paint(MaterialButton tick, boolean done, boolean next) {
        int back = done ? R.color.selected_surface : next ? R.color.primary_action : R.color.transparent;
        int sign = done ? R.color.text : next ? R.color.on_primary_action : R.color.transparent;
        tick.setBackgroundTintList(ColorStateList.valueOf(screen.getColor(back)));
        tick.setIconTint(ColorStateList.valueOf(screen.getColor(sign)));
        tick.setStrokeWidth(done || next ? 0 : PageUi.dp(screen, 1));
        tick.setStrokeColor(ColorStateList.valueOf(screen.getColor(R.color.selected_border)));
    }

    private String note(SetLine line, boolean record) {
        if (line.logged != null && line.logged.isSyncConflict()) {
            return screen.getString(R.string.ux_review_edits);
        }
        List<String> parts = new ArrayList<>();
        if (record) {
            parts.add(screen.getString(R.string.set_record));
        }
        String kind = SetTypePicker.name(screen, line.kind());
        if (kind != null) {
            parts.add(kind);
        }
        int rir = line.logged != null ? line.logged.effortKnown() ? line.logged.getRir() : SetDraft.NO_RIR
                : line.draft.getRir();
        if (rir != SetDraft.NO_RIR && SetTypePicker.asksEffort(line.kind())) {
            parts.add(TargetText.repsLeft(screen, rir));
        }
        return TextUtils.join(" · ", parts);
    }

    private SetEntry lastLogged() {
        List<SetEntry> done = screen.workout().allSetsOf(row.exercise.getId());
        return done.isEmpty() ? null : done.get(done.size() - 1);
    }

    /** True while the last set waits for the answer the plan wants. */
    boolean asksRepsLeft() {
        SetEntry last = lastLogged();
        return row.target.getRir() >= 0 && last != null && !last.effortKnown()
                && SetTypePicker.asksEffort(last.getType());
    }

    /** The plan of this exercise names the reps left, so the last logged set asks for them. */
    private void askRepsLeft(LinearLayout answers, SetLine line) {
        boolean asks = asksRepsLeft() && line.logged == lastLogged();
        answers.setVisibility(asks ? View.VISIBLE : View.GONE);
        answers.removeAllViews();
        if (!asks) {
            return;
        }
        TextView question = PageUi.text(screen, screen.getString(R.string.ux_rir), R.style.Text_Caption);
        answers.addView(question, new LinearLayout.LayoutParams(0, -2, 1));
        for (int i = 0; i <= QUICK_REPS_LEFT; i++) {
            int value = i;
            TextView answer = PageUi.text(screen, String.valueOf(i), R.style.Text_Title);
            answer.setGravity(Gravity.CENTER);
            answer.setMinWidth(PageUi.dp(screen, 44));
            answer.setMinHeight(PageUi.dp(screen, 48));
            answer.setBackgroundResource(PageUi.ripple(screen));
            answer.setContentDescription(TargetText.repsLeft(screen, i));
            answer.setOnClickListener(tapped -> {
                SetEntry set = line.logged;
                screen.sets().update(set, set.getType(), set.getWeight(), set.getReps(), value);
                screen.setsChanged();
                screen.goOn();
            });
            answers.addView(answer);
        }
    }

    private void tick(SetLine line) {
        if (line.logged != null && !line.isOpen()) {
            if (SystemClock.uptimeMillis() - loggedAt > DOUBLE_TAP_MILLIS) {
                takeBack(line.logged);
            }
            return;
        }
        closeOthers(line);
        line.finishTyping();
        if (line.logged != null) {
            line.hideKeyboard();
            if (line.isChanged()) {
                save(line, true);
            } else {
                takeBack(line.logged);
            }
        } else {
            check(line, () -> log(line));
        }
    }

    /** Asks only about an unknown weight and about one that is far from the usual. */
    private void check(SetLine line, Runnable fine) {
        double kilograms = line.kilograms();
        SetCheck.Result check = SetCheck.of(row.exercise, line.kind(), kilograms, AppData.get().getWorkouts(),
                screen.workout(), line.logged, row.target.getWeight());
        if (check.kind == SetCheck.Kind.NO_WEIGHT) {
            line.askWeight();
        } else if (check.kind == SetCheck.Kind.UNUSUAL) {
            new MaterialAlertDialogBuilder(screen).setTitle(numbers(line))
                    .setMessage(screen.getString(R.string.weight_unusual,
                            Formats.weight(WeightUnits.display(check.usual)) + " " + WeightUnits.unit()))
                    .setNegativeButton(R.string.weight_unusual_change, null)
                    .setPositiveButton(R.string.weight_unusual_save, (dialog, which) -> fine.run()).show();
        } else {
            fine.run();
        }
    }

    private void log(SetLine line) {
        SetDraft draft = line.draft;
        double kilograms = row.exercise.isWeighted() ? line.kilograms() : 0;
        if (!screen.sets().add(row, draft.getId(), draft.getType(), kilograms, line.count(), draft.getRir())) {
            return;
        }
        loggedAt = SystemClock.uptimeMillis();
        line.hideKeyboard();
        OpenSets.done(open, draft);
        OpenSets.fit(open, remaining());
        screen.openSets().save(row.exercise.getId());
        screen.setLogged(row, !open.isEmpty());
    }

    /** The set goes away and its numbers wait in an open row, so another tap logs it again. */
    void takeBack(SetEntry set) {
        int before = remaining();
        screen.sets().remove(set);
        SetDraft again = null;
        if (set.fillsPlan() && !isClosed()) {
            again = new SetDraft();
            again.setWeight(set.getWeight());
            again.setReps(set.getReps());
            again.setRir(set.effortKnown() ? set.getRir() : SetDraft.NO_RIR);
            again.setType(set.getType() == null ? SetEntry.TYPE_WORK : set.getType());
            again.setAdded(remaining() == before);
            open.add(0, again);
            screen.openSets().save(row.exercise.getId());
        }
        SetDraft waiting = again;
        screen.setsChanged();
        Feedback.undo(screen, screen.getString(R.string.gx_set_removed), () -> {
            open.remove(waiting);
            screen.openSets().save(row.exercise.getId());
            screen.sets().restore(set);
        });
    }

    private void closeOthers(SetLine wanted) {
        for (SetLine line : new ArrayList<>(lines)) {
            if (line != wanted && line.isOpen()) {
                line.closeNumbers();
                if (line.isChanged()) {
                    save(line, true);
                }
            }
        }
    }

    boolean isEditing() {
        for (SetLine line : lines) {
            if (line.isOpen() || line.isChanged()) {
                return true;
            }
        }
        return false;
    }

    /** Closes the open number and saves a changed set. @param ask false when the screen goes away */
    void commit(boolean ask) {
        for (SetLine line : new ArrayList<>(lines)) {
            if (line.isOpen()) {
                line.closeNumbers();
            }
            if (line.isChanged()) {
                save(line, ask);
            }
        }
    }

    private void save(SetLine line, boolean ask) {
        Runnable write = () -> {
            SetEntry set = line.logged;
            if (screen.sets().update(set, set.getType(), line.kilograms(), line.count(),
                    set.effortKnown() ? set.getRir() : SetDraft.NO_RIR)) {
                line.saved();
                screen.setsChanged();
            }
        };
        if (ask) {
            check(line, write);
        } else if (line.kilograms() > 0 || !row.exercise.isWeighted()) {
            write.run();
        }
    }

    /** One more set than the plan has. */
    void addSet() {
        commit(true);
        SetDraft draft = new SetDraft();
        draft.setAdded(true);
        open.add(draft);
        screen.openSets().save(row.exercise.getId());
        screen.setsChanged();
    }

    /** The first row that waits for a tick, or null. */
    @Nullable
    SetDraft next() {
        return open.isEmpty() ? null : open.get(0);
    }

    @Nullable
    SetLine line(String id) {
        for (SetLine line : lines) {
            if (id.equals(line.logged != null ? line.logged.getId() : line.draft.getId())) {
                return line;
            }
        }
        return null;
    }

    /** The view of the row that comes now, to keep it above the rest timer. */
    @Nullable
    View nextView() {
        return open.isEmpty() ? null : holder.getChildAt(lines.size() - open.size());
    }
}
