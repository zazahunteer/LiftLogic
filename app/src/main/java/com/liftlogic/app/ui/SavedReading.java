package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.body.BodyRepository;

/** One measurement that is already saved: deleted, hidden or preferred for its day. */
final class SavedReading {
    private final BaseActivity activity;
    private final BodyRepository repository;
    private final Measurement reading;
    private final Runnable close;
    private final Runnable changed;

    SavedReading(BaseActivity activity, BodyRepository repository, Measurement reading, Runnable close,
            @Nullable Runnable changed) {
        this.activity = activity;
        this.repository = repository;
        this.reading = reading;
        this.close = close;
        this.changed = changed == null ? () -> { } : changed;
    }

    void confirmDelete() {
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.bx_delete_title)
                .setMessage(activity.getString(R.string.bx_delete_text, BodyText.value(activity, reading.metric,
                        reading.value), BodyText.when(activity, reading)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.bx_delete, (d, w) -> remove(R.string.bx_deleted))
                .show();
    }

    private void remove(int doneText) {
        Measurement removed = reading.copy();
        repository.delete(reading, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                close.run();
                changed.run();
                // Undo writes the same row back, with the same id.
                Feedback.show(activity, null, Feedback.Kind.SAVED, activity.getString(doneText), R.string.gx_undo,
                        () -> repository.restore(removed, new DataCallback<Void>() {
                            @Override
                            public void onSuccess(Void ignored) {
                                changed.run();
                            }

                            @Override
                            public void onError(Exception error) {
                                Feedback.show(activity, Feedback.Kind.ERROR, R.string.gx_couldnt_save);
                            }
                        }));
            }

            @Override
            public void onError(Exception error) {
                Feedback.show(activity, Feedback.Kind.ERROR, R.string.gx_couldnt_save);
            }
        });
    }

    /** An imported reading is corrected at its source; here it can be hidden or preferred for its day. */
    void addImported(LinearLayout form) {
        form.addView(PageUi.text(activity, BodyText.value(activity, reading.metric, reading.value),
                R.style.Text_Title_Num));
        form.addView(PageUi.text(activity, BodyText.when(activity, reading), R.style.Text_Body));
        form.addView(PageUi.text(activity, BodyText.source(activity, reading), R.style.Text_Secondary));
        form.addView(PageUi.text(activity, activity.getString(R.string.bx_imported_readonly), R.style.Text_Caption));
        boolean preferred = reading.id.equals(repository.preferredFor(reading.seriesKey()).get(reading.localDay));
        form.addView(PageUi.action(activity, activity.getString(preferred ? R.string.bx_preferred : R.string.bx_prefer),
                false, () -> {
                    repository.setPreferred(reading.seriesKey(), reading.localDay, preferred ? null : reading.id);
                    close.run();
                    changed.run();
                }));
        form.addView(PageUi.action(activity, activity.getString(R.string.bx_hide), false, () ->
                new MaterialAlertDialogBuilder(activity).setTitle(R.string.bx_hide_imported_title)
                        .setMessage(activity.getString(R.string.bx_hide_imported_text,
                                NutritionText.source(activity, reading.originPackage)))
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.bx_hide, (d, w) -> remove(R.string.bx_hidden)).show()));
    }
}
