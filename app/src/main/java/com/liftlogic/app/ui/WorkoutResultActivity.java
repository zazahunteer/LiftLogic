package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.core.view.ViewCompat;

import com.google.android.material.button.MaterialButton;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.health.SharedWorkout;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.health.WatchReader;

import java.util.Collections;

/** Right after Finish: how it went, what changes next time, and one question that can be skipped. */
public final class WorkoutResultActivity extends PageActivity {
    private static final String EXTRA_WORKOUT = "workout_id";

    static Intent intent(Context context, String workoutId) {
        return new Intent(context, WorkoutResultActivity.class).putExtra(EXTRA_WORKOUT, workoutId);
    }

    @Override
    int title() {
        return R.string.result_title;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        View bar = findViewById(R.id.pageBar);
        if (bar == null) {
            return;
        }
        bar.setVisibility(View.VISIBLE);
        SystemBars.padBottom(bar);
        MaterialButton done = findViewById(R.id.pageAction);
        done.setText(R.string.accepted);
        done.setOnClickListener(tapped -> leave());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                leave();
            }
        });
    }

    /** Opened from the rest notification there is nothing behind this screen, so Today opens. */
    private void leave() {
        if (isTaskRoot()) {
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
    }

    private Workout workout() {
        String id = getIntent().getStringExtra(EXTRA_WORKOUT);
        for (Workout workout : AppData.get().getWorkouts()) {
            if (workout.getId().equals(id) && workout.isFinished()) {
                return workout;
            }
        }
        return null;
    }

    @Override
    void draw(LinearLayout content) {
        Workout workout = workout();
        if (workout == null) {
            // Deleted meanwhile, here or on another device.
            leave();
            return;
        }
        TextView name = PageUi.text(this, Formats.sessionName(this, workout), R.style.Text_Feature);
        ViewCompat.setAccessibilityHeading(name, true);
        content.addView(name);
        addNumbers(content, workout);
        addPulse(content, workout);
        WorkoutSummaryViews.addNews(this, content, workout);

        Rows.section(content, getString(R.string.effort_question));
        EffortScale effort = new EffortScale(this, workout.getSessionRpe() >= 1 ? workout.getSessionRpe()
                : EffortScale.NO_ANSWER);
        effort.view.setPadding(0, 0, 0, 0);
        effort.onAnswer(value -> {
            workout.rate(value, System.currentTimeMillis());
            AppData.get().saveWorkout(workout);
        });
        content.addView(effort.view);

        Rows.add(Rows.group(content), R.drawable.ic_history, getString(R.string.result_all_sets),
                getString(R.string.result_all_sets_note), null, () -> SessionSheet.show(this, workout, this::redraw, null));
    }

    /** The time, the sets and the total, side by side. */
    private void addNumbers(LinearLayout content, Workout workout) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(Rows.isCompact(this) ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(this, 12);
        content.addView(line, params);
        ProgressAnalytics.Tonnage total = ProgressAnalytics.tonnage(Collections.singletonList(workout));
        addNumber(line, getString(R.string.rd_minutes, Math.max(1, workout.getDurationSeconds() / 60)),
                getString(R.string.result_time));
        addNumber(line, String.valueOf(total.sets), getString(R.string.rd_working_sets));
        addNumber(line, ProgressText.tonnage(this, total), getString(R.string.rd_tonnage));
    }

    /** The watch may send it minutes later: then it waits in the record of the workout. */
    private void addPulse(LinearLayout content, Workout workout) {
        LinearLayout holder = PageUi.column(this);
        content.addView(holder);
        WatchReader.pulse(this, workout.getDateMillis(), SharedWorkout.end(workout), pulse -> {
            if (pulse != null && !isFinishing()) {
                Rows.add(Rows.nextGroup(holder), 0, getString(R.string.pulse_title),
                        NutritionText.source(this, pulse.origin), ActivityRows.words(this, pulse), null);
            }
        });
    }

    private void addNumber(LinearLayout line, String number, String label) {
        LinearLayout column = PageUi.column(this);
        TextView value = PageUi.text(this, number, R.style.Text_Feature);
        value.setPadding(0, 0, 0, 0);
        column.addView(value);
        TextView words = PageUi.text(this, label, R.style.Text_Caption);
        words.setPadding(0, 0, 0, 0);
        column.addView(words);
        boolean compact = line.getOrientation() == LinearLayout.VERTICAL;
        line.addView(column, new LinearLayout.LayoutParams(compact ? -1 : 0, -2, compact ? 0 : 1));
    }
}
