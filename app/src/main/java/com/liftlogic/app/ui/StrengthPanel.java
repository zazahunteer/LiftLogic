package com.liftlogic.app.ui;

import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ChartStart;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.ProgressAnalytics.LoggedExercise;
import com.liftlogic.app.core.engine.ProgressData;
import com.liftlogic.app.core.engine.Week;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProgressFilters;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** Progress > Strength: the chart of one exercise, the newest records and the muscles of this week. */
final class StrengthPanel {
    private static final int RECORDS_SHOWN = 3;

    private final BaseActivity activity;
    private final View root;
    private final ProgressFilters filters;
    private final ExerciseChartPanel chart;
    private final MuscleSets week;
    /** Records the user typed come from the account once; until then the list shows those of the workouts. */
    private boolean askedForRecords;

    StrengthPanel(BaseActivity activity, View root, ProgressFilters filters) {
        this.activity = activity;
        this.root = root;
        this.filters = filters;
        chart = new ExerciseChartPanel(activity, root.findViewById(R.id.metricChart), filters, this::render);
        chart.setExerciseChooser(this::chooseExercise);
        week = new MuscleSets(activity, root.findViewById(R.id.weekMuscles), root.findViewById(R.id.weekMusclesEmpty),
                this::render);
        root.findViewById(R.id.weekHow).setOnClickListener(view -> MetricSheet.show(activity,
                activity.getString(R.string.rd_how_calculated), activity.getString(R.string.rd_muscle_hint_week)
                        + "\n\n" + activity.getString(R.string.rd_muscle_rule), null, null));
        root.findViewById(R.id.weekAll).setOnClickListener(view ->
                activity.startActivity(new Intent(activity, VolumeActivity.class)));

        LinearLayout more = Rows.group(root.findViewById(R.id.progressMore));
        Rows.add(more, 0, activity.getString(R.string.all_exercises), activity.getString(R.string.all_exercises_note), null,
                () -> activity.startActivity(new Intent(activity, LoggedExercisesActivity.class)));
        Rows.add(more, 0, activity.getString(R.string.rev_title), activity.getString(R.string.rev_row_text), null,
                () -> activity.startActivity(Places.of(activity, "review")));
    }

    private static List<LoggedExercise> logged() {
        return ProgressAnalytics.loggedExercises(AppData.get().finishedWorkouts(), ZoneId.systemDefault());
    }

    void render() {
        LocalDate today = LocalDate.now();
        chart.bind(ChartStart.of(logged(), filters.exercise(), ProgressAnalytics.range(filters.period(),
                today.toEpochDay(), AppData.get().finishedWorkouts(), ZoneId.systemDefault())).exercise);
        renderRecords();
        long monday = Week.start(today, AppLanguage.firstDay()).toEpochDay();
        week.show(ProgressData.completed(AppData.get().finishedWorkouts(), monday, today.toEpochDay(),
                ZoneId.systemDefault()), true, ProgressText.range(monday, today.toEpochDay()));
    }

    private void renderRecords() {
        if (!askedForRecords && AppData.get().strength().cached() == null) {
            askedForRecords = true;
            RecordList.load(activity, this::renderRecords, null);
        }
        LinearLayout holder = root.findViewById(R.id.recordsSection);
        holder.removeAllViews();
        Rows.section(holder, activity.getString(R.string.records_title));
        LinearLayout group = Rows.group(holder);
        List<RecordList.Entry> records = RecordList.all(activity);
        for (RecordList.Entry record : records.subList(0, Math.min(RECORDS_SHOWN, records.size()))) {
            record.addTo(group, false);
        }
        Rows.add(group, 0, activity.getString(records.isEmpty() ? R.string.records_add : R.string.records_all),
                records.isEmpty() ? activity.getString(R.string.records_none_note) : null,
                records.isEmpty() ? null : String.valueOf(records.size()),
                () -> activity.startActivity(new Intent(activity, RecordsActivity.class)));
    }

    /** Every trained exercise with its last result, the newest first. */
    private void chooseExercise() {
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        TextView title = PageUi.text(activity, activity.getString(R.string.rd_choose_exercise_title), R.style.Text_Section);
        ViewCompat.setAccessibilityHeading(title, true);
        title.setPadding(0, 0, 0, PageUi.dp(activity, 12));
        content.addView(title);
        LinearLayout group = Rows.group(content);
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        for (LoggedExercise item : logged()) {
            LastResult last = LastResult.of(activity, item);
            View row = ExerciseRows.add(group, item.exercise, last.line, 0, () -> {
                sheet[0].dismiss();
                filters.exercise(item.exercise.getId());
                render();
                ((NestedScrollView) root.findViewById(R.id.progressScroll)).scrollTo(0, 0);
            });
            ExerciseRows.bind(row, item.exercise, last.line, last.change, 0);
        }
        sheet[0] = Sheets.show(activity, content, root.findViewById(R.id.chartExercise));
    }
}
