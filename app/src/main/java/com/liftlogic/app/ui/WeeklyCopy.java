package com.liftlogic.app.ui;

import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.work.WorkInfo;

import com.liftlogic.app.R;
import com.liftlogic.app.background.BackupWorker;
import com.liftlogic.app.core.model.BackupState;
import com.liftlogic.app.data.BackupStore;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** The part of "Your data" about the weekly copy: on or off, where it goes, and whether the last one worked. */
final class WeeklyCopy {
    private final BaseActivity activity;
    private final ActivityResultLauncher<Uri> chooser;
    private LinearLayout place;
    private BackupStore store;
    private boolean working;
    private boolean folderGone;

    /** Belongs to a field of the screen: Android wants to know the chooser before the screen starts. */
    WeeklyCopy(BaseActivity activity) {
        this.activity = activity;
        chooser = activity.registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), this::chosen);
    }

    void addTo(LinearLayout content) {
        store = BackupStore.ofUser(activity);
        if (store == null) {
            return;
        }
        Rows.section(content, activity.getString(R.string.backup_title));
        place = PageUi.column(activity);
        content.addView(place);
        BackupWorker.watch(activity).observe(activity, this::changed);
        draw();
    }

    private void changed(List<WorkInfo> work) {
        boolean now = false;
        for (WorkInfo info : work) {
            now |= !info.getState().isFinished();
        }
        if (now != working) {
            working = now;
            draw();
        }
    }

    boolean hasFolder() {
        return store != null && store.read().folder != null;
    }

    /** The folder may have been deleted while the user was in another app. */
    void refresh() {
        if (place != null && store.read().folder != null) {
            store.checkFolder(isThere -> {
                folderGone = !isThere;
                draw();
            });
        }
    }

    private void draw() {
        if (activity.isDestroyed()) {
            return;
        }
        BackupState state = store.read();
        place.removeAllViews();
        LinearLayout group = Rows.group(place);
        String note = activity.getString(R.string.backup_switch_note);
        View toggle = SwitchRow.add(group, activity.getString(R.string.backup_switch), state.folder != null ? note
                : note + " " + activity.getString(R.string.backup_folder_hint), state.on, this::turn);
        toggle.setEnabled(!working);
        if (state.on) {
            Rows.add(group, 0, activity.getString(R.string.backup_folder), state.folderName == null
                    ? activity.getString(R.string.backup_folder_choose) : state.folderName, null, this::choose);
            Rows.add(group, 0, activity.getString(R.string.backup_last), last(state), null, null);
            if (working) {
                Rows.add(group, 0, activity.getString(R.string.backup_working), null, null, null);
            } else {
                Rows.add(group, 0, activity.getString(R.string.backup_now), null, null, this::saveNow);
            }
            say(problem(state));
        }
        place.addView(PageUi.text(activity, activity.getString(R.string.backup_note), R.style.Text_Secondary));
    }

    private void say(@Nullable String problem) {
        if (problem != null) {
            TextView line = PageUi.text(activity, problem, R.style.Text_Body);
            line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            place.addView(line);
        }
    }

    @Nullable
    private String problem(BackupState state) {
        if (folderGone || state.has(BackupState.Problem.FOLDER_GONE)) {
            return activity.getString(R.string.backup_folder_gone);
        }
        if (state.has(BackupState.Problem.NOT_WRITTEN)) {
            return activity.getString(R.string.backup_failed);
        }
        return state.fewer ? activity.getString(R.string.backup_fewer) : null;
    }

    /** Only a copy that was written and read back is named here. */
    private String last(BackupState state) {
        if (state.copiedMillis == 0) {
            return activity.getString(R.string.backup_none);
        }
        String line = day(state.copiedMillis) + ", " + Formats.count(activity, R.plurals.workouts, state.workouts) + ", "
                + Formats.count(activity, R.plurals.planned_sets, state.sets);
        if (state.onlyFromPhone) {
            line += "\n" + activity.getString(R.string.backup_phone_only);
        }
        if (state.checkedMillis > state.copiedMillis) {
            line += "\n" + activity.getString(R.string.backup_nothing_new, day(state.checkedMillis))
                    + (state.checkedOnPhone && !state.onlyFromPhone
                    ? ", " + activity.getString(R.string.backup_phone_only) : "");
        }
        return line;
    }

    private String day(long millis) {
        long day = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();
        return day == LocalDate.now().toEpochDay() ? activity.getString(R.string.tab_today) : Formats.day(day);
    }

    private void turn(boolean on) {
        BackupState state = store.read();
        if (on && state.folder == null) {
            // It is on when there is a folder. Without an answer the switch goes back.
            choose();
            return;
        }
        state.on = on;
        state.turnedOnMillis = on ? System.currentTimeMillis() : 0;
        store.write(state);
        if (on) {
            BackupWorker.schedule(activity);
            saveNow();
        } else {
            BackupWorker.cancel(activity);
        }
        // Not inside the tap: the switch that is drawn again is still on its way.
        place.post(this::draw);
    }

    private void choose() {
        chooser.launch(null);
    }

    private void chosen(@Nullable Uri folder) {
        if (store == null) {
            return;
        }
        if (folder == null) {
            // The switch was moved already and goes back.
            draw();
            return;
        }
        store.useFolder(folder, isUsable -> {
            folderGone = !isUsable;
            if (isUsable) {
                turn(true);
            } else {
                draw();
            }
        });
    }

    private void saveNow() {
        BackupWorker.saveNow(activity);
    }
}
