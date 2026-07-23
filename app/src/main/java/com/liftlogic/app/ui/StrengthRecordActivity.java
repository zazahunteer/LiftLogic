package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.LoadConvention;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.StrengthRecord;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.ui.views.SegmentedView;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Adds or edits one manual strength record. Only controls that fit the chosen exercise are
 * shown: weight per dumbbell for dumbbells, added load for body-weight movements, a machine
 * label for machines, and no 1RM or starting load where there is no external load.
 *
 * Errors are written next to the field and focus it; the typed values stay. The record is
 * confirmed only after it is committed on the device, and a repeated Save writes the same
 * document. Deleting removes only this record. Nothing here touches a workout.
 */
public class StrengthRecordActivity extends BaseActivity {
    private static final String EXTRA_ID = "record_id";
    private static final String STATE_EXERCISE = "exercise";
    private static final String STATE_TYPE = "type";
    private static final String STATE_DAY = "day";
    private static final StrengthRecord.Type[] TYPES = {StrengthRecord.Type.BEST_SET,
            StrengthRecord.Type.ACTUAL_ONE_REP_MAX, StrengthRecord.Type.STARTING_LOAD};

    private StrengthRecord record;
    private boolean isNew;
    private String exerciseId;
    private StrengthRecord.Type type = StrengthRecord.Type.BEST_SET;
    private long epochDay;

    private View exerciseRow;
    private TextView exerciseError;
    private View typeHeading;
    private SegmentedView typeSelector;
    private TextView typeHint;
    private TextView dateValue;
    private TextView dateError;
    private TextInputLayout weightBox;
    private EditText weight;
    private TextInputLayout repsBox;
    private EditText reps;
    private TextInputLayout machineBox;
    private EditText machine;
    private EditText note;
    private LinearLayout extraActions;
    private boolean saving;
    private String initialState;

    private final ActivityResultLauncher<Intent> chooseExercise = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String id = result.getData().getStringExtra(ExerciseLibraryActivity.EXTRA_EXERCISE_ID);
                    if (id != null && ExerciseCatalog.byId(id) != null) {
                        exerciseId = id;
                        exerciseError.setVisibility(View.GONE);
                        bindExercise();
                    }
                }
            });

    public static Intent create(Context context) {
        return new Intent(context, StrengthRecordActivity.class);
    }

    public static Intent edit(Context context, String recordId) {
        return new Intent(context, StrengthRecordActivity.class).putExtra(EXTRA_ID, recordId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        record = find(getIntent().getStringExtra(EXTRA_ID));
        isNew = record == null;
        if (isNew) {
            record = new StrengthRecord();
            epochDay = LocalDate.now().toEpochDay();
        } else {
            exerciseId = record.getExerciseId();
            type = record.typeOrDefault();
            epochDay = record.getEpochDay();
        }
        if (savedInstanceState != null) {
            exerciseId = savedInstanceState.getString(STATE_EXERCISE, exerciseId);
            type = StrengthRecord.Type.valueOf(savedInstanceState.getString(STATE_TYPE, type.name()));
            epochDay = savedInstanceState.getLong(STATE_DAY, epochDay);
        }
        setContentView(R.layout.activity_page);
        setUpToolbar(isNew ? R.string.gx_add_record : R.string.gx_records, true);
        SystemBars.padBottomWithKeyboard(findViewById(R.id.pageBar));
        build();
        if (!isNew && savedInstanceState == null) {
            fillFrom(record);
        }
        bindExercise();
        initialState = state();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                confirmLeave();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_EXERCISE, exerciseId);
        out.putString(STATE_TYPE, type.name());
        out.putLong(STATE_DAY, epochDay);
    }

    @Override
    protected View snackbarAnchor() {
        return findViewById(R.id.pageBar);
    }

    private static StrengthRecord find(String id) {
        List<StrengthRecord> records = AppData.get().strength().cached();
        if (id == null || records == null) {
            return null;
        }
        for (StrengthRecord candidate : records) {
            if (id.equals(candidate.getId())) {
                return candidate;
            }
        }
        return null;
    }

    private void build() {
        LinearLayout content = findViewById(R.id.pageContent);
        Rows.section(content, getString(R.string.gx_record_exercise));
        LinearLayout exerciseGroup = Rows.group(content);
        exerciseRow = Rows.add(exerciseGroup, 0, getString(R.string.gx_choose_exercise), null, null,
                () -> chooseExercise.launch(ExerciseLibraryActivity.pick(this)));
        exerciseError = errorLine(content);

        typeHeading = Rows.section(content, getString(R.string.gx_record_type));
        typeSelector = new SegmentedView(this);
        typeSelector.setOptions(Arrays.asList(getString(R.string.gx_type_best_set),
                getString(R.string.gx_type_one_rm), getString(R.string.gx_type_starting_load)));
        typeSelector.setListener(index -> {
            type = TYPES[index];
            bindType();
        });
        content.addView(typeSelector);
        typeHint = PageUi.text(this, "", R.style.Text_Secondary);
        content.addView(typeHint);

        Rows.section(content, getString(R.string.gx_record_date));
        LinearLayout dateGroup = Rows.group(content);
        View dateRow = Rows.add(dateGroup, R.drawable.ic_calendar, getString(R.string.gx_record_date), null, " ", this::pickDate);
        dateValue = dateRow.findViewById(R.id.rowValue);
        dateError = errorLine(content);

        weightBox = field(content, InputType.TYPE_CLASS_NUMBER);
        weight = PageUi.decimal(weightBox.getEditText());
        repsBox = field(content, InputType.TYPE_CLASS_NUMBER);
        repsBox.setHint(getString(R.string.gx_record_reps));
        reps = repsBox.getEditText();
        machineBox = field(content, InputType.TYPE_CLASS_TEXT);
        machineBox.setHint(getString(R.string.gx_record_machine));
        machineBox.setCounterEnabled(true);
        machineBox.setCounterMaxLength(StrengthRecord.MAX_MACHINE_LABEL);
        machine = machineBox.getEditText();
        TextInputLayout noteBox = field(content, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        noteBox.setHint(getString(R.string.gx_record_note));
        noteBox.setCounterEnabled(true);
        noteBox.setCounterMaxLength(StrengthRecord.MAX_NOTE);
        note = noteBox.getEditText();

        extraActions = PageUi.column(this);
        content.addView(extraActions);

        findViewById(R.id.pageBar).setVisibility(View.VISIBLE);
        MaterialButton save = findViewById(R.id.pageAction);
        save.setText(R.string.gx_save_record);
        save.setOnClickListener(view -> save());
        renderDate();
    }

    private TextInputLayout field(LinearLayout content, int inputType) {
        TextInputLayout box = FieldErrors.clearing(new TextInputLayout(this));
        TextInputEditText input = new TextInputEditText(box.getContext());
        input.setInputType(inputType);
        box.addView(input);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(this, 12);
        content.addView(box, params);
        return box;
    }

    private TextView errorLine(LinearLayout content) {
        TextView error = PageUi.text(this, "", R.style.Text_Secondary);
        error.setTextColor(getColor(R.color.danger));
        error.setVisibility(View.GONE);
        content.addView(error);
        return error;
    }

    private void fillFrom(StrengthRecord source) {
        if (source.getWeightKg() != null) {
            weight.setText(Formats.weight(WeightUnits.display(source.getWeightKg())));
        }
        if (source.getReps() != null && source.typeOrDefault() == StrengthRecord.Type.BEST_SET) {
            reps.setText(String.valueOf(source.getReps()));
        }
        machine.setText(source.getMachineLabel());
        note.setText(source.getNote());
    }

    /** Shows only what fits the chosen exercise. */
    private void bindExercise() {
        Exercise exercise = ExerciseCatalog.byId(exerciseId);
        TextView title = exerciseRow.findViewById(R.id.rowTitle);
        TextView subtitle = exerciseRow.findViewById(R.id.rowSubtitle);
        title.setText(exercise == null ? getString(R.string.gx_choose_exercise) : ExerciseWords.title(this, exercise));
        ExerciseInfo info = exercise == null ? null : ExerciseLibrary.of(exercise.getId());
        subtitle.setText(info == null ? null : Labels.of(this, info.load));
        subtitle.setVisibility(info == null ? View.GONE : View.VISIBLE);
        boolean weighted = exercise == null || exercise.isWeighted();
        // Without a weight there is one kind of record, so there is nothing to choose.
        type = weighted ? type : StrengthRecord.Type.BEST_SET;
        typeHeading.setVisibility(weighted ? View.VISIBLE : View.GONE);
        typeSelector.setVisibility(weighted ? View.VISIBLE : View.GONE);
        LoadConvention load = info == null ? null : info.load;
        weightBox.setHint(getString(!weighted ? R.string.gx_record_added_load
                : load == LoadConvention.PER_DUMBBELL ? R.string.gx_record_weight_dumbbell
                : R.string.gx_record_weight, WeightUnits.unit()));
        machineBox.setVisibility(load == LoadConvention.MACHINE ? View.VISIBLE : View.GONE);
        bindType();
    }

    private void bindType() {
        for (int i = 0; i < TYPES.length; i++) {
            if (TYPES[i] == type) {
                typeSelector.select(i);
            }
        }
        typeHint.setText(type == StrengthRecord.Type.ACTUAL_ONE_REP_MAX ? R.string.gx_type_one_rm_hint
                : type == StrengthRecord.Type.STARTING_LOAD ? R.string.gx_type_starting_load_hint
                : R.string.gx_type_best_set_hint);
        repsBox.setVisibility(type == StrengthRecord.Type.BEST_SET ? View.VISIBLE : View.GONE);
        renderExtraActions();
    }

    private void renderExtraActions() {
        extraActions.removeAllViews();
        if (isNew) {
            return;
        }
        if (record.typeOrDefault() == StrengthRecord.Type.STARTING_LOAD && record.getWeightKg() != null
                && type == StrengthRecord.Type.STARTING_LOAD) {
            extraActions.addView(PageUi.action(this, getString(R.string.gx_use_starting_load), false, this::useAsStartingLoad));
        }
        MaterialButton delete = PageUi.action(this, getString(R.string.gx_delete_record), false, this::confirmDelete);
        delete.setTextColor(getColor(R.color.danger));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(this, 20);
        extraActions.addView(delete, params);
    }

    private void pickDate() {
        long selection = LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.gx_record_date).setSelection(selection)
                .setCalendarConstraints(new CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointBackward.now()).build())
                .build();
        picker.addOnPositiveButtonClickListener(millis -> {
            epochDay = Math.floorDiv(millis, 86_400_000L);
            renderDate();
        });
        picker.show(getSupportFragmentManager(), "record_date");
    }

    private void renderDate() {
        dateValue.setText(ProgressText.dayWithYear(epochDay));
        dateValue.setVisibility(View.VISIBLE);
        dateError.setVisibility(View.GONE);
    }

    private Double number(EditText field) {
        String text = field.getText().toString().trim().replace(',', '.');
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException wrong) {
            return Double.NaN;
        }
    }

    private void clearErrors() {
        exerciseError.setVisibility(View.GONE);
        dateError.setVisibility(View.GONE);
        weightBox.setError(null);
        repsBox.setError(null);
    }

    private void save() {
        if (saving) {
            return;
        }
        clearErrors();
        Exercise exercise = ExerciseCatalog.byId(exerciseId);
        Double typed = number(weight);
        Double kg = typed == null ? null : typed.isNaN() ? Double.NaN
                : WeightUnits.fromInput(typed, record.getWeightKg() == null ? -1 : record.getWeightKg());
        Integer repCount = null;
        if (type == StrengthRecord.Type.BEST_SET) {
            Double value = number(reps);
            repCount = value == null || value.isNaN() || value != Math.rint(value) ? -1 : (int) Math.round(value);
        } else if (type == StrengthRecord.Type.ACTUAL_ONE_REP_MAX) {
            repCount = 1;
        }
        StrengthRecord.Problem problem = StrengthRecord.check(exercise, type, kg, repCount, epochDay,
                LocalDate.now().toEpochDay());
        if (problem != null) {
            showProblem(problem);
            return;
        }
        saving = true;
        findViewById(R.id.pageAction).setEnabled(false);
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        record.setExerciseId(exercise.getId());
        record.setType(type.name());
        record.setEpochDay(epochDay);
        record.setWeightKg(kg);
        record.setReps(repCount);
        record.setAddedLoad(!exercise.isWeighted() && kg != null);
        record.setLoadConvention(info == null ? null : info.load.name());
        String machineText = machine.getText().toString().trim();
        record.setMachineLabel(machineBox.getVisibility() == View.VISIBLE && !machineText.isEmpty()
                ? machineText.substring(0, Math.min(machineText.length(), StrengthRecord.MAX_MACHINE_LABEL)) : null);
        String noteText = note.getText().toString().trim();
        record.setNote(noteText.isEmpty() ? null : noteText.substring(0, Math.min(noteText.length(), StrengthRecord.MAX_NOTE)));
        try {
            AppData.get().strength().save(record, syncError());
        } catch (RuntimeException failure) {
            saving = false;
            findViewById(R.id.pageAction).setEnabled(true);
            showFeedback(Feedback.Kind.ERROR, getString(R.string.gx_couldnt_save), R.string.gx_retry, this::save);
            return;
        }
        Feedback.postOnReturn(isOnline() ? Feedback.Kind.SAVED : Feedback.Kind.LOCAL,
                getString(isOnline() ? R.string.gx_record_saved : R.string.gx_record_saved_local));
        initialState = state();
        finish();
    }

    /** A later rejection by the cloud is reported once; the record stays on this device. */
    private DataCallback<Void> syncError() {
        Context app = getApplicationContext();
        return new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
            }

            @Override
            public void onError(Exception error) {
                Feedback.postOnReturn(Feedback.Kind.ERROR, app.getString(R.string.gx_record_sync_failed));
            }
        };
    }

    private void showProblem(StrengthRecord.Problem problem) {
        switch (problem) {
            case EXERCISE:
                exerciseError.setText(R.string.gx_error_exercise);
                exerciseError.setVisibility(View.VISIBLE);
                exerciseRow.requestFocus();
                exerciseRow.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED);
                break;
            case DATE:
                dateError.setText(R.string.gx_error_date);
                dateError.setVisibility(View.VISIBLE);
                break;
            case TYPE:
                typeHint.setText(R.string.gx_error_type);
                break;
            case REPS:
                repsBox.setError(getString(R.string.gx_error_reps));
                reps.requestFocus();
                break;
            default:
                weightBox.setError(getString(R.string.gx_error_weight));
                weight.requestFocus();
                break;
        }
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.gx_delete_record)
                .setMessage(R.string.gx_delete_record_body)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    try {
                        AppData.get().strength().delete(record, syncError());
                    } catch (RuntimeException failure) {
                        showFeedback(Feedback.Kind.ERROR, getString(R.string.gx_couldnt_save), 0, null);
                        return;
                    }
                    DeletedRecord.offerUndo(this, record, syncError());
                    initialState = state();
                    finish();
                })
                .show();
    }

    /** An explicit action with its scope named; the engine already reads a planned load. */
    private void useAsStartingLoad() {
        Exercise exercise = ExerciseCatalog.byId(record.getExerciseId());
        if (exercise == null || record.getWeightKg() == null) {
            return;
        }
        int lines = 0;
        for (DayPlan day : AppData.get().getProfile().getPlan()) {
            for (PlannedExercise line : day.getExercises()) {
                if (exercise.getId().equals(line.getExerciseId())) {
                    lines++;
                }
            }
        }
        if (lines == 0) {
            showFeedback(Feedback.Kind.INFO, getString(R.string.gx_starting_load_none), 0, null);
            return;
        }
        String load = Formats.weight(WeightUnits.display(record.getWeightKg())) + " " + WeightUnits.unit();
        new MaterialAlertDialogBuilder(this).setTitle(R.string.gx_use_starting_load)
                .setMessage(getString(R.string.gx_starting_load_body, ExerciseWords.name(this, exercise), load,
                        getResources().getQuantityString(R.plurals.gx_plan_lines, lines, lines)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.gx_use_starting_load, (dialog, which) -> {
                    AppData.get().plans().applyStartingLoad(exercise.getId(), record.getWeightKg());
                    showFeedback(Feedback.Kind.SAVED, getString(R.string.gx_starting_load_applied), 0, null);
                })
                .show();
    }

    private String state() {
        List<String> parts = new ArrayList<>(Arrays.asList(exerciseId, type.name(), String.valueOf(epochDay),
                weight.getText().toString(), reps.getText().toString(), machine.getText().toString(),
                note.getText().toString()));
        return parts.toString();
    }

    private void confirmLeave() {
        if (saving || state().equals(initialState)) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.gx_discard_record)
                .setNegativeButton(R.string.gx_keep_editing, null)
                .setPositiveButton(R.string.gx_discard, (dialog, which) -> finish())
                .show();
    }

    @Override
    public boolean onSupportNavigateUp() {
        confirmLeave();
        return true;
    }
}
