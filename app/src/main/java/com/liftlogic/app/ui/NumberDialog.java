package com.liftlogic.app.ui;

import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;

import java.util.function.DoubleConsumer;

/** Asks for one exact number. Leaving with a changed number asks once before it is lost. */
final class NumberDialog {
    private NumberDialog() {
    }

    /** @param save gets the number when it is inside the range */
    static void ask(BaseActivity activity, String title, String initial, double min, double max, DoubleConsumer save) {
        EditText input = new EditText(activity);
        input.setText(initial);
        PageUi.decimal(input);
        input.setSelectAllOnFocus(true);
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity).setTitle(title).setView(PageUi.inDialog(input))
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save, null).create();
        Runnable leave = () -> leave(activity, dialog, input, initial);
        dialog.setOnCancelListener(cancelled -> leave.run());
        dialog.setOnShowListener(shown -> {
            Sheets.type(dialog, input);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(tapped -> leave.run());
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(tapped -> {
                double number = Formats.number(input, Double.NaN);
                if (!Double.isFinite(number) || number < min || number > max) {
                    input.setError(activity.getString(R.string.number_range, Formats.weight(Math.ceil(min)),
                            Formats.weight(Math.floor(max))));
                    return;
                }
                dialog.dismiss();
                save.accept(number);
            });
        });
        dialog.show();
    }

    private static void leave(BaseActivity activity, AlertDialog dialog, EditText input, String initial) {
        if (initial.equals(input.getText().toString())) {
            dialog.dismiss();
            return;
        }
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.ux_discard_changes)
                .setNegativeButton(R.string.ux_keep_editing, (question, which) -> dialog.show())
                .setPositiveButton(R.string.discard, (question, which) -> dialog.dismiss()).show();
    }
}
