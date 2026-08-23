package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PlanDiff;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.PlanRevision;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;

/** The older plans of the user: look at one, see what has changed since, and use it again. */
public class PlanHistoryActivity extends BaseActivity {

    private LinearLayout content;

    public static Intent intent(Context context) {
        return new Intent(context, PlanHistoryActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_page);
        setUpToolbar(R.string.plan_history, true);
        padBottom(R.id.pageScroll);
        content = findViewById(R.id.pageContent);
        load();
    }

    private void load() {
        note(getString(R.string.loading));
        AppData.get().plans().loadRevisions(new DataCallback<List<PlanRevision>>() {
            @Override
            public void onSuccess(List<PlanRevision> revisions) {
                if (!isFinishing() && !isDestroyed()) {
                    show(revisions);
                }
            }

            @Override
            public void onError(Exception error) {
                if (!isFinishing() && !isDestroyed()) {
                    note(getString(R.string.plan_history_error));
                    content.addView(PageUi.action(PlanHistoryActivity.this, getString(R.string.gx_retry), true,
                            PlanHistoryActivity.this::load));
                }
            }
        });
    }

    private void note(String text) {
        content.removeAllViews();
        content.addView(PageUi.text(this, text, R.style.Text_Secondary));
    }

    private void show(List<PlanRevision> revisions) {
        UserProfile profile = AppData.get().getProfile();
        note(getString(revisions.isEmpty() ? R.string.plan_history_empty : R.string.plan_history_note));
        LinearLayout group = Rows.group(content);
        if (profile.hasPlan()) {
            Rows.add(group, 0, getString(R.string.plan_version_now),
                    details(profile.getPlanSource(), profile.getPlanStartEpochDay(), 0), days(profile.getPlan()), null);
        }
        for (PlanRevision revision : revisions) {
            if (revision.getPlan().isEmpty()) {
                continue;
            }
            Rows.add(group, 0, getString(R.string.plan_version, revision.getRevision()),
                    details(revision.getSource(), revision.getStartEpochDay(), revision.getReplacedAtMillis()),
                    days(revision.getPlan()), () -> open(revision));
        }
    }

    private String days(List<DayPlan> plan) {
        return getResources().getQuantityString(R.plurals.rd_plan_days, plan.size(), plan.size());
    }

    /** Who made the plan and when it was used. A date an older version did not save is left out. */
    private String details(String source, long startEpochDay, long replacedAtMillis) {
        String who = getString("generated".equals(source) ? R.string.plan_source_app
                : PlanRevision.SOURCE_EDITED.equals(source) ? R.string.plan_source_edited
                : PlanRevision.SOURCE_RESTORED.equals(source) ? R.string.plan_source_restored
                : R.string.plan_source_own);
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
        String from = startEpochDay > 0 ? LocalDate.ofEpochDay(startEpochDay).format(format) : null;
        String until = replacedAtMillis > 0
                ? Instant.ofEpochMilli(replacedAtMillis).atZone(ZoneId.systemDefault()).toLocalDate().format(format) : null;
        String when = from != null && until != null ? (from.equals(until) ? from : from + " – " + until)
                : from != null ? getString(R.string.plan_since, from)
                : until != null ? getString(R.string.plan_until, until) : null;
        return when == null ? who : who + " · " + when;
    }

    private void open(PlanRevision revision) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < revision.getPlan().size(); i++) {
            DayPlan day = revision.getPlan().get(i);
            text.append(Formats.dayName(this, i, day.getTitle())).append('\n');
            for (PlannedExercise line : day.getExercises()) {
                text.append(name(line.getExerciseId())).append(": ").append(prescription(line)).append('\n');
            }
            text.append('\n');
        }
        text.append(getString(R.string.plan_changed_since)).append('\n').append(changes(revision));
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.plan_version, revision.getRevision()))
                .setMessage(text)
                .setNegativeButton(R.string.close, null)
                .setPositiveButton(R.string.plan_use_again, (dialog, which) -> {
                    AppData.get().plans().restore(revision);
                    showMessage(R.string.plan_restored);
                    load();
                })
                .show();
    }

    private String changes(PlanRevision revision) {
        List<PlanDiff.Change> changes = PlanDiff.between(revision.getPlan(), AppData.get().getProfile().getPlan());
        if (changes.isEmpty()) {
            return getString(R.string.plan_no_changes);
        }
        StringBuilder text = new StringBuilder();
        for (PlanDiff.Change change : changes) {
            String name = name(change.exerciseId);
            String line;
            if (change.kind == PlanDiff.Kind.ADDED) {
                line = getString(R.string.plan_change_added, name,
                        Formats.count(this, R.plurals.planned_sets, change.setsAfter));
            } else if (change.kind == PlanDiff.Kind.REMOVED) {
                line = getString(R.string.plan_change_removed, name,
                        Formats.count(this, R.plurals.planned_sets, change.setsBefore));
            } else {
                List<String> parts = new ArrayList<>();
                if (change.setsBefore != change.setsAfter) {
                    parts.add(getString(R.string.plan_change_sets, change.setsBefore, change.setsAfter));
                }
                if (!change.repsBefore.equals(change.repsAfter)) {
                    parts.add(getString(R.string.plan_change_reps, change.repsBefore, change.repsAfter));
                }
                line = name + ": " + String.join(", ", parts);
            }
            text.append(text.length() == 0 ? "" : "\n").append(line);
        }
        return text.toString();
    }

    private String prescription(PlannedExercise line) {
        Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
        int min = line.ownRange() || exercise == null ? line.getRepsMin() : exercise.getMinReps();
        int max = line.ownRange() || exercise == null ? line.getRepsMax() : exercise.getMaxReps();
        String sets = Formats.count(this, R.plurals.planned_sets, line.getSets());
        return max > 0 ? getString(R.string.plan_prescription, sets, min, max) : sets;
    }

    private String name(String id) {
        Exercise exercise = ExerciseCatalog.byId(id);
        return exercise == null ? id : ExerciseWords.name(this, exercise);
    }
}
