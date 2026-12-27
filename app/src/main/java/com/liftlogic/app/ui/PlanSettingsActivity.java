package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioGroup;

import androidx.activity.OnBackPressedCallback;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.Gson;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PlanAnswers;
import com.liftlogic.app.core.engine.PlanGenerator;
import com.liftlogic.app.core.engine.RestPolicy;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.PlanStore;
import com.liftlogic.app.data.Prefs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * Everything the plan is built from, on one screen. The answers that build new days are only noted here:
 * the button at the bottom shows the days now and after, and changes them. The rest is saved at once.
 */
public final class PlanSettingsActivity extends ProfilePage {
    private static final String STATE_ANSWERS = "answers";
    private static final String STATE_MORE = "more";
    private static final int MAX_PRIORITY_MUSCLES = 3;
    private static final int MINUTES_STEP = 15;
    private static final int LEAST_MINUTES = 30;
    private static final int MOST_MINUTES = 120;

    /** The answers as they are on the screen. The profile gets them with the button. */
    private UserProfile answers;
    private boolean more;
    private boolean restChanged;
    private final OnBackPressedCallback askFirst = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            new MaterialAlertDialogBuilder(PlanSettingsActivity.this).setTitle(R.string.ux_discard_changes)
                    .setNegativeButton(R.string.ux_keep_editing, null)
                    .setPositiveButton(R.string.discard, (dialog, which) -> finish()).show();
        }
    };

    static Intent intent(Context context) {
        return new Intent(context, PlanSettingsActivity.class);
    }

    @Override
    int title() {
        return R.string.plan_settings;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        UserProfile profile = AppData.get().getProfile();
        if (isFinishing() || profile == null) {
            return;
        }
        answers = state == null ? PlanAnswers.copyOf(profile)
                : new Gson().fromJson(state.getString(STATE_ANSWERS), UserProfile.class);
        more = state != null && state.getBoolean(STATE_MORE);
        padBottom(R.id.pageBar);
        getOnBackPressedDispatcher().addCallback(this, askFirst);
        findViewById(R.id.pageAction).setOnClickListener(tapped -> save());
        PlanPause.listenAgain(this, this::redraw);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_ANSWERS, new Gson().toJson(answers));
        out.putBoolean(STATE_MORE, more);
    }

    @Override
    protected void onPause() {
        if (restChanged) {
            restChanged = false;
            AppData.get().saveProfile();
        }
        super.onPause();
    }

    @Override
    void draw(LinearLayout content) {
        UserProfile profile = AppData.get().getProfile();
        addGoals(content);
        Rows.section(content, getString(R.string.rd_training_days));
        addDays(content);
        addExercises(content);
        addRest(content, profile);
        String[] modes = getResources().getStringArray(R.array.plan_mode_names);
        LinearLayout group = Rows.nextGroup(content);
        if (profile.hasPlan()) {
            String pause = PlanPause.now(this);
            Rows.add(group, 0, getString(R.string.pause_title), pause == null ? getString(R.string.pause_note)
                    : pause + "\n" + getString(R.string.pause_calendar), null, () -> PlanPause.open(this, this::redraw));
        }
        Rows.add(group, 0, getString(R.string.ux_program_mode), modes[profile.planModeValue().ordinal()], null,
                () -> chooseMode(profile, modes));
        if (more) {
            addMore(content, profile);
        } else {
            PageUi.more(content, () -> {
                more = true;
                redraw();
            });
        }
        renderBar();
    }

    private void addDays(LinearLayout content) {
        ChipGroup days = new ChipGroup(this);
        content.addView(days);
        String[] names = getResources().getStringArray(R.array.day_names);
        for (int i = 0; i < names.length; i++) {
            // The same first day as in the calendar.
            int day = AppLanguage.firstDay().plus(i).getValue();
            Chips.add(days, names[day - 1], day, answers.getTrainingDays().contains(day))
                    .setOnCheckedChangeListener((chip, checked) -> {
                        List<Integer> chosen = new ArrayList<>();
                        for (Object tag : Chips.checkedTags(days)) {
                            chosen.add((Integer) tag);
                        }
                        Collections.sort(chosen);
                        answers.setTrainingDays(chosen);
                        renderBar();
                    });
        }
    }

    private void addExercises(LinearLayout content) {
        StepRow[] row = new StepRow[1];
        row[0] = new StepRow(content, getString(R.string.plan_per_workout),
                () -> String.valueOf(answers.getExercisesPerSession()), step -> {
                    answers.setExercisesPerSession(limit(answers.getExercisesPerSession() + step,
                            PlanGenerator.MIN_EXERCISES, PlanGenerator.MAX_EXERCISES));
                    row[0].refresh();
                    renderBar();
                });
    }

    /** Saved at once: a new usual rest changes no days. */
    private void addRest(LinearLayout content, UserProfile profile) {
        IntSupplier rest = () -> RestPolicy.seconds(null, null, profile, new Prefs(this).getRestSeconds());
        StepRow[] row = new StepRow[1];
        row[0] = new StepRow(content, getString(R.string.ux_program_default_rest),
                () -> PlanWords.rest(this, rest.getAsInt()), step -> {
                    setRest(profile, limit(rest.getAsInt() + step * PlanLineEditor.REST_STEP, 0,
                            PlanLineEditor.MAX_REST));
                    row[0].refresh();
                }).say(() -> PlanWords.restSpoken(this, rest.getAsInt()));
        row[0].onValue(R.string.set_change_spoken, () -> NumberDialog.ask(this,
                getString(R.string.ux_program_rest_seconds_0_means_no_rest), String.valueOf(rest.getAsInt()), 0,
                PlanLineEditor.MAX_REST, seconds -> {
                    setRest(profile, (int) seconds);
                    row[0].refresh();
                }));
        int own = RestPolicy.linesWithOwnRest(profile.getPlan());
        if (own > 0 && profile.planModeValue() != UserProfile.PlanMode.GENERATED) {
            content.addView(PageUi.text(this, Formats.count(this, R.plurals.plan_own_rests, own),
                    R.style.Text_Caption));
            content.addView(PageUi.action(this, getString(R.string.rest_for_all_use), false, () -> {
                RestPolicy.useProgramRest(profile.getPlan());
                AppData.get().saveProfile();
                redraw();
            }));
        }
    }

    /** The app wrote the rest of an app-built plan, so it follows. In any other plan the user decides. */
    private void setRest(UserProfile profile, int seconds) {
        profile.setDefaultRestSeconds(seconds);
        if (profile.planModeValue() == UserProfile.PlanMode.GENERATED) {
            RestPolicy.useProgramRest(profile.getPlan());
        }
        restChanged = true;
    }

    private void addMore(LinearLayout content, UserProfile profile) {
        StepRow[] row = new StepRow[1];
        row[0] = new StepRow(content, getString(R.string.setup_minutes),
                () -> getString(R.string.setup_minutes_value, answers.getSessionMinutes()), step -> {
                    PlanAnswers.setMinutes(answers, limit(answers.getSessionMinutes() + step * MINUTES_STEP,
                            LEAST_MINUTES, MOST_MINUTES));
                    redraw();
                });
        LinearLayout group = Rows.nextGroup(content);
        String[] levels = {getString(R.string.setup_experience_beginner),
                getString(R.string.setup_experience_intermediate), getString(R.string.setup_experience_advanced)};
        int level = answers.experienceValue().ordinal();
        Rows.add(group, 0, getString(R.string.plan_experience), levels[level], null, () -> ChoiceSheet.show(this,
                getString(R.string.setup_experience), null, levels, null, level, 0, chosen -> {
                    answers.setExperience(UserProfile.Experience.values()[chosen].name());
                    redraw();
                }));
        Rows.section(content, getString(R.string.setup_priority));
        addMuscles(content);
        LinearLayout lists = Rows.nextGroup(content);
        Rows.add(lists, 0, getString(R.string.ux_lift_priorities), getString(R.string.plan_focus_hint),
                String.valueOf(profile.getLiftGoals().size()),
                () -> startActivity(ChosenExercisesActivity.focus(this)));
        Rows.add(lists, 0, getString(R.string.ux_exercise_exclusions), null,
                String.valueOf(profile.getExcludedExercises().size()),
                () -> startActivity(ChosenExercisesActivity.never(this)));
        String block = TrainingBlockActivity.now(this, profile);
        LinearLayout last = Rows.nextGroup(content);
        Rows.add(last, 0, getString(R.string.block_title), block == null ? getString(R.string.block_off) : block, null,
                () -> startActivity(new Intent(this, TrainingBlockActivity.class)));
        Rows.add(last, 0, getString(R.string.plan_history), getString(R.string.plan_history_summary), null,
                () -> startActivity(PlanHistoryActivity.intent(this)));
        if (profile.hasPlan() && !profile.planLocked()) {
            Rows.add(last, 0, getString(R.string.regenerate), getString(R.string.plan_rebuild_hint), null,
                    () -> PlanCompareSheet.show(this, answers, this::saved));
        }
    }

    private void addMuscles(LinearLayout content) {
        ChipGroup muscles = new ChipGroup(this);
        content.addView(muscles);
        for (MuscleGroup muscle : MuscleGroup.values()) {
            Chips.add(muscles, Labels.of(this, muscle), muscle.name(), answers.isPriority(muscle))
                    .setOnCheckedChangeListener((chip, checked) -> {
                        List<Object> tags = Chips.checkedTags(muscles);
                        if (tags.size() > MAX_PRIORITY_MUSCLES) {
                            chip.setChecked(false);
                            showMessage(R.string.error_max_priority);
                            return;
                        }
                        List<String> chosen = new ArrayList<>();
                        for (Object tag : tags) {
                            chosen.add((String) tag);
                        }
                        answers.setPriorityMuscles(chosen);
                        renderBar();
                    });
        }
    }

    /** All goals are in sight, so changing it takes one tap. */
    private void addGoals(LinearLayout content) {
        UserProfile.Goal[] goals = UserProfile.Goal.values();
        String[] labels = new String[goals.length];
        for (int i = 0; i < goals.length; i++) {
            labels[i] = PageUi.goal(this, goals[i].name());
        }
        Rows.section(content, getString(R.string.ux_training_goal));
        RadioGroup group = ChoiceSheet.options(this, labels, null, answers.goalValue().ordinal(), chosen -> {
            answers.setGoal(goals[chosen].name());
            renderBar();
        });
        group.setBackgroundResource(R.drawable.bg_group);
        group.setClipToOutline(true);
        content.addView(group);
        content.addView(PageUi.text(this, getString(R.string.choice_goal_scope), R.style.Text_Caption));
    }

    private void chooseMode(UserProfile profile, String[] modes) {
        ChoiceSheet.show(this, getString(R.string.ux_program_mode), getString(R.string.choice_mode_scope), modes,
                getResources().getStringArray(R.array.plan_mode_details), profile.planModeValue().ordinal(),
                R.string.change_program_mode, chosen -> {
                    AppData.get().plans().saveChoice(PlanStore.Choice.MODE,
                            UserProfile.PlanMode.values()[chosen].name(), () -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    redraw();
                                    showMessage(R.string.gx_couldnt_save);
                                }
                            });
                    redraw();
                });
    }

    /** Whether a new plan would come out of the answers. A plan only the user changes is never built again. */
    private boolean rebuilds() {
        UserProfile profile = AppData.get().getProfile();
        return profile.hasPlan() && !profile.planLocked();
    }

    private void renderBar() {
        boolean changed = !PlanAnswers.same(answers, AppData.get().getProfile());
        askFirst.setEnabled(changed);
        findViewById(R.id.pageBar).setVisibility(changed ? View.VISIBLE : View.GONE);
        ((Button) findViewById(R.id.pageAction)).setText(rebuilds() ? R.string.plan_see_changes : R.string.save);
    }

    private void save() {
        if (answers.getTrainingDays().isEmpty()) {
            showMessage(R.string.error_no_days);
        } else if (rebuilds()) {
            PlanCompareSheet.show(this, answers, this::saved);
        } else {
            boolean first = !AppData.get().getProfile().hasPlan();
            PlanCompareSheet.save(this, answers, first);
            saved(first);
        }
    }

    private void saved(boolean rebuilt) {
        answers = PlanAnswers.copyOf(AppData.get().getProfile());
        redraw();
        showFeedback(Feedback.Kind.SAVED, getString(rebuilt ? R.string.plan_updated : R.string.bx_saved), 0, null);
    }

    private static int limit(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
