package com.liftlogic.app.ui;

import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import com.liftlogic.app.R;

import java.util.ArrayList;
import java.util.List;

/** Fills the card of the open exercise: what it is, how it went last time and its sets. */
final class OpenExercise {
    private OpenExercise() {
    }

    private static void text(View card, int id, CharSequence words) {
        TextView view = card.findViewById(id);
        view.setText(words);
        view.setVisibility(words == null || words.length() == 0 ? View.GONE : View.VISIBLE);
    }

    /** "Last time: 55 kg, 10 / 9 / 8". A replacement says here what it stands in for. */
    private static String lastTime(WorkoutActivity screen, WorkoutRow row) {
        List<String> lines = new ArrayList<>();
        return TextUtils.join("\n", lines);
    }

    private static void bindReason(WorkoutActivity screen, TextView reason, WorkoutRow row) {
        String words = TargetText.shortWhy(screen, row.exercise, row.target, row.basis);
        reason.setText(words);
        reason.setVisibility(words.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static void bindPain(WorkoutActivity screen, ExerciseCards cards, View card, WorkoutRow row,
            boolean closed) {
        boolean done = screen.workout().plannedSetsDone(row.exercise.getId()) >= row.target.getSets();
        boolean painful = row.painMark != null && !closed && !done;
        card.findViewById(R.id.painMark).setVisibility(painful ? View.VISIBLE : View.GONE);
        ((TextView) card.findViewById(R.id.painText)).setText(row.painMark);
        View skip = card.findViewById(R.id.painSkip);
        skip.setVisibility(screen.workout().allSetsOf(row.exercise.getId()).isEmpty() ? View.VISIBLE : View.GONE);
        skip.setOnClickListener(tapped -> cards.skip(row));
    }
}
