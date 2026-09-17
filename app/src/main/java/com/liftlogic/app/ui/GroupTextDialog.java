package com.liftlogic.app.ui;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;

import java.util.function.Consumer;

/** A dialog with one text field: a name for a new group, or a code to join one. */
final class GroupTextDialog {

    private static final int MAX_NAME_LENGTH = 30;
    private static final int CODE_LENGTH = 6;

    private final Context context;
    private final boolean create;
    private final TextInputLayout layout;
    private final EditText input;
    private final AlertDialog dialog;

    GroupTextDialog(Context context, boolean create) {
        this.context = context;
        this.create = create;
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_text_input, null);
        layout = FieldErrors.clearing(view.findViewById(R.id.inputLayout));
        input = view.findViewById(R.id.input);
        layout.setHint(create ? R.string.group_name_hint : R.string.group_code_hint);
        input.setInputType(create ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setImeOptions(create ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_GO);
        input.setFilters(create
                ? new InputFilter[]{new InputFilter.LengthFilter(MAX_NAME_LENGTH)}
                : new InputFilter[]{new InputFilter.LengthFilter(CODE_LENGTH), new InputFilter.AllCaps()});
        int title = create ? R.string.create_group : R.string.join_group_short;
        dialog = new MaterialAlertDialogBuilder(context).setTitle(title).setView(view)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(title, null).create();
    }

    /** @param done gets a text that passed the check; the dialog is closed by then */
    void show(Consumer<String> done) {
        // The keyboard's Done or Go key does the same as the button.
        input.setOnEditorActionListener((field, action, event) -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        // The button is set here, so a wrong input does not close the dialog.
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> check(done)));
        dialog.show();
        Sheets.type(dialog, input);
    }

    private void check(Consumer<String> done) {
        String text = input.getText().toString().trim();
        if (create && text.isEmpty()) {
            layout.setError(context.getString(R.string.error_group_name));
        } else if (!create && text.length() != CODE_LENGTH) {
            layout.setError(context.getString(R.string.error_group_code, CODE_LENGTH));
        } else {
            dialog.dismiss();
            done.accept(text);
        }
    }
}
