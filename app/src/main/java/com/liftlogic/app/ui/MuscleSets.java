package com.liftlogic.app.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.VolumeCalculator;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.views.MuscleBarsView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** One bar for every trained muscle, for a week against its target. A tap opens the exercises behind a bar. */
final class MuscleSets {
    private final BaseActivity activity;
    private final MuscleBarsView bars;
    private final MuscleBody body;
    private final View empty;
    private final Runnable changed;
    private List<MuscleGroup> shown = new ArrayList<>();
    private List<Workout> workouts = new ArrayList<>();
    private String dates = "";

    /** @param changed a workout that was opened from here was edited */
    MuscleSets(BaseActivity activity, MuscleBarsView bars, View empty, Runnable changed) {
        this.activity = activity;
        this.bars = bars;
        this.empty = empty;
        this.changed = changed;
        body = new MuscleBody(activity, bars, this::open);
        bars.setRowListener(index -> {
            if (index < shown.size()) {
                open(shown.get(index));
            }
        });
    }

    /** @param weekly true when the workouts are of one week, so the targets of a week fit */
    void show(List<Workout> workouts, boolean weekly, String dates) {
        this.workouts = workouts;
        this.dates = dates;
        Map<MuscleGroup, Double> counts = VolumeCalculator.setsPerMuscle(workouts, Long.MIN_VALUE, Long.MAX_VALUE);
        List<MuscleGroup> trained = new ArrayList<>();
        for (MuscleGroup muscle : MuscleGroup.values()) {
            if (counts.get(muscle) > 0) {
                trained.add(muscle);
            }
        }
        Collections.sort(trained, (first, second) -> Double.compare(counts.get(second), counts.get(first)));
        shown = trained;

        UserProfile profile = AppData.get().getProfile();
        List<MuscleBarsView.Bar> rows = new ArrayList<>();
        StringBuilder spoken = new StringBuilder();
        for (MuscleGroup muscle : trained) {
            VolumeCalculator.Target target = weekly ? VolumeCalculator.targetFor(muscle, profile) : null;
            rows.add(new MuscleBarsView.Bar(Labels.of(activity, muscle), counts.get(muscle).floatValue(),
                    target == null ? 0 : target.min, target == null ? 0 : target.max));
            spoken.append(Labels.of(activity, muscle)).append(' ').append(ProgressText.oneDecimal(counts.get(muscle)));
            if (target != null) {
                spoken.append(", ").append(activity.getString(R.string.rd_target_range, target.min, target.max));
            }
            spoken.append(". ");
        }
        bars.setBars(rows);
        bars.setContentDescription(spoken.toString());
        bars.setVisibility(trained.isEmpty() ? View.GONE : View.VISIBLE);
        empty.setVisibility(trained.isEmpty() ? View.VISIBLE : View.GONE);
        body.show(counts, trained, weekly);
    }

    private void open(MuscleGroup muscle) {
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        TextView title = PageUi.text(activity, Labels.of(activity, muscle), R.style.Text_CardTitle);
        ViewCompat.setAccessibilityHeading(title, true);
        content.addView(title);
        content.addView(PageUi.text(activity, dates + " · " + activity.getString(R.string.rd_muscle_rule),
                R.style.Text_Secondary));
        String parts = MuscleBody.parts(activity, muscle, workouts);
        if (parts != null) {
            content.addView(PageUi.text(activity, parts, R.style.Text_Body));
            content.addView(PageUi.text(activity, activity.getString(R.string.body_parts_note), R.style.Text_Secondary));
        }
        if (!shown.contains(muscle)) {
            content.addView(PageUi.text(activity, activity.getString(R.string.body_no_sets), R.style.Text_Body));
        }
        for (ProgressAnalytics.Contribution item : ProgressAnalytics.contributions(workouts, muscle)) {
            Rows.section(content, ExerciseWords.name(activity, item.exercise));
            LinearLayout group = Rows.group(content);
            Rows.add(group, 0, Formats.count(activity, R.plurals.planned_sets, item.sets), null,
                    activity.getString(R.string.rd_counts_as, ProgressText.oneDecimal(item.countedSets())), null);
            for (Workout workout : item.workouts) {
                WorkoutRows.add(activity, group, workout, changed);
            }
        }
        Sheets.show(activity, content, bars);
    }
}
