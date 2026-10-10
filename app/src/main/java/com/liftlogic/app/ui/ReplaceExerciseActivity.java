package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ExerciseFit;
import com.liftlogic.app.core.engine.SlotReplacement;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Replace exercise: the same flow from Plan and from a workout in progress.
 *
 * It shows the exact exercise and slot, ranks alternatives with the documented rubric of
 * {@link ExerciseFit}, offers an equipment filter for this one decision (no profile or
 * inventory), keeps search for deliberate choices, previews the candidate and asks for the
 * scope. Nothing changes until Replace is confirmed; Back or cancel leaves all as it was.
 * The data rules are those of {@link SlotReplacement}.
 */
public class ReplaceExerciseActivity extends BaseActivity {
    public static final String EXTRA_EXERCISE = "exercise_id";
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_DAY = "day";
    public static final String EXTRA_LINE = "line";
    /** Result extras for the workout screen. */
    public static final String RESULT_NEW = "new_id";
    public static final String RESULT_OLD = "old_id";
    public static final String RESULT_ORIGINAL = "original_json";
    public static final String RESULT_PROGRAM = "program_changed";

    private static final String MODE_WORKOUT = "workout";
    private static final String MODE_PLAN = "plan";
    private static final int CLOSEST_SHOWN = 8;

    private Exercise current;
    private String mode;
    private ReplaceSlot slot;
    private LinearLayout results;
    private EditText search;
    private ChipGroup equipmentGroup;
    private boolean showAllClosest;
    private boolean showOthers;

    public static Intent forWorkout(Context context, String exerciseId) {
        return new Intent(context, ReplaceExerciseActivity.class)
                .putExtra(EXTRA_EXERCISE, exerciseId).putExtra(EXTRA_MODE, MODE_WORKOUT);
    }

    public static Intent forPlan(Context context, String exerciseId, int day, int line) {
        return new Intent(context, ReplaceExerciseActivity.class).putExtra(EXTRA_EXERCISE, exerciseId)
                .putExtra(EXTRA_MODE, MODE_PLAN).putExtra(EXTRA_DAY, day).putExtra(EXTRA_LINE, line);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        current = ExerciseCatalog.byId(getIntent().getStringExtra(EXTRA_EXERCISE));
        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (current == null || (!MODE_WORKOUT.equals(mode) && !MODE_PLAN.equals(mode))) {
            finish();
            return;
        }
        slot = new ReplaceSlot(this, current, MODE_PLAN.equals(mode), getIntent().getIntExtra(EXTRA_DAY, -1),
                getIntent().getIntExtra(EXTRA_LINE, -1));
        setContentView(R.layout.activity_page);
        setUpToolbar(R.string.gx_replace_exercise, true);
        SystemBars.padBottomWithKeyboard(findViewById(R.id.pageScroll));
        LinearLayout content = findViewById(R.id.pageContent);

        renderHeader(content);
        renderFilters(content);
        results = PageUi.column(this);
        content.addView(results);
        View how = PageUi.action(this, getString(R.string.gx_how_fit_rated), false, () ->
                new MaterialAlertDialogBuilder(this).setTitle(R.string.gx_how_fit_rated)
                        .setMessage(R.string.gx_fit_rubric).setPositiveButton(R.string.ok, null).show());
        LinearLayout.LayoutParams howParams = new LinearLayout.LayoutParams(-1, -2);
        howParams.topMargin = PageUi.dp(this, 20);
        content.addView(how, howParams);
        renderResults();
    }

    private void renderHeader(LinearLayout content) {
        content.addView(PageUi.text(this, getString(R.string.gx_replacing), R.style.Text_Overline));
        TextView name = PageUi.text(this, ExerciseWords.title(this, current), R.style.Text_Feature);
        name.setPadding(0, 0, 0, PageUi.dp(this, 2));
        ViewCompat.setAccessibilityHeading(name, true);
        content.addView(name);
        String place = slot.describe();
        if (place != null) {
            content.addView(PageUi.text(this, place, R.style.Text_Secondary));
        }
        ExerciseInfo info = ExerciseLibrary.of(current.getId());
        if (info != null) {
            content.addView(PageUi.text(this, getString(R.string.gx_slot_targets, Labels.of(this, info.pattern),
                    ExerciseContent.names(info.getPrimary(), this)), R.style.Text_Secondary));
        }
        Workout workout = MODE_WORKOUT.equals(mode) ? AppData.get().activeWorkout() : null;
        if (workout != null && !workout.allSetsOf(current.getId()).isEmpty()) {
            int sets = workout.setsOf(current.getId()).size();
            content.addView(PageUi.text(this, getString(R.string.gx_slot_logged, ExerciseWords.name(this, current),
                    getResources().getQuantityString(R.plurals.planned_sets, sets, sets)), R.style.Text_Body));
        }
    }

    private void renderFilters(LinearLayout content) {
        Rows.section(content, getString(R.string.gx_equipment_filter));
        equipmentGroup = new ChipGroup(this);
        CompoundButton.OnCheckedChangeListener changed = (chip, checked) -> {
            if (checked && chip.getTag() == null) {
                // "Any" clears the others.
                for (int i = 1; i < equipmentGroup.getChildCount(); i++) {
                    ((CompoundButton) equipmentGroup.getChildAt(i)).setChecked(false);
                }
            } else if (checked) {
                ((CompoundButton) equipmentGroup.getChildAt(0)).setChecked(false);
            }
            showAllClosest = false;
            renderResults();
        };
        Chips.add(equipmentGroup, getString(R.string.gx_any_equipment), null, true).setOnCheckedChangeListener(changed);
        for (Equipment item : Equipment.values()) {
            Chips.add(equipmentGroup, Labels.of(this, item), item, false).setOnCheckedChangeListener(changed);
        }
        // One scrolling line, so the filter doesn't push the candidates off the first screen.
        equipmentGroup.setSingleLine(true);
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.addView(equipmentGroup);
        content.addView(chipScroll);

        TextInputLayout box = new TextInputLayout(this);
        box.setHint(getString(R.string.gx_search_exercises));
        search = new TextInputEditText(box.getContext());
        search.setSingleLine(true);
        box.addView(search);
        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(-1, -2);
        boxParams.topMargin = PageUi.dp(this, 12);
        content.addView(box, boxParams);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable text) {
                renderResults();
            }
        });
    }

    private Set<Equipment> chosenEquipment() {
        Set<Equipment> chosen = EnumSet.noneOf(Equipment.class);
        for (Object tag : Chips.checkedTags(equipmentGroup)) {
            if (tag instanceof Equipment) {
                chosen.add((Equipment) tag);
            }
        }
        return chosen;
    }

    private void renderResults() {
        results.removeAllViews();
        Set<Equipment> equipment = chosenEquipment();
        Set<String> blocked = slot.blocked();
        List<ExerciseFit.Candidate> ranked = withoutPainFirst(ExerciseFit.rankFor(current, blocked, equipment));
        String query = search.getText().toString().trim();
        if (!query.isEmpty()) {
            renderSearch(query, ranked, blocked, equipment);
            return;
        }
        List<ExerciseFit.Candidate> closest = new ArrayList<>();
        List<ExerciseFit.Candidate> others = new ArrayList<>();
        for (ExerciseFit.Candidate candidate : ranked) {
            (candidate.label == ExerciseFit.Label.DIFFERENT_PATTERN ? others : closest).add(candidate);
        }
        if (closest.isEmpty() && others.isEmpty()) {
            emptyState();
            return;
        }
        if (!closest.isEmpty()) {
            Rows.section(results, getString(R.string.gx_closest));
            LinearLayout group = Rows.group(results);
            int shown = showAllClosest ? closest.size() : Math.min(CLOSEST_SHOWN, closest.size());
            for (int i = 0; i < shown; i++) {
                addCandidate(group, closest.get(i));
            }
            if (shown < closest.size()) {
                Rows.add(group, 0, getString(R.string.gx_show_more, closest.size() - shown), null, null, () -> {
                    showAllClosest = true;
                    renderResults();
                });
            }
        }
        if (!others.isEmpty()) {
            Rows.section(results, getString(R.string.gx_other_options));
            LinearLayout group = Rows.group(results);
            if (showOthers) {
                for (ExerciseFit.Candidate candidate : others) {
                    addCandidate(group, candidate);
                }
            } else {
                Rows.add(group, 0, getString(R.string.gx_show_more, others.size()), null, null, () -> {
                    showOthers = true;
                    renderResults();
                });
            }
        }
    }

    /** The ranking stays, but exercises that load a place that hurts today go to the end. */
    private List<ExerciseFit.Candidate> withoutPainFirst(List<ExerciseFit.Candidate> ranked) {
        List<ExerciseFit.Candidate> free = new ArrayList<>();
        List<ExerciseFit.Candidate> marked = new ArrayList<>();
        for (ExerciseFit.Candidate candidate : ranked) {
            (painMark(candidate.exercise) == null ? free : marked).add(candidate);
        }
        free.addAll(marked);
        return free;
    }

    /** Only for a workout: a plan is written for weeks, not for today's pain. */
    private String painMark(Exercise exercise) {
        return MODE_WORKOUT.equals(mode)
                ? PainText.mark(this, exercise, AppData.get().getReadiness().painAreas) : null;
    }

    private void renderSearch(String query, List<ExerciseFit.Candidate> ranked, Set<String> blocked,
                              Set<Equipment> equipment) {
        LinearLayout group = Rows.newGroup(this);
        int count = 0;
        Set<String> listed = new HashSet<>();
        for (ExerciseFit.Candidate candidate : ranked) {
            if (ExerciseWords.matches(this, candidate.exercise, query)) {
                addCandidate(group, candidate);
                listed.add(candidate.exercise.getId());
                count++;
            }
        }
        // The user's own exercises have no documented facts, so they are found only by search.
        for (Exercise exercise : ExerciseCatalog.all()) {
            if (listed.contains(exercise.getId()) || blocked.contains(exercise.getId())
                    || exercise.getId().equals(current.getId()) || ExerciseLibrary.of(exercise.getId()) != null) {
                continue;
            }
            if ((equipment.isEmpty() || equipment.contains(exercise.getEquipment()))
                    && ExerciseWords.matches(this, exercise, query)) {
                group.addView(ExerciseRows.create(group, exercise, null, () -> ReplacePreview.show(this, slot, exercise, null)));
                count++;
            }
        }
        if (count == 0) {
            emptyState();
        } else {
            results.addView(group);
        }
    }

    private void emptyState() {
        results.addView(PageUi.text(this, getString(R.string.gx_no_candidates), R.style.Text_Secondary));
        results.addView(PageUi.action(this, getString(R.string.gx_clear_filters), false, () -> {
            search.setText("");
            ((CompoundButton) equipmentGroup.getChildAt(0)).setChecked(true);
        }));
    }

    private void addCandidate(LinearLayout group, ExerciseFit.Candidate candidate) {
        String pain = painMark(candidate.exercise);
        group.addView(ExerciseRows.create(group, candidate.exercise,
                pain != null ? pain : ExerciseRows.candidateLine(this, candidate),
                () -> ReplacePreview.show(this, slot, candidate.exercise, candidate)));
    }
}
