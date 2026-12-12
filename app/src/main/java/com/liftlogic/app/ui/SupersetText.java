package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.model.PlannedExercise;

import java.util.List;

/** The words about supersets and circuits. */
final class SupersetText {
    private SupersetText() {
    }

    /** "Superset, 1 of 2" or "Circuit, 2 of 3". Null when the exercise stands alone. */
    static String place(Context context, List<PlannedExercise> lines, String exerciseId) {
        int index = Supersets.indexOf(lines, exerciseId);
        List<PlannedExercise> round = index < 0 ? null : Supersets.round(lines, index);
        if (round == null || round.size() < 2) {
            return null;
        }
        return context.getString(round.size() == 2 ? R.string.superset_place : R.string.circuit_place,
                Supersets.indexOf(round, exerciseId) + 1, round.size());
    }

    static String join(String text, String place) {
        return place == null ? text : text + " · " + place;
    }
}
