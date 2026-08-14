package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import com.google.gson.Gson;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.util.ArrayList;
import java.util.List;

/**
 * One day of the plan, and everything about it in one place: the order by dragging, the sets, reps and rest
 * with minus and plus, replacing, removing with Undo and adding from the library. Every change is saved at once.
 */
public final class PlanDayActivity extends BaseActivity {
    static final String EXTRA_DAY = "day";
    /** The exercise that is open when the screen starts. */
    static final String EXTRA_LINE = "line";
    private static final String STATE_OPEN = "open";
    private static final int NEW_LINE_SETS = 3;
    /** Several quick taps on plus are one change of the plan. */
    private static final int SAVE_AFTER_MILLIS = 700;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable save = this::saveNow;
    private int dayIndex;
    private RecyclerView list;
    private PlanDayList adapter;
    /** The plan before the changes that are not saved yet. */
    private List<DayPlan> before;
    private boolean unsaved;

    private final ActivityResultLauncher<Intent> library = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> add(ExerciseLibraryActivity.idsOf(result.getData())));

    private final ActivityResultLauncher<Intent> replacer = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    replaced(result.getData());
                }
            });

    static Intent intent(Context context, int day) {
        return new Intent(context, PlanDayActivity.class).putExtra(EXTRA_DAY, day);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireData()) {
            return;
        }
        dayIndex = getIntent().getIntExtra(EXTRA_DAY, 0);
        if (day() == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_plan_day);
        setUpToolbar(R.string.title_plan_day, true);
        // The name of the day is the big title of the list.
        getSupportActionBar().setDisplayShowTitleEnabled(false);
        padBottom(R.id.dayBar);
        list = findViewById(R.id.dayList);
        list.setLayoutManager(new LinearLayoutManager(this));
        ((SimpleItemAnimator) list.getItemAnimator()).setSupportsChangeAnimations(false);
        adapter = new PlanDayList(this, state != null ? state.getInt(STATE_OPEN, -1)
                : getIntent().getIntExtra(EXTRA_LINE, -1));
        list.setAdapter(adapter);
        adapter.dragOn(list);
        findViewById(R.id.dayAdd).setOnClickListener(tapped -> library.launch(ExerciseLibraryActivity.several(this,
                R.string.add_exercise, ids(), R.string.plan_day_has_it)));
        findViewById(R.id.dayDone).setOnClickListener(tapped -> finish());
        if (adapter.open() > 0) {
            // The heading is the first row of the list.
            list.scrollToPosition(adapter.open() + 1);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (adapter != null) {
            out.putInt(STATE_OPEN, adapter.open());
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        AppData.get().beginEditing();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter == null) {
            return;
        }
        if (day() == null) {
            // The plan became shorter while another screen was open.
            finish();
            return;
        }
        before = AppData.get().plans().copy();
        redraw();
    }

    @Override
    protected void onPause() {
        saveNow();
        super.onPause();
    }

    @Override
    protected void onStop() {
        AppData.get().endEditing();
        super.onStop();
    }

    @Override
    protected View snackbarAnchor() {
        return findViewById(R.id.dayBar);
    }

    /** Read every time: a sync or an undo can replace the plan. */
    DayPlan day() {
        UserProfile profile = AppData.get().getProfile();
        return profile == null || dayIndex < 0 || dayIndex >= profile.getPlan().size() ? null
                : profile.getPlan().get(dayIndex);
    }

    int dayIndex() {
        return dayIndex;
    }

    private List<String> ids() {
        List<String> ids = new ArrayList<>();
        for (PlannedExercise line : day().getExercises()) {
            ids.add(line.getExerciseId());
        }
        return ids;
    }

    void redraw() {
        adapter.refresh();
    }

    void openMore() {
        adapter.openMore();
    }

    /** A number was changed. It is on the screen already and is stored a moment later. */
    void edited() {
        unsaved = true;
        adapter.numbersChanged();
        handler.removeCallbacks(save);
        handler.postDelayed(save, SAVE_AFTER_MILLIS);
    }

    private void saveNow() {
        handler.removeCallbacks(save);
        if (unsaved) {
            unsaved = false;
            AppData.get().plans().saveEdit(before);
            before = AppData.get().plans().copy();
        }
    }

    private void add(List<String> chosen) {
        DayPlan day = day();
        if (chosen.isEmpty() || day == null) {
            return;
        }
        List<DayPlan> old = AppData.get().plans().copy();
        for (String id : chosen) {
            Exercise exercise = ExerciseCatalog.byId(id);
            if (exercise == null || ids().contains(id)) {
                continue;
            }
            PlannedExercise line = new PlannedExercise(id, NEW_LINE_SETS);
            line.setRepsMin(exercise.getMinReps());
            line.setRepsMax(exercise.getMaxReps());
            day.getExercises().add(line);
        }
        AppData.get().plans().saveEdit(old);
        adapter.show(-1);
        // The answer of the library comes before the screen is shown again.
        list.post(() -> list.smoothScrollToPosition(day.getExercises().size()));
    }

    void replace(int line) {
        saveNow();
        replacer.launch(ReplaceExerciseActivity.forPlan(this, day().getExercises().get(line).getExerciseId(), dayIndex,
                line));
    }

    private void replaced(Intent data) {
        int line = data.getIntExtra(ReplaceExerciseActivity.EXTRA_LINE, -1);
        String replacementId = data.getStringExtra(ReplaceExerciseActivity.RESULT_NEW);
        PlannedExercise original = new Gson().fromJson(data.getStringExtra(ReplaceExerciseActivity.RESULT_ORIGINAL),
                PlannedExercise.class);
        Feedback.undo(this, getString(R.string.plan_exercise_replaced), () -> {
            if (AppData.get().plans().swapBack(dayIndex, line, replacementId, original)) {
                before = AppData.get().plans().copy();
                redraw();
            } else {
                showMessage(R.string.gx_undo_unavailable);
            }
        });
    }

    void remove(int line) {
        saveNow();
        PlannedExercise removed = day().getExercises().remove(line);
        AppData.get().plans().saveEdit(before);
        before = AppData.get().plans().copy();
        adapter.show(-1);
        Feedback.undo(this, getString(R.string.plan_exercise_removed), () -> {
            AppData.get().plans().putBack(dayIndex, line, removed);
            before = AppData.get().plans().copy();
            redraw();
        });
    }
}
