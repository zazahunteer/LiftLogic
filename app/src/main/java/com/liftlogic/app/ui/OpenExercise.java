package com.liftlogic.app.ui;

import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.button.MaterialButton;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.SlotReplacement;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.model.Equipment;

import java.util.ArrayList;
import java.util.List;

/** Fills the card of the open exercise: what it is, how it went last time and its sets. */
final class OpenExercise {
    private OpenExercise() {
    }

    static SetTable bind(WorkoutActivity screen, ExerciseCards cards, View card, WorkoutRow row) {
        String name = ExerciseWords.name(screen, row.exercise);
        TextView title = card.findViewById(R.id.exerciseName);
        title.setText(ExerciseWords.title(screen, row.exercise));
        // TalkBack can jump from one exercise to the next.
        ViewCompat.setAccessibilityHeading(title, true);
        ImageView picture = card.findViewById(R.id.exercisePicture);
        ExerciseRows.picture(picture, row.exercise);
        picture.setOnClickListener(tapped -> cards.showTechnique(row));
        text(card, R.id.exerciseLast, lastTime(screen, row));
        ExerciseNote.bind(screen, card.findViewById(R.id.exerciseNote), row.exercise);

        View info = card.findViewById(R.id.exerciseInfo);
        info.setContentDescription(screen.getString(R.string.gx_exercise_technique_of, name));
        info.setOnClickListener(tapped -> cards.showTechnique(row));
        View more = card.findViewById(R.id.exerciseMore);
        more.setContentDescription(screen.getString(R.string.gx_exercise_actions, name));
        more.setOnClickListener(tapped -> cards.showMore(row, tapped));

        bindReason(screen, card.findViewById(R.id.exerciseReason), row);
        boolean closed = SlotReplacement.isClosed(screen.workout(), row.exercise.getId());
        bindPain(screen, cards, card, row, closed);
        bindWarmUp(screen, card.findViewById(R.id.warmUp), row, closed);
        return bindSets(screen, card, row, closed);
    }

    private static void text(View card, int id, CharSequence words) {
        TextView view = card.findViewById(id);
        view.setText(words);
        view.setVisibility(words == null || words.length() == 0 ? View.GONE : View.VISIBLE);
    }

    /** "Last time: 55 kg, 10 / 9 / 8". A replacement says here what it stands in for. */
    private static String lastTime(WorkoutActivity screen, WorkoutRow row) {
        String last = TargetText.lastTime(screen, row.exercise, row.basis);
        String place = SupersetText.place(screen, Supersets.linesOf(screen.workout()), row.exercise.getId());
        List<String> lines = new ArrayList<>();
        for (String line : new String[]{last, place, row.note}) {
            if (line != null && !line.isEmpty()) {
                lines.add(line);
            }
        }
        return TextUtils.join("\n", lines);
    }

    private static void bindReason(WorkoutActivity screen, TextView reason, WorkoutRow row) {
        String words = TargetText.shortWhy(screen, row.exercise, row.target, row.basis);
        reason.setText(words);
        reason.setVisibility(words.isEmpty() ? View.GONE : View.VISIBLE);
        Spoken.clickLabel(reason, R.string.ux_prescription_details);
        reason.setOnClickListener(tapped -> MetricSheet.show(screen, screen.getString(R.string.ux_prescription_details),
                TargetText.explanation(screen, row), null, null));
    }

    private static void bindPain(WorkoutActivity screen, ExerciseCards cards, View card, WorkoutRow row,
            boolean closed) {
        boolean done = screen.workout().plannedSetsDone(row.exercise.getId()) >= row.target.getSets();
        boolean painful = row.painMark != null && !closed && !done;
        card.findViewById(R.id.painMark).setVisibility(painful ? View.VISIBLE : View.GONE);
        ((TextView) card.findViewById(R.id.painText)).setText(row.painMark);
        card.findViewById(R.id.painReplace).setOnClickListener(tapped -> cards.replace(row));
        View skip = card.findViewById(R.id.painSkip);
        skip.setVisibility(screen.workout().allSetsOf(row.exercise.getId()).isEmpty() ? View.VISIBLE : View.GONE);
        skip.setOnClickListener(tapped -> cards.skip(row));
    }

    private static void bindWarmUp(WorkoutActivity screen, MaterialButton warmUp, WorkoutRow row, boolean closed) {
        String words = closed ? null : WarmUpSheet.label(screen, row);
        warmUp.setText(words);
        warmUp.setVisibility(words == null ? View.GONE : View.VISIBLE);
        warmUp.setOnClickListener(tapped -> WarmUpSheet.show(screen, row));
    }

    private static SetTable bindSets(WorkoutActivity screen, View card, WorkoutRow row, boolean closed) {
        TextView weight = card.findViewById(R.id.weightHead);
        boolean weighted = row.exercise.isWeighted();
        weight.setVisibility(weighted ? View.VISIBLE : View.GONE);
        weight.setText(row.exercise.getEquipment() == Equipment.DUMBBELLS
                ? screen.getString(R.string.weight_each_column, WeightUnits.unit()) : WeightUnits.unit());
        // A narrow column: with large text the word would break in the middle.
        card.findViewById(R.id.setHead).setVisibility(Rows.isCompact(screen) ? View.INVISIBLE : View.VISIBLE);
        SetTable table = new SetTable(screen, row, card.findViewById(R.id.setsContainer));
        View add = card.findViewById(R.id.addSet);
        // A replaced exercise keeps its sets but takes no new ones; the replacement does the rest.
        add.setVisibility(closed ? View.GONE : View.VISIBLE);
        add.setOnClickListener(tapped -> table.addSet());
        return table;
    }
}
