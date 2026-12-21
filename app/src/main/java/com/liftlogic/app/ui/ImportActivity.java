package com.liftlogic.app.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.liftlogic.app.R;
import com.liftlogic.app.core.imports.CsvTable;
import com.liftlogic.app.core.imports.HistoryFile;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.WorkoutImports;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Brings the history of another app from its CSV file: choose the file, see what is inside, save it or not.
 * The last file can be taken back as a whole. What is inside is shown by {@link ImportPreview}.
 */
public class ImportActivity extends BaseActivity implements ImportPreview.Host {
    private static final int MAX_BYTES = 20 * 1024 * 1024;
    private static final String[] TYPES = {"text/*", "application/csv", "application/vnd.ms-excel",
            "application/octet-stream"};
    private static final ExecutorService READER = Executors.newSingleThreadExecutor();

    private LinearLayout content;
    private ImportPreview preview;
    /** Grows with every file, so a slow answer for an older one is not shown. */
    private int reading;

    private final ActivityResultLauncher<String[]> chooser = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::read);
    private final ActivityResultLauncher<Intent> library = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null && preview != null) {
                    preview.chosenFromLibrary(result.getData().getStringExtra(ExerciseLibraryActivity.EXTRA_EXERCISE_ID));
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_page);
        setUpToolbar(R.string.import_title, true);
        padBottom(R.id.pageScroll);
        content = findViewById(R.id.pageContent);
        showStart(0);
    }

    /** @param notice what went wrong with the last file or how it ended, or 0 */
    private void showStart(int notice) {
        preview = null;
        content.removeAllViews();
        if (notice != 0) {
            TextView message = PageUi.text(this, getString(notice), R.style.Text_Body);
            message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            content.addView(message);
        }
        content.addView(PageUi.text(this, getString(R.string.import_intro), R.style.Text_Secondary));
        content.addView(PageUi.action(this, getString(R.string.import_choose), true, this::chooseFile));
        int last = WorkoutImports.lastCount(this);
        if (last > 0) {
            Rows.section(content, getString(R.string.import_last));
            content.addView(PageUi.text(this, Formats.count(this, R.plurals.import_done, last), R.style.Text_Secondary));
            content.addView(PageUi.action(this, getString(R.string.import_undo), false, this::askToUndo));
        }
    }

    private void showWaiting(int text) {
        content.removeAllViews();
        TextView message = PageUi.text(this, getString(text), R.style.Text_Body);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(message);
    }

    @Override
    public void chooseFile() {
        if (!WorkoutImports.ready()) {
            showMessage(R.string.import_wait);
            return;
        }
        chooser.launch(TYPES);
    }

    private void read(Uri uri) {
        if (uri == null || content == null) {
            return;
        }
        int file = ++reading;
        showWaiting(R.string.import_reading);
        LocalDate today = LocalDate.now();
        READER.execute(() -> {
            HistoryFile history = null;
            int problem = 0;
            try {
                byte[] bytes = bytes(uri);
                if (bytes == null) {
                    problem = R.string.import_too_large;
                } else {
                    history = HistoryFile.read(CsvTable.decode(bytes), today);
                }
            } catch (HistoryFile.Unreadable unreadable) {
                problem = text(unreadable.problem);
            } catch (IOException | RuntimeException broken) {
                problem = R.string.import_unreadable;
            }
            HistoryFile found = history;
            int notice = problem;
            runOnUiThread(() -> show(file, found, notice));
        });
    }

    private void show(int file, HistoryFile history, int problem) {
        if (file != reading || isFinishing() || isDestroyed()) {
            return;
        }
        if (history == null) {
            showStart(problem);
            return;
        }
        preview = new ImportPreview(this, content, history, this);
        preview.show();
    }

    private static int text(HistoryFile.Problem problem) {
        return problem == HistoryFile.Problem.NO_SETS ? R.string.import_no_sets
                : problem == HistoryFile.Problem.UNKNOWN_DATES ? R.string.import_dates : R.string.import_not_history;
    }

    /** The content of the file, or null when it is larger than the limit. */
    private byte[] bytes(Uri uri) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new IOException("No such file");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] part = new byte[64 * 1024];
            for (int count = in.read(part); count >= 0; count = in.read(part)) {
                out.write(part, 0, count);
                if (out.size() > MAX_BYTES) {
                    return null;
                }
            }
            return out.toByteArray();
        }
    }

    @Override
    public void openLibrary() {
        library.launch(ExerciseLibraryActivity.pick(this));
    }

    @Override
    public void save(ImportPreview chosen) {
        showWaiting(R.string.import_saving);
        WorkoutImports.save(this, chosen.result().workouts, chosen.ownExercises(), answer(0, R.string.import_failed));
    }

    private void askToUndo() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.import_undo_question)
                .setMessage(R.string.import_undo_text)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.import_undo_yes, (dialog, which) -> {
                    showWaiting(R.string.import_saving);
                    WorkoutImports.undo(this, answer(R.string.import_undone, R.string.import_failed));
                }).show();
    }

    private DataCallback<Void> answer(int done, int failed) {
        return new DataCallback<Void>() {
            @Override
            public void onSuccess(Void nothing) {
                end(done);
            }

            @Override
            public void onError(Exception error) {
                end(failed);
            }

            private void end(int notice) {
                if (!isFinishing() && !isDestroyed()) {
                    showStart(notice);
                }
            }
        };
    }
}
