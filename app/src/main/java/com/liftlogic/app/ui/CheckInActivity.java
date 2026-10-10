package com.liftlogic.app.ui;

import static com.liftlogic.app.ui.CheckInQuestions.answer;
import static com.liftlogic.app.ui.CheckInQuestions.scale;
import static com.liftlogic.app.ui.CheckInQuestions.yesNo;
import static com.liftlogic.app.ui.CheckInQuestions.yesNoAnswer;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;

import androidx.activity.OnBackPressedCallback;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.core.model.BodyArea;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.readiness.CheckIn;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;
import com.liftlogic.app.data.health.ReadinessLoader;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The daily check-in as its own full-height screen (it replaced CheckInSheet's long sheet).
 * <p>
 * Three quick questions come first and Done is there at once; muscles and health follow, sleep waits
 * under More. Every answer is optional and starts blank; a skipped answer is saved as "not answered"
 * (0 on the scales, absent from answeredChecks) and is never filled in. A low answer chosen
 * on purpose stays. Energy and fatigue run in opposite directions, so every scale names
 * both ends. Sleep from a device is never replaced by this form; a typed sleep is written
 * only when the user changed it. Saving keeps the existing rules: the day's adaptation is
 * asked again, and the readiness engine reads the same fields as before.
 */
public class CheckInActivity extends BaseActivity {
    private static final MuscleGroup[] UPPER = {MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS,
            MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.FOREARMS};
    private static final MuscleGroup[] LOWER = {MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES,
            MuscleGroup.CALVES};
    private static final MuscleGroup[] TRUNK = {MuscleGroup.ABS};

    private MaterialButtonToggleGroup energy;
    private MaterialButtonToggleGroup fatigue;
    private MaterialButtonToggleGroup stress;
    private final List<ChipGroup> soreGroups = new ArrayList<>();
    private CompoundButton noSoreness;
    private MaterialButtonToggleGroup pain;
    private LinearLayout painPlace;
    private ChipGroup painAreas;
    private MaterialButtonToggleGroup ill;
    private MaterialButtonToggleGroup acute;
    private LinearLayout urgentHolder;
    private SleepQuestion sleep;
    private boolean saving;
    private String initialState;

    public static Intent intent(Context context) {
        return new Intent(context, CheckInActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_page);
        setUpToolbar(R.string.gx_check_in_title, true);
        SystemBars.padBottomWithKeyboard(findViewById(R.id.pageBar));
        LinearLayout content = findViewById(R.id.pageContent);
        DayLog day = AppData.get().days().of(LocalDate.now().toEpochDay());
        CheckIn old = day == null ? null : day.getCheckIn();

        addFeelings(content, old);
        addSoreness(content, old);
        addHealthChecks(content, old);
        sleep = new SleepQuestion(this, day);
        addMore(content, old != null && AppData.get().getReadiness().gaps.contains(ReadinessSnapshot.Gap.SLEEP));

        findViewById(R.id.pageBar).setVisibility(View.VISIBLE);
        MaterialButton save = findViewById(R.id.pageAction);
        save.setText(R.string.feel_done);
        save.setOnClickListener(view -> done(old == null));
        initialState = state();
        OnBackPressedCallback back = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                leave();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, back);
    }

    private void addFeelings(LinearLayout content, CheckIn old) {
        energy = scale(this, content, R.string.gx_q_energy, R.string.gx_energy, R.string.gx_energy_low,
                R.string.gx_energy_high,
                old == null ? 0 : old.getEnergy());
        fatigue = scale(this, content, R.string.gx_q_fatigue, R.string.gx_fatigue, R.string.gx_fatigue_low,
                R.string.gx_fatigue_high,
                old == null ? 0 : old.getFatigue());
        stress = scale(this, content, R.string.gx_q_stress, R.string.gx_stress, R.string.gx_stress_low,
                R.string.gx_stress_high,
                old == null ? 0 : old.getStress());
    }

    private void addSoreness(LinearLayout content, CheckIn old) {
        Rows.section(content, getString(R.string.gx_sore_question));
        List<String> sore = old == null ? new ArrayList<>() : old.getSoreMuscles();
        soreGroup(content, R.string.gx_upper_body, UPPER, sore);
        soreGroup(content, R.string.gx_lower_body, LOWER, sore);
        soreGroup(content, R.string.gx_trunk, TRUNK, sore);
        ChipGroup none = new ChipGroup(this);
        noSoreness = Chips.add(none, getString(R.string.gx_no_soreness), null,
                old != null && old.getSoreMuscles().isEmpty() && old.getAnsweredChecks()
                        .contains(CheckIn.CHECK_SORENESS));
        noSoreness.setOnCheckedChangeListener((chip, checked) -> {
            if (checked) {
                for (ChipGroup group : soreGroups) {
                    for (int i = 0; i < group.getChildCount(); i++) {
                        ((CompoundButton) group.getChildAt(i)).setChecked(false);
                    }
                }
            }
        });
        content.addView(none);
    }

    private void addHealthChecks(LinearLayout content, CheckIn old) {
        Rows.section(content, getString(R.string.gx_health_checks));
        pain = yesNo(this, content, R.string.gx_q_pain, old == null ? null : old.answer(CheckIn.CHECK_PAIN, old.isPain()));
        painPlace = PageUi.column(this);
        painPlace.addView(PageUi.text(this, getString(R.string.pain_question), R.style.Text_Caption));
        painAreas = new ChipGroup(this);
        for (BodyArea area : BodyArea.values()) {
            Chips.add(painAreas, PainText.area(this, area), area.name(),
                    old != null && old.getPainAreas().contains(area.name()));
        }
        painPlace.addView(painAreas);
        content.addView(painPlace);
        pain.addOnButtonCheckedListener((group, id, checked) -> renderPainPlace());
        renderPainPlace();
        ill = yesNo(this, content, R.string.gx_q_ill, old == null ? null : old.answer(CheckIn.CHECK_ILL, old.isIll()));
        acute = yesNo(this, content, R.string.gx_q_acute,
                old == null ? null : old.answer(CheckIn.CHECK_ACUTE, old.isAcuteSymptoms()));
        urgentHolder = PageUi.column(this);
        content.addView(urgentHolder);
        acute.addOnButtonCheckedListener((group, id, checked) -> renderUrgent());
        renderUrgent();
    }

    /** @param open true when the sleep is what is missing for a score */
    private void addMore(LinearLayout content, boolean open) {
        LinearLayout more = PageUi.column(this);
        sleep.addTo(more);
        if (open || sleep.isAnswered()) {
            content.addView(more);
            return;
        }
        View[] button = new View[1];
        button[0] = PageUi.more(content, () -> {
            content.removeView(button[0]);
            content.addView(more);
        });
    }

    @Override
    protected View snackbarAnchor() {
        return findViewById(R.id.pageBar);
    }

    @Override
    public boolean onSupportNavigateUp() {
        leave();
        return true;
    }

    /** The place is asked only after "Yes". */
    private void renderPainPlace() {
        painPlace.setVisibility(Boolean.TRUE.equals(yesNoAnswer(pain)) ? View.VISIBLE : View.GONE);
    }

    private List<String> painAnswer() {
        List<String> areas = new ArrayList<>();
        if (Boolean.TRUE.equals(yesNoAnswer(pain))) {
            for (Object tag : Chips.checkedTags(painAreas)) {
                areas.add((String) tag);
            }
        }
        return areas;
    }

    private void renderUrgent() {
        urgentHolder.removeAllViews();
        if (Boolean.TRUE.equals(yesNoAnswer(acute))) {
            urgentHolder.addView(HealthNotices.urgent(this));
        }
    }

    private void soreGroup(LinearLayout content, int title, MuscleGroup[] muscles, List<String> sore) {
        content.addView(PageUi.text(this, getString(title), R.style.Text_Caption));
        ChipGroup group = new ChipGroup(this);
        for (MuscleGroup muscle : muscles) {
            Chips.add(group, Labels.of(this, muscle), muscle.name(), sore.contains(muscle.name()))
                    .setOnCheckedChangeListener((chip, checked) -> {
                        if (checked && noSoreness != null) {
                            noSoreness.setChecked(false);
                        }
                    });
        }
        soreGroups.add(group);
        content.addView(group);
    }

    private List<String> soreAnswer() {
        List<String> muscles = new ArrayList<>();
        for (ChipGroup group : soreGroups) {
            for (Object tag : Chips.checkedTags(group)) {
                muscles.add((String) tag);
            }
        }
        return muscles;
    }

    private String state() {
        return answer(energy) + "|" + answer(fatigue) + "|" + answer(stress) + "|" + sleep.minutes() + "|" + soreAnswer()
                + "|" + noSoreness.isChecked() + "|" + yesNoAnswer(pain) + painAnswer() + "|" + yesNoAnswer(ill) + "|"
                + yesNoAnswer(acute);
    }

    /** Done is always there. Without a single answer it only closes the page: an empty check-in says nothing. */
    private void done(boolean first) {
        if (first && state().equals(initialState)) {
            finish();
        } else {
            save();
        }
    }

    private void save() {
        if (saving) {
            return;
        }
        saving = true;
        findViewById(R.id.pageAction).setEnabled(false);
        CheckIn checkIn = new CheckIn();
        checkIn.setEnergy(answer(energy));
        checkIn.setFatigue(answer(fatigue));
        checkIn.setStress(answer(stress));
        List<String> muscles = soreAnswer();
        checkIn.setSoreMuscles(muscles);
        List<String> answered = new ArrayList<>();
        if (!muscles.isEmpty() || noSoreness.isChecked()) {
            answered.add(CheckIn.CHECK_SORENESS);
        }
        Boolean painAnswer = yesNoAnswer(pain);
        Boolean illAnswer = yesNoAnswer(ill);
        Boolean acuteAnswer = yesNoAnswer(acute);
        if (painAnswer != null) {
            answered.add(CheckIn.CHECK_PAIN);
        }
        if (illAnswer != null) {
            answered.add(CheckIn.CHECK_ILL);
        }
        if (acuteAnswer != null) {
            answered.add(CheckIn.CHECK_ACUTE);
        }
        checkIn.setAnsweredChecks(answered);
        checkIn.setPain(Boolean.TRUE.equals(painAnswer));
        checkIn.setPainAreas(painAnswer());
        checkIn.setIll(Boolean.TRUE.equals(illAnswer));
        checkIn.setAcuteSymptoms(Boolean.TRUE.equals(acuteAnswer));
        checkIn.setTimeMillis(System.currentTimeMillis());
        try {
            DayLog day = AppData.get().days().today();
            day.setCheckIn(checkIn);
            sleep.saveTo(day);
            // A new check-in asks the adaptation question again, like before.
            day.setAdaptation(null);
            AppData.get().days().save(day);
            ReadinessLoader.compute(AppData.get(), System.currentTimeMillis());
        } catch (RuntimeException failure) {
            saving = false;
            findViewById(R.id.pageAction).setEnabled(true);
            // The answers stay on screen.
            showFeedback(Feedback.Kind.ERROR, getString(R.string.gx_couldnt_save), R.string.gx_retry, this::save);
            return;
        }
        Feedback.postOnReturn(isOnline() ? Feedback.Kind.SAVED : Feedback.Kind.LOCAL,
                getString(isOnline() ? R.string.gx_check_in_saved : R.string.gx_saved_on_device));
        finish();
    }

    private void leave() {
        if (saving || state().equals(initialState)) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.gx_discard_check_in)
                .setNegativeButton(R.string.gx_keep_editing, null)
                .setPositiveButton(R.string.gx_discard, (dialog, which) -> finish())
                .show();
    }
}
