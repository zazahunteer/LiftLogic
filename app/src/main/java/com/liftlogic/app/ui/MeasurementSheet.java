package com.liftlogic.app.ui;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.BodyUnits;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.body.BodyRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * "Log measurement": a sheet made for the gym. It opens with the field the
 * user filled last (weight by default), the current local date and time and
 * the saved units; weight alone is one field and Save. "More measurements"
 * adds any subset of tape measurements (left and right where it matters) and
 * a recorded body-fat percentage. Nothing is pre-filled from an older reading.
 *
 * Every field has its own id from the moment the sheet opens, so a double tap
 * on Save writes the same rows again instead of new ones. Success is shown
 * only after the rows are in the database.
 */
public final class MeasurementSheet {

    private static final String WHEN = "EEE d MMM, HH:mm";

    /** One input of the sheet. */
    private static final class Field {
        final BodyMetric metric;
        final String side;
        final TextInputLayout box;
        final String id;
        final Double original;

        Field(BodyMetric metric, String side, TextInputLayout box, String id, Double original) {
            this.metric = metric;
            this.side = side;
            this.box = box;
            this.id = id;
            this.original = original;
        }
    }

    private final BaseActivity activity;
    private final BodyRepository repository;
    private final Measurement editing;
    private final Runnable onSaved;
    /** What can be done with the reading that is already there. */
    private final SavedReading saved;
    private final List<Field> fields = new ArrayList<>();
    private LocalDateTime when;
    private ZoneId zone = ZoneId.systemDefault();
    private BottomSheetDialog dialog;
    private TextView whenText;
    private EditText note;
    private boolean saving;

    private MeasurementSheet(BaseActivity activity, BodyRepository repository, Measurement editing, Runnable onSaved) {
        this.activity = activity;
        this.repository = repository;
        this.editing = editing;
        this.onSaved = onSaved;
        saved = editing == null ? null : new SavedReading(activity, repository, editing, () -> dialog.dismiss(), onSaved);
    }

    /** A new body weight. */
    public static void open(BaseActivity activity, Runnable onSaved) {
        open(activity, BodyMetric.WEIGHT, onSaved);
    }

    /** @param first the measurement that is asked for; the others wait under More */
    static void open(BaseActivity activity, BodyMetric first, Runnable onSaved) {
        BodyRepository repository = BodyRepository.get(activity);
        if (repository != null) {
            new MeasurementSheet(activity, repository, null, onSaved).show(first);
        }
    }

    /** One existing reading: edit and delete for typed ones, hide or prefer for imported ones. */
    public static void edit(BaseActivity activity, Measurement reading, Runnable onSaved) {
        BodyRepository repository = BodyRepository.get(activity);
        if (repository != null) {
            new MeasurementSheet(activity, repository, reading, onSaved).show(reading.metric);
        }
    }

    private void show(BodyMetric first) {
        LinearLayout form = PageUi.column(activity);
        int margin = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        form.setPadding(margin, 0, margin, PageUi.dp(activity, 24));
        TextView title = PageUi.text(activity, activity.getString(title(first)), R.style.Text_Feature);
        ViewCompat.setAccessibilityHeading(title, true);
        form.addView(title);

        if (editing != null && editing.isImported()) {
            saved.addImported(form);
            dialog = Sheets.show(activity, form, null);
            return;
        }
        if (editing != null) {
            zone = zoneOf(editing.zoneId);
            when = Instant.ofEpochMilli(editing.takenAtMillis).atZone(zone).toLocalDateTime();
        } else {
            when = LocalDateTime.now(zone).withSecond(0).withNano(0);
        }
        whenRow(form);

        String firstSide = editing != null ? editing.side : first.sided ? "L" : null;
        addField(form, first, firstSide, editing);
        if (first.sided && editing == null) {
            addField(form, first, "R", null);
        }

        MaterialButton save = PageUi.action(activity, activity.getString(R.string.bx_save), true, this::save);
        form.addView(save);

        if (editing == null) {
            addMore(form, first);
        }
        addNote(form);
        if (editing != null) {
            MaterialButton delete = PageUi.action(activity, activity.getString(R.string.bx_delete), false,
                    saved::confirmDelete);
            delete.setTextColor(activity.getColor(R.color.danger));
            form.addView(delete);
        }

        dialog = Sheets.show(activity, form, null);
        SystemBars.padBottom(form);
        Sheets.type(dialog, fields.get(0).box.getEditText());
    }

    /** The words of the button that opened the sheet. */
    private int title(BodyMetric first) {
        if (editing != null) {
            return R.string.bx_sheet_edit;
        }
        return first == BodyMetric.WEIGHT ? R.string.body_log_weight : R.string.bx_sheet_title;
    }

    /** The other metrics, behind "More". */
    private void addMore(LinearLayout form, BodyMetric first) {
        LinearLayout more = PageUi.column(activity);
        more.setVisibility(View.GONE);
        MaterialButton toggle = plainButton(R.string.bx_more);
        toggle.setOnClickListener(view -> {
            boolean open = more.getVisibility() != View.VISIBLE;
            more.setVisibility(open ? View.VISIBLE : View.GONE);
            toggle.setText(open ? R.string.bx_fewer : R.string.bx_more);
        });
        form.addView(toggle);
        form.addView(more);
        List<BodyMetric> others = new ArrayList<>();
        others.add(BodyMetric.WEIGHT);
        others.addAll(Arrays.asList(BodyMetric.TAPE));
        others.add(BodyMetric.BODY_FAT);
        others.remove(first);
        for (BodyMetric metric : others) {
            addField(more, metric, metric.sided ? "L" : null, null);
            if (metric.sided) {
                addField(more, metric, "R", null);
            }
        }
        MaterialButton guide = plainButton(R.string.bx_guide);
        guide.setOnClickListener(view -> new MaterialAlertDialogBuilder(activity).setTitle(R.string.bx_guide)
                .setMessage(R.string.bx_guide_text).setPositiveButton(android.R.string.ok, null).show());
        more.addView(guide);
    }

    private MaterialButton plainButton(@StringRes int text) {
        MaterialButton button = new MaterialButton(activity, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        button.setText(text);
        return button;
    }

    private void addNote(LinearLayout form) {
        TextInputLayout noteBox = new TextInputLayout(activity);
        noteBox.setHint(activity.getString(R.string.bx_note));
        note = new TextInputEditText(noteBox.getContext());
        note.setSingleLine(true);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        note.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        if (editing != null && editing.note != null) {
            note.setText(editing.note);
        }
        noteBox.addView(note);
        form.addView(noteBox, params(activity, 10));
    }

    private void whenRow(LinearLayout form) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        whenText = PageUi.text(activity, "", R.style.Text_Secondary);
        showWhen();
        MaterialButton change = plainButton(R.string.bx_change_time);
        change.setOnClickListener(view -> new DatePickerDialog(activity, (picker, year, month, day) -> {
            when = when.withYear(year).withMonth(month + 1).withDayOfMonth(day);
            new TimePickerDialog(activity, (clock, hour, minute) -> {
                when = when.withHour(hour).withMinute(minute);
                showWhen();
            }, when.getHour(), when.getMinute(), true).show();
            showWhen();
        }, when.getYear(), when.getMonthValue() - 1, when.getDayOfMonth()).show());
        row.addView(whenText, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(change);
        form.addView(row);
    }

    private void showWhen() {
        whenText.setText(activity.getString(R.string.bx_when) + ": " + AppLanguage.date(WHEN).format(when));
    }

    private void addField(LinearLayout parent, BodyMetric metric, String side, Measurement existing) {
        TextInputLayout box = FieldErrors.clearing(new TextInputLayout(activity));
        box.setHint(metric == BodyMetric.BODY_FAT ? activity.getString(R.string.bx_body_fat_hint)
                : BodyText.name(activity, metric, side));
        box.setSuffixText(BodyText.unit(metric));
        EditText input = new TextInputEditText(box.getContext());
        PageUi.decimal(input);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setOnEditorActionListener((view, action, event) -> {
            if (action == EditorInfo.IME_ACTION_DONE && fields.get(0).box.getEditText() == view) {
                save();
                return true;
            }
            return false;
        });
        if (existing != null) {
            input.setText(BodyText.number(metric, existing.value));
        }
        box.addView(input);
        parent.addView(box, params(activity, 10));
        fields.add(new Field(metric, side, box, existing != null ? existing.id : UUID.randomUUID().toString(),
                existing == null ? null : existing.value));
    }

    private void save() {
        if (saving) {
            return;
        }
        List<Measurement> rows = new ArrayList<>();
        TextInputLayout firstError = null;
        for (Field field : fields) {
            field.box.setError(null);
            Double value = null;
            try {
                value = read(field);
            } catch (IllegalArgumentException wrong) {
                field.box.setError(wrong.getMessage());
                firstError = firstError == null ? field.box : firstError;
            }
            if (value != null) {
                rows.add(measurement(field, value));
            }
        }
        if (firstError != null) {
            firstError.getEditText().requestFocus();
            return;
        }
        if (rows.isEmpty()) {
            fields.get(0).box.setError(activity.getString(R.string.bx_nothing_to_save));
            fields.get(0).box.getEditText().requestFocus();
            return;
        }
        write(rows);
    }

    /** The typed value in the unit of the database, or null for an empty field: it is simply not measured. */
    private Double read(Field field) {
        Double typed;
        try {
            typed = BodyUnits.parse(field.box.getEditText().getText().toString());
        } catch (NumberFormatException wrong) {
            throw new IllegalArgumentException(activity.getString(R.string.bx_not_number));
        }
        if (typed == null) {
            return null;
        }
        double internal =
                BodyUnits.fromInput(field.metric, typed, field.original, BodyText.pounds(), BodyText.inches());
        if (!field.metric.valid(internal)) {
            throw new IllegalArgumentException(activity.getString(R.string.bx_range,
                    BodyText.number(field.metric, field.metric.min), BodyText.number(field.metric, field.metric.max),
                    BodyText.unit(field.metric)));
        }
        return internal;
    }

    private Measurement measurement(Field field, double value) {
        Measurement m = Measurement.manual(field.id, field.metric, field.side, value,
                when.atZone(zone).toInstant().toEpochMilli(), zone);
        if (editing != null && editing.origin == Measurement.Origin.LEGACY_DAY) {
            if (m.localDay == editing.localDay) {
                // An older day document keeps its value there, still without a time of day.
                m.origin = Measurement.Origin.LEGACY_DAY;
                m.timeKnown = false;
            } else {
                // Moved to another day: it becomes a typed reading, and the old day document is cleared.
                m.id = UUID.randomUUID().toString();
                repository.delete(editing, new DataCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                    }

                    @Override
                    public void onError(Exception error) {
                    }
                });
            }
        }
        String text = note.getText().toString().trim();
        m.note = text.isEmpty() ? null : text;
        return m;
    }

    private void write(List<Measurement> rows) {
        saving = true;
        int[] left = {rows.size()};
        boolean[] failed = {false};
        for (Measurement row : rows) {
            repository.saveManual(row, new DataCallback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    if (--left[0] == 0 && !failed[0]) {
                        done(rows.size());
                    }
                }

                @Override
                public void onError(Exception error) {
                    if (!failed[0]) {
                        failed[0] = true;
                        saving = false;
                        Feedback.show(dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet),
                                null, Feedback.Kind.ERROR, activity.getString(R.string.gx_couldnt_save), 0, null);
                    }
                }
            });
        }
    }

    private void done(int count) {
        dialog.dismiss();
        Feedback.show(activity, Feedback.Kind.SAVED, count == 1 ? activity.getString(R.string.bx_saved)
                : Formats.count(activity, R.plurals.bx_saved_count, count));
        if (onSaved != null) {
            onSaved.run();
        }
    }

    private static LinearLayout.LayoutParams params(BaseActivity activity, int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = PageUi.dp(activity, topDp);
        return params;
    }

    private static ZoneId zoneOf(String id) {
        try {
            return id == null ? ZoneId.systemDefault() : ZoneId.of(id);
        } catch (RuntimeException unknown) {
            return ZoneId.systemDefault();
        }
    }
}
