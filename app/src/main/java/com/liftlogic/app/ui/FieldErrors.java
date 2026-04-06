package com.liftlogic.app.ui;

import android.text.Editable;
import android.text.TextWatcher;

import com.google.android.material.textfield.TextInputLayout;

/** An error under a field is about the text that was there: it goes away with the first change. */
final class FieldErrors {
    private FieldErrors() {
    }

    /** @return the same field, so it can be wrapped where it is created or found */
    static TextInputLayout clearing(TextInputLayout box) {
        box.addOnEditTextAttachedListener(ready -> ready.getEditText().addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                ready.setError(null);
            }

            @Override
            public void afterTextChanged(Editable text) {
            }
        }));
        return box;
    }
}
