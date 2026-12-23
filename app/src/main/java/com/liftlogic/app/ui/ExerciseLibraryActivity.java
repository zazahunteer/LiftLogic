package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ExerciseFit;
import com.liftlogic.app.core.engine.LibraryFilter;
import com.liftlogic.app.core.model.BodyGroup;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleRegion;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The exercise library: a search field, one row of body parts and a list with pictures. The other
 * filters (one muscle, equipment, movement) are in a sheet ({@link LibraryFilterSheet}).
 * <p>
 * Browsing never changes a plan. In pick mode a tap on a row chooses the exercise, or marks several
 * that are added with one button. The picture opens the technique without leaving the list.
 */
public class ExerciseLibraryActivity extends BaseActivity implements LibraryList.Callbacks {
    /** The id that comes back when one exercise was picked. */
    public static final String EXTRA_EXERCISE_ID = "exercise_id";
    /** The ids that come back when several could be picked. */
    public static final String EXTRA_EXERCISE_IDS = "exercise_ids";
    private static final String EXTRA_MODE = "mode";
    private static final String EXTRA_TITLE = "title";
    private static final String EXTRA_TAKEN = "taken";
    private static final String EXTRA_TAKEN_NOTE = "taken_note";
    private static final String PREFS = "library_filters";
    private static final String KEY_FILTER = "filter";
    private static final String KEY_GROUP = "group";
    private static final String KEY_CHOSEN = "chosen";

    private enum Mode {BROWSE, ONE, SEVERAL}

    private Mode mode;
    private EditText search;
    private MaterialButton filtersButton;
    private ChipGroup groups;
    private ChipGroup applied;
    private RecyclerView list;
    private final LibraryList adapter = new LibraryList(this);
    private LibraryFilter filter = new LibraryFilter();
    /** The chosen part of the body, or null for all. */
    private BodyGroup group;
    /** In the order they were tapped. */
    private final Set<String> chosen = new LinkedHashSet<>();
    private final Set<String> taken = new HashSet<>();

    /** The details screen can choose the exercise too. */
    private final ActivityResultLauncher<Intent> details = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    choose(result.getData().getStringExtra(EXTRA_EXERCISE_ID), true);
                }
            });

    public static Intent browse(Context context) {
        return new Intent(context, ExerciseLibraryActivity.class);
    }

    /** One tap picks one exercise. It comes back as {@link #EXTRA_EXERCISE_ID}. */
    public static Intent pick(Context context) {
        return browse(context).putExtra(EXTRA_MODE, Mode.ONE.name());
    }

    /**
     * Adds as many as the user marks, whichever way they leave. They come back as {@link #EXTRA_EXERCISE_IDS}.
     *
     * @param taken     ids that are there already
     * @param takenNote what their row says about it
     */
    static Intent several(Context context, @StringRes int title, Collection<String> taken, @StringRes int takenNote) {
        return browse(context).putExtra(EXTRA_MODE, Mode.SEVERAL.name()).putExtra(EXTRA_TITLE, title)
                .putStringArrayListExtra(EXTRA_TAKEN, new ArrayList<>(taken)).putExtra(EXTRA_TAKEN_NOTE, takenNote);
    }

    /** What {@link #several} brought back, never null. */
    static List<String> idsOf(Intent data) {
        List<String> ids = data == null ? null : data.getStringArrayListExtra(EXTRA_EXERCISE_IDS);
        return ids == null ? new ArrayList<>() : ids;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        String wanted = getIntent().getStringExtra(EXTRA_MODE);
        mode = wanted == null ? Mode.BROWSE : Mode.valueOf(wanted);
        if (getIntent().hasExtra(EXTRA_TAKEN)) {
            taken.addAll(getIntent().getStringArrayListExtra(EXTRA_TAKEN));
        }
        setContentView(R.layout.activity_exercise_library);
        setUpToolbar(getIntent().getIntExtra(EXTRA_TITLE,
                mode == Mode.BROWSE ? R.string.gx_library : R.string.title_pick_exercise), true);
        search = findViewById(R.id.librarySearch);
        filtersButton = findViewById(R.id.libraryFilters);
        groups = findViewById(R.id.libraryGroups);
        applied = findViewById(R.id.libraryApplied);
        list = findViewById(R.id.libraryList);
        SystemBars.padBottomWithKeyboard(mode == Mode.SEVERAL ? findViewById(R.id.libraryBar) : list);
        LibraryFilterSheet.placeButton(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        DividerItemDecoration divider = new DividerItemDecoration(this, DividerItemDecoration.VERTICAL);
        divider.setDrawable(getDrawable(R.drawable.divider_row));
        list.addItemDecoration(divider);

        restore(savedInstanceState);
        addGroups();
        filtersButton.setOnClickListener(view -> LibraryFilterSheet.show(this, filter, query(), changed -> {
            filter = changed;
            renderFromTop();
        }));
        listenToSearch();
        findViewById(R.id.libraryAdd).setOnClickListener(view -> finish());
        render();
    }

    private void listenToSearch() {
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
                if (text.length() == 0 && after > 0 && group != null) {
                    // A name is searched in the whole library. The row can narrow it down again.
                    group = null;
                    ((Chip) groups.getChildAt(0)).setChecked(true);
                }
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

    private String query() {
        return search.getText().toString().trim();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_FILTER, filter.encode());
        outState.putString(KEY_GROUP, group == null ? null : group.name());
        outState.putStringArrayList(KEY_CHOSEN, new ArrayList<>(chosen));
    }

    @Override
    protected void onPause() {
        if (mode == Mode.BROWSE) {
            // Only deliberate choices are kept for the next visit. Picking always starts with everything.
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_FILTER, filter.encode())
                    .putString(KEY_GROUP, group == null ? null : group.name()).apply();
        }
        super.onPause();
    }

    private void restore(Bundle saved) {
        if (saved != null) {
            filter = LibraryFilter.decode(saved.getString(KEY_FILTER));
            group = BodyGroup.fromName(saved.getString(KEY_GROUP));
            chosen.addAll(saved.getStringArrayList(KEY_CHOSEN));
            keepChosen();
        } else if (mode == Mode.BROWSE) {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            filter = LibraryFilter.decode(prefs.getString(KEY_FILTER, null));
            group = BodyGroup.fromName(prefs.getString(KEY_GROUP, null));
        }
    }

    private void addGroups() {
        addGroup(getString(R.string.all_muscles), null);
        for (BodyGroup part : BodyGroup.values()) {
            addGroup(Labels.of(this, part), part);
        }
    }

    private void addGroup(String name, BodyGroup part) {
        Chip chip = (Chip) LayoutInflater.from(this).inflate(R.layout.item_chip, groups, false);
        chip.setId(View.generateViewId());
        chip.setText(name);
        chip.setChecked(part == group);
        chip.setOnClickListener(tapped -> {
            group = part;
            renderFromTop();
        });
        groups.addView(chip);
    }

    private void renderFromTop() {
        render();
        list.scrollToPosition(0);
    }

    private void render() {
        renderFilters();
        String query = query();
        boolean plain = query.isEmpty() && filter.isEmpty();
        List<Exercise> shown = plain ? new ArrayList<>(ExerciseCatalog.all())
                : filter.apply(ExerciseCatalog.all(), exercise -> ExerciseWords.matches(this, exercise, query));
        shown.removeIf(exercise -> group != null && BodyGroup.of(exercise) != group);
        MuscleRegion only = filter.regions.size() == 1 ? filter.regions.iterator().next() : null;
        List<LibraryList.Item> items = new ArrayList<>();
        if (plain && group == null) {
            for (BodyGroup part : BodyGroup.values()) {
                items.add(LibraryList.Item.heading(Labels.of(this, part)));
                for (Exercise exercise : shown) {
                    if (BodyGroup.of(exercise) == part) {
                        items.add(LibraryList.Item.row(exercise, null));
                    }
                }
            }
        } else {
            for (Exercise exercise : shown) {
                items.add(LibraryList.Item.row(exercise, only == null ? null : getString(R.string.gx_rating_line,
                        ExerciseRows.goalFit(this, ExerciseFit.forRegion(exercise, only)),
                        getString(R.string.gx_for_region, Labels.small(Labels.of(this, only))))));
            }
            if (shown.isEmpty()) {
                items.add(LibraryList.Item.empty());
            } else if (only != null) {
                items.add(LibraryList.Item.footer());
            }
        }
        ((TextView) findViewById(R.id.libraryCount)).setText(
                getResources().getQuantityString(R.plurals.gx_result_count, shown.size(), shown.size()));
        adapter.show(items);
        renderBar();
    }

    private void renderBar() {
        findViewById(R.id.libraryBar).setVisibility(chosen.isEmpty() ? View.GONE : View.VISIBLE);
        ((Button) findViewById(R.id.libraryAdd)).setText(
                getResources().getQuantityString(R.plurals.library_add, chosen.size(), chosen.size()));
        // The list ends above the system bar only while there is no button under it.
        list.setClipToPadding(!chosen.isEmpty());
    }

    private void renderFilters() {
        int applies = filter.size();
        filtersButton.setText(applies == 0 ? getString(R.string.gx_filters)
                : getString(R.string.gx_filters_active, applies));
        filtersButton.setContentDescription(applies == 0 ? getString(R.string.gx_filters)
                : getResources().getQuantityString(R.plurals.gx_filters_applied, applies, applies));
        applied.removeAllViews();
        findViewById(R.id.libraryAppliedStrip).setVisibility(applies == 0 ? View.GONE : View.VISIBLE);
        for (MuscleRegion region : filter.regions) {
            addApplied(Labels.of(this, region), () -> filter.regions.remove(region));
        }
        for (Equipment item : filter.equipment) {
            addApplied(Labels.of(this, item), () -> filter.equipment.remove(item));
        }
        for (MovementPattern pattern : filter.patterns) {
            addApplied(Labels.of(this, pattern), () -> filter.patterns.remove(pattern));
        }
    }

    private void addApplied(String label, Runnable remove) {
        Chip chip = (Chip) LayoutInflater.from(this).inflate(R.layout.item_chip, applied, false);
        chip.setCheckable(false);
        chip.setText(label);
        chip.setCloseIconVisible(true);
        chip.setCloseIconResource(R.drawable.ic_close);
        chip.setCloseIconContentDescription(getString(R.string.gx_remove_filter, label));
        View.OnClickListener takeOff = view -> {
            remove.run();
            render();
        };
        chip.setOnCloseIconClickListener(takeOff);
        chip.setOnClickListener(takeOff);
        applied.addView(chip);
    }

    @Override
    public void onExercise(Exercise exercise) {
        if (mode == Mode.BROWSE) {
            startActivity(ExerciseDetailActivity.intent(this, exercise.getId(), ExerciseDetailActivity.ENTRY_LIBRARY));
        } else if (taken(exercise) == null) {
            choose(exercise.getId(), !chosen.contains(exercise.getId()));
        }
    }

    private void choose(String id, boolean add) {
        if (id == null || taken.contains(id)) {
            return;
        }
        if (mode == Mode.ONE) {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_EXERCISE_ID, id));
            finish();
            return;
        }
        if (add) {
            chosen.add(id);
        } else {
            chosen.remove(id);
        }
        keepChosen();
        adapter.notifyDataSetChanged();
        renderBar();
    }

    /** A mark counts at once: the button, Back and the gesture all bring the same exercises back. */
    private void keepChosen() {
        setResult(RESULT_OK, new Intent().putStringArrayListExtra(EXTRA_EXERCISE_IDS, new ArrayList<>(chosen)));
    }

    @Override
    public void onPicture(Exercise exercise) {
        TechniqueSheet.show(this, exercise, () -> details.launch(ExerciseDetailActivity.intent(this,
                exercise.getId(), ExerciseDetailActivity.ENTRY_PICKER)));
    }

    @Override
    public void onClear() {
        filter.clear();
        group = null;
        ((Chip) groups.getChildAt(0)).setChecked(true);
        search.setText("");
        renderFromTop();
    }

    @Override
    public int sign(Exercise exercise) {
        return mode == Mode.BROWSE ? R.drawable.ic_chevron_right
                : taken.contains(exercise.getId()) || isChosen(exercise) ? R.drawable.ic_check : R.drawable.ic_add;
    }

    @Override
    public String taken(Exercise exercise) {
        return taken.contains(exercise.getId())
                ? getString(getIntent().getIntExtra(EXTRA_TAKEN_NOTE, R.string.library_chosen)) : null;
    }

    @Override
    public boolean isPicking() {
        return mode != Mode.BROWSE;
    }

    @Override
    public boolean isChosen(Exercise exercise) {
        return chosen.contains(exercise.getId());
    }
}
