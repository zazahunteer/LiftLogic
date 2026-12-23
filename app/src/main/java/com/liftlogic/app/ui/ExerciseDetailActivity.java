package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.core.widget.NestedScrollView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;

/**
 * One exercise, in the same order wherever it was opened from: the pictures, the
 * steps, the muscles and the user's results. Coming from Progress the results are
 * open and on screen. Closing it returns to the same place: the workout, its timer
 * and any typed values are not touched.
 */
public class ExerciseDetailActivity extends BaseActivity {
    public static final String EXTRA_EXERCISE = "exercise_id";
    public static final String EXTRA_ENTRY = "entry";

    public static final String ENTRY_PROGRESS = "progress";
    public static final String ENTRY_WORKOUT = "workout";
    public static final String ENTRY_PICKER = "picker";
    /** Opened from the exercise library: browsing only, no plan action. */
    public static final String ENTRY_LIBRARY = "library";

    private static final String KEY_RESULTS_OPEN = "results_open";

    private Exercise exercise;
    private String entry;
    private ExerciseResults results;

    public static Intent intent(Context context, String exerciseId, String entry) {
        return new Intent(context, ExerciseDetailActivity.class)
                .putExtra(EXTRA_EXERCISE, exerciseId).putExtra(EXTRA_ENTRY, entry);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        exercise = ExerciseCatalog.byId(getIntent().getStringExtra(EXTRA_EXERCISE));
        if (exercise == null) {
            finish();
            return;
        }
        entry = getIntent().getStringExtra(EXTRA_ENTRY);
        setContentView(R.layout.activity_exercise_detail);
        setUpToolbar(R.string.rd_exercise, true);
        padBottom(R.id.detailBar);
        SystemBars.padBottom(findViewById(R.id.detailScroll));

        TextView name = findViewById(R.id.detailName);
        name.setText(ExerciseWords.title(this, exercise));
        ((TextView) findViewById(R.id.detailMeta)).setText(ExerciseContent.meta(this, exercise));
        bindToolbarTitle(name);

        bindFacts();
        bindAction();

        boolean wantsResults = ENTRY_PROGRESS.equals(entry);
        results = new ExerciseResults(this, exercise,
                savedInstanceState == null ? wantsResults : savedInstanceState.getBoolean(KEY_RESULTS_OPEN));
        if (wantsResults && savedInstanceState == null) {
            results.scrollTo();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(KEY_RESULTS_OPEN, results != null && results.isOpen());
    }

    @Override
    protected void onResume() {
        // Before the message of the last screen, which stands above this bar.
        if (exercise != null) {
            bindAction();
        }
        super.onResume();
        if (exercise != null) {
            results.render();
        }
    }

    @Override
    void onRestored() {
        bindAction();
    }

    @Override
    protected View snackbarAnchor() {
        return findViewById(R.id.detailBar);
    }

    /**
     * The toolbar stays empty while the big name is on screen, so the name is not announced
     * twice; once it scrolls away the toolbar takes it over as a small contextual title.
     */
    private void bindToolbarTitle(TextView name) {
        ActionBar bar = getSupportActionBar();
        if (bar == null) {
            return;
        }
        bar.setTitle("");
        NestedScrollView scroll = findViewById(R.id.detailScroll);
        scroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (view, x, y, oldX, oldY) -> {
                    boolean hidden = y > name.getBottom();
                    CharSequence wanted = hidden ? ExerciseWords.name(this, exercise) : "";
                    if (!TextUtils.equals(bar.getTitle(), wanted)) {
                        bar.setTitle(wanted);
                    }
                });
    }

    /**
     * The shared exercise content in reading order: the pictures, the steps with everything
     * else about the technique behind one line, the muscles.
     */
    private void bindFacts() {
        LinearLayout facts = findViewById(R.id.factsSection);
        ExerciseContent.addStage(facts, exercise);
        ExerciseContent.addSteps(facts, exercise);
        ExerciseContent.addNotes(facts, exercise);
        ExerciseNote.addSection(this, facts, exercise);
        ExerciseContent.addMuscles(facts, exercise);
    }

    private void bindAction() {
        View bar = findViewById(R.id.detailBar);
        Button action = findViewById(R.id.detailAction);
        if (ENTRY_PICKER.equals(entry)) {
            bar.setVisibility(View.VISIBLE);
            action.setText(R.string.rd_select_exercise);
            action.setOnClickListener(view -> {
                setResult(RESULT_OK, new Intent().putExtra(ExerciseLibraryActivity.EXTRA_EXERCISE_ID, exercise.getId()));
                finish();
            });
        }
    }
}
