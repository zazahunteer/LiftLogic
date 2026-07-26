package com.liftlogic.app.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressAnalytics;
import com.liftlogic.app.core.engine.ProgressAnalytics.LoggedExercise;
import com.liftlogic.app.core.engine.ProgressAnalytics.Range;
import com.liftlogic.app.core.engine.ProgressAnalytics.SessionResult;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProgressFilters;
import com.liftlogic.app.ui.views.SparklineView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Every exercise that was ever logged, the newest first: the last result and a small line of the period. */
public final class LoggedExercisesActivity extends BaseActivity {
    private EditText search;
    /** Older workouts may arrive while the list is open. */
    private final Runnable historyChanged = this::render;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_logged_exercises);
        setUpToolbar(R.string.all_exercises, true);
        SystemBars.padBottomWithKeyboard(findViewById(R.id.pageScroll));
        search = findViewById(R.id.exerciseSearch);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                render();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        AppData.get().observe(historyChanged);
    }

    @Override
    protected void onStop() {
        AppData.get().unobserve(historyChanged);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        if (search == null) {
            return;
        }
        LinearLayout holder = findViewById(R.id.exerciseRows);
        holder.removeAllViews();
        LinearLayout group = Rows.group(holder);
        List<Workout> finished = AppData.get().finishedWorkouts();
        ZoneId zone = ZoneId.systemDefault();
        Range range = ProgressAnalytics.range(new ProgressFilters(this).period(), LocalDate.now().toEpochDay(), finished,
                zone);
        for (LoggedExercise item : ProgressAnalytics.loggedExercises(finished, zone)) {
            if (ExerciseWords.matches(this, item.exercise, search.getText().toString())) {
                group.addView(row(group, item, range));
            }
        }
        findViewById(R.id.exerciseNoMatch).setVisibility(group.getChildCount() > 0 ? View.GONE : View.VISIBLE);
    }

    private View row(LinearLayout group, LoggedExercise item, Range range) {
        LastResult last = LastResult.of(this, item);
        View row = getLayoutInflater().inflate(R.layout.item_logged_exercise, group, false);
        ExerciseRows.bind(row, item.exercise, last.line, last.change, R.drawable.ic_chevron_right);
        List<Float> values = new ArrayList<>();
        for (SessionResult result : last.results) {
            if (range.contains(result.day)) {
                values.add((float) result.value);
            }
        }
        SparklineView line = row.findViewById(R.id.loggedSpark);
        line.setVisibility(values.size() > 1 ? View.VISIBLE : View.GONE);
        line.setValues(values);
        row.setOnClickListener(view -> startActivity(ExerciseDetailActivity.intent(this, item.exercise.getId(),
                ExerciseDetailActivity.ENTRY_PROGRESS)));
        return row;
    }
}
