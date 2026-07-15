package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.StrengthRecord;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;

/** A strength record that was just deleted: the next screen says so and can bring it back. */
final class DeletedRecord {
    private DeletedRecord() {
    }

    static void offerUndo(Context context, StrengthRecord record, DataCallback<Void> onServerError) {
        Feedback.postOnReturn(Feedback.Kind.SAVED, context.getString(R.string.gx_record_deleted), R.string.gx_undo,
                next -> {
                    AppData.get().strength().save(record, onServerError);
                    next.onRestored();
                });
    }
}
