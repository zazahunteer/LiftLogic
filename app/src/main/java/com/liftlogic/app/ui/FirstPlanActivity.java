package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;

import com.google.android.material.chip.ChipGroup;
import com.google.gson.Gson;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PlanAnswers;
import com.liftlogic.app.core.engine.PlanGenerator;
import com.liftlogic.app.core.engine.SessionTime;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.views.WorkoutBar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The first plan in four short steps: the goal, the days, the time, and the plan itself with its pictures.
 * Nothing is saved before the last step. Everything else about a plan has a good answer already and waits in
 * Plan settings.
 */
public final class FirstPlanActivity extends BaseActivity {
    private static final String EXTRA_NEW_ACCOUNT = "new_account";
    private static final String STATE_STEP = "step";
    private static final String STATE_ANSWERS = "answers";
    private static final int GOAL = 0;
    private static final int DAYS = 1;
    private static final int TIME = 2;
    private static final int PLAN = 3;
    private static final int STEPS = 4;
    private static final int[] MINUTES = {30, 45, 60, 75};

    private UserProfile answers;
    private int step;
    /** The furthest step that was open. An answer is marked only on a step the user has already answered. */
    private int furthest;
    private boolean newAccount;
    private LinearLayout content;
    private Button next;
    private OnBackPressedCallback stepBack;

    /** @param newAccount true right after signing up: there is no screen to go back to */
    static Intent intent(Context context, boolean newAccount) {
        return new Intent(context, FirstPlanActivity.class).putExtra(EXTRA_NEW_ACCOUNT, newAccount);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireData()) {
            return;
        }
        newAccount = getIntent().getBooleanExtra(EXTRA_NEW_ACCOUNT, false);
        answers = state == null ? PlanAnswers.copyOf(AppData.get().getProfile())
                : new Gson().fromJson(state.getString(STATE_ANSWERS), UserProfile.class);
        step = state == null ? GOAL : state.getInt(STATE_STEP);
        furthest = step;
        setContentView(R.layout.activity_first_plan);
        setUpToolbar(R.string.title_first_setup, true);
        padBottom(R.id.stepButtons);
        content = findViewById(R.id.stepAnswers);
        next = findViewById(R.id.stepNext);
        findViewById(R.id.stepLater).setOnClickListener(tapped -> save(false));
        stepBack = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                open(step - 1);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, stepBack);
        open(step);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if (answers != null) {
            out.putInt(STATE_STEP, step);
            out.putString(STATE_ANSWERS, new Gson().toJson(answers));
        }
    }

    @Override
    protected View snackbarAnchor() {
        View buttons = findViewById(R.id.stepButtons);
        return buttons != null && buttons.getVisibility() == View.VISIBLE ? buttons : null;
    }

    private void open(int wanted) {
        step = wanted;
        furthest = Math.max(furthest, step);
        stepBack.setEnabled(step > GOAL);
        // After signing up there is nothing behind the first question.
        getSupportActionBar().setDisplayHomeAsUpEnabled(step > GOAL || !newAccount);
        getSupportActionBar().setTitle(getString(R.string.first_step, step + 1, STEPS));
        float[] done = new float[STEPS];
        for (int i = 0; i <= step; i++) {
            done[i] = 1;
        }
        ((WorkoutBar) findViewById(R.id.stepBar)).show(done);

        content.removeAllViews();
        findViewById(R.id.stepLater).setVisibility(step == PLAN ? View.VISIBLE : View.GONE);
        findViewById(R.id.stepButtons).setVisibility(step == DAYS || step == PLAN ? View.VISIBLE : View.GONE);
        switch (step) {
            case GOAL:
                askGoal();
                break;
            case DAYS:
                askDays();
                break;
            case TIME:
                askTime();
                break;
            default:
                showPlan();
        }
        findViewById(R.id.stepScroll).scrollTo(0, 0);
    }

    private void ask(int question, int note) {
        TextView title = findViewById(R.id.stepTitle);
        title.setText(question);
        ((TextView) findViewById(R.id.stepNote)).setText(note);
        // TalkBack says the new question: the step before it is gone from the screen.
        ViewCompat.setAccessibilityPaneTitle(findViewById(R.id.stepScroll), getString(question));
    }

    private void askGoal() {
        ask(R.string.first_goal, R.string.first_goal_note);
        int[] notes = {R.string.goal_muscle_note, R.string.goal_strength_note, R.string.goal_general_note,
                R.string.goal_endurance_note};
        LinearLayout group = Rows.group(content);
        for (UserProfile.Goal goal : UserProfile.Goal.values()) {
            answer(group, PageUi.goal(this, goal.name()), getString(notes[goal.ordinal()]),
                    furthest > GOAL && answers.goalValue() == goal, () -> answers.setGoal(goal.name()));
        }
    }

    private void askDays() {
        ask(R.string.first_days, R.string.first_days_note);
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
                        // Saved from Monday on, whatever day the row of chips starts with.
                        Collections.sort(chosen);
                        answers.setTrainingDays(chosen);
                    });
        }
        next.setText(R.string.first_next);
        next.setOnClickListener(tapped -> {
            if (answers.getTrainingDays().isEmpty()) {
                showMessage(R.string.error_no_days);
            } else {
                open(TIME);
            }
        });
    }

    private void askTime() {
        ask(R.string.first_time, R.string.first_time_note);
        LinearLayout group = Rows.group(content);
        for (int minutes : MINUTES) {
            int exercises = SessionTime.exercisesFor(minutes);
            answer(group, getString(R.string.setup_minutes_value, minutes),
                    Formats.count(this, R.plurals.ux_exercises, exercises),
                    furthest > TIME && answers.getSessionMinutes() == minutes, () -> {
                        answers.setSessionMinutes(minutes);
                        answers.setExercisesPerSession(exercises);
                    });
        }
    }

    /** One tap answers and goes on. Coming back, the given answer has a tick. */
    private void answer(LinearLayout group, CharSequence title, CharSequence note, boolean given, Runnable take) {
        View row = Rows.add(group, 0, title, note, null, () -> {
            take.run();
            open(step + 1);
        });
        if (given) {
            ((ImageView) row.findViewById(R.id.rowChevron)).setImageResource(R.drawable.ic_check);
            ViewCompat.setStateDescription(row, getString(R.string.first_answer_given));
        }
    }

    private void showPlan() {
        ask(R.string.first_plan, R.string.first_plan_note);
        AppData data = AppData.get();
        List<DayPlan> plan = new PlanGenerator().generate(PlanAnswers.tryOut(answers, data.getProfile()),
                data.gyms().forTraining());
        for (int i = 0; i < plan.size(); i++) {
            DayPlan day = plan.get(i);
            View card = LayoutInflater.from(this).inflate(R.layout.item_first_day, content, false);
            ((TextView) card.findViewById(R.id.dayTitle)).setText(Formats.dayName(this, i, day.getTitle()));
            String meta = PlanWords.muscles(this, day) + "\n" + PlanWords.size(this, day);
            ((TextView) card.findViewById(R.id.dayMeta)).setText(meta);
            PictureStrip.show(card.findViewById(R.id.dayPictures), PictureStrip.exercises(day));
            content.addView(card);
        }
        next.setText(data.finishedWorkouts().isEmpty() ? R.string.first_start : R.string.start_workout);
        next.setOnClickListener(tapped -> save(true));
    }

    private void save(boolean start) {
        PlanCompareSheet.save(this, answers, true);
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        if (start) {
            startActivity(new Intent(this, WorkoutActivity.class).putExtra(WorkoutActivity.EXTRA_PLAN_INDEX, 0));
        }
        finish();
    }
}
