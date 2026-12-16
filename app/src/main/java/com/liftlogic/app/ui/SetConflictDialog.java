package com.liftlogic.app.ui;

import android.content.Context;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.WorkoutMerge;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.SetRevision;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;

import java.util.ArrayList;
import java.util.List;

/** Resolves one logical set; previous values remain audit history, never duplicate performance. */
public final class SetConflictDialog {
    public static String label(Context c, SetRevision value) {
        return c.getString(R.string.ux_revision_basic, Formats.weight(WeightUnits.display(value.weight)),
                WeightUnits.unit(), Formats.count(c, R.plurals.rd_reps, value.reps)) + (
                Boolean.FALSE.equals(value.effortRecorded) ? ""
                        : " · " + TargetText.repsLeft(c, value.rir));
    }

    public static void show(BaseActivity host, Workout workout, SetEntry set, Runnable saved) {
        List<SetRevision> choices = new ArrayList<>();
        choices.add(SetRevision.of(set));
        choices.addAll(set.getPreviousValues());
        String[] labels = new String[choices.size()];
        for (int i = 0; i < labels.length; i++) {
            SetRevision value = choices.get(i);
            labels[i] = label(host, value);
        }
        final int[] selected = {0};
        AlertDialog dialog =
                new MaterialAlertDialogBuilder(host).setTitle(R.string.ux_review_set_edits)
                        .setSingleChoiceItems(labels, 0, (d, i) -> selected[0] = i)
                        .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.ux_use_selected, null)
                        .create();
        dialog.setOnShowListener(v -> dialog.getButton(-1).setOnClickListener(button -> {
            SetEntry current = null;
            for (SetEntry candidate : workout.getSets()) {
                if (set.getId().equals(candidate.getId())) {
                    current = candidate;
                }
            }
            if (current == null) {
                host.showMessage(R.string.ux_set_removed);
                return;
            }
            SetRevision choice = choices.get(selected[0]);
            WorkoutMerge.edited(current);
            current.setWeight(choice.weight);
            current.setReps(choice.reps);
            current.setRir(choice.rir);
            current.setEffortRecorded(choice.effortRecorded);
            current.setSyncConflict(false);
            try {
                AppData.get().saveWorkout(workout);
                dialog.dismiss();
                saved.run();
            } catch (RuntimeException error) {
                host.showMessage(R.string.ux_set_not_saved);
            }
        }));
        dialog.show();
    }
}
