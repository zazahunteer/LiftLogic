package com.liftlogic.app.ui;

import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.Comeback;
import com.liftlogic.app.core.engine.NextWorkout;
import com.liftlogic.app.core.engine.ProgressData;
import com.liftlogic.app.core.engine.RestClock;
import com.liftlogic.app.core.engine.SessionBuilder;
import com.liftlogic.app.core.engine.SessionTime;
import com.liftlogic.app.core.engine.ShortSession;
import com.liftlogic.app.core.engine.Supersets;
import com.liftlogic.app.core.engine.WorkoutCompletion;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;
import com.liftlogic.app.data.RestStore;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The main card: what is the next step and how do I take it. It has six faces: the next workout, a workout that
 * goes on, one that was forgotten, one finished today, a rest day and no plan. Each has one main button and at
 * most two quiet ones.
 */
final class TodayHero {
    private final TodayFragment today;
    private final SessionBuilder sessionBuilder = new SessionBuilder();
    private final TextView label;
    private final TextView title;
    private final TextView meta;
    private final LinearLayout pictures;
    private final LinearProgressIndicator progress;
    private final MaterialButton rest;
    private final MaterialButton main;
    private final MaterialButton quiet;
    private final MaterialButton quietToo;

    TodayHero(TodayFragment today, View root) {
        this.today = today;
        label = root.findViewById(R.id.heroLabel);
        title = root.findViewById(R.id.workoutTitle);
        meta = root.findViewById(R.id.workoutMeta);
        pictures = root.findViewById(R.id.heroPictures);
        progress = root.findViewById(R.id.heroProgress);
        rest = root.findViewById(R.id.heroRest);
        main = root.findViewById(R.id.startWorkout);
        quiet = root.findViewById(R.id.heroSecondary);
        quietToo = root.findViewById(R.id.heroTertiary);
        rest.setOnClickListener(button -> {
            Workout active = AppData.get().activeWorkout();
            if (active != null) {
                RestEditor.show((BaseActivity) today.requireActivity(), active);
            }
        });
    }

    void render() {
        AppData data = AppData.get();
        UserProfile profile = data.getProfile();
        Workout active = data.activeWorkout();
        DayPlan day = profile.nextDay();

        progress.setVisibility(View.GONE);
        quiet.setVisibility(View.GONE);
        quietToo.setVisibility(View.GONE);
        PictureStrip.show(pictures, Collections.emptyList());

        if (active != null && !active.getSets().isEmpty()
                && WorkoutCompletion.forgotten(active, System.currentTimeMillis())) {
            renderForgotten(active);
        } else if (active != null) {
            renderActive(active);
        } else if (workoutOfToday() != null) {
            renderFinished(workoutOfToday());
        } else if (day == null) {
            renderNoPlan();
        } else if (PlanPause.isPaused(LocalDate.now())) {
            renderPause(profile, day);
        } else if (isRestDay(profile)) {
            renderRestDay(profile, day);
        } else {
            renderNext(data, profile, day);
        }
        renderRest();
    }

    private String text(int name, Object... parts) {
        return today.getString(name, parts);
    }

    private String count(int plural, int number) {
        return Formats.count(today.requireContext(), plural, number);
    }

    /** @param filled false when nothing has to be done today: the button is there, but it does not call */
    private void mainAction(int text, boolean filled, Runnable run) {
        main.setText(text);
        ButtonStyles.setPrimary(main, filled);
        main.setOnClickListener(view -> run.run());
    }

    private static void quietAction(MaterialButton button, CharSequence text, Runnable run) {
        button.setVisibility(View.VISIBLE);
        button.setText(text);
        button.setOnClickListener(view -> run.run());
    }

    private void renderNext(AppData data, UserProfile profile, DayPlan day) {
        int place = Math.floorMod(profile.getNextPlanIndex(), profile.getPlan().size());
        label.setText(R.string.widget_name);
        title.setText(Formats.dayName(today.requireContext(), place, day.getTitle()));
        List<Exercise> exercises = new ArrayList<>();
        for (SessionBuilder.Item item : sessionBuilder.build(day, data.gyms().forTraining(), profile,
                data.finishedWorkouts(), data.days().adviceToday())) {
            exercises.add(item.exercise);
        }
        int minutes = SessionTime.minutes(day, profile, new Prefs(today.requireContext()).getRestSeconds());
        String block = TrainingBlockActivity.now(today.requireContext(), profile);
        int away = Comeback.daysAway(data.getWorkouts(), LocalDate.now().toEpochDay(), ZoneId.systemDefault());
        String size = count(R.plurals.ux_exercises, exercises.size())
                + (minutes > 0 ? " · " + text(R.string.plan_minutes, minutes) : "")
                + (block == null ? "" : "\n" + block)
                + (away == 0 ? "" : "\n" + count(R.plurals.pause_first_workout, away));
        meta.setText(size);
        PictureStrip.show(pictures, exercises);
        mainAction(R.string.start_workout, true, () -> openWorkout(place));
        // The card names the day, so the button starts it. After a missed workout another day is one tap away.
        quietAction(quiet, text(R.string.other_day), this::chooseDay);
        offerLessTime(day, place);
    }

    /** The same day in less time, only today. A day that is short already has no such button. */
    private void offerLessTime(DayPlan day, int place) {
        List<ShortSession> choices = ShortSheet.choices(today.requireContext(), day);
        if (!choices.isEmpty()) {
            quietAction(quietToo, text(R.string.short_action), () -> ShortSheet.show(
                    (BaseActivity) today.requireActivity(), choices, minutes -> openWorkout(place, minutes)));
        }
    }

    /** No equipment setup is needed: the only missing piece is a program. */
    private void renderNoPlan() {
        label.setText(R.string.get_started);
        title.setText(R.string.rd_set_up_plan);
        meta.setText(R.string.no_plan_meta);
        mainAction(R.string.create_plan, true, () -> today.startActivity(
                FirstPlanActivity.intent(today.requireContext(), false)));
        quietAction(quiet, text(R.string.empty_workout), () -> openWorkout(-1));
    }

    private void renderActive(Workout active) {
        int done = active.workSets().size();
        int planned = NextWorkout.plannedSets(active);
        boolean counts = planned > 0 && planned >= done;
        label.setText(R.string.in_progress_label);
        title.setText(titleOf(active));
        String line = counts ? text(R.string.rd_sets_of_total, done, planned) : count(R.plurals.logged_sets, done);
        meta.setText(active.getEpochDay() == LocalDate.now().toEpochDay() ? line
                : line + " · " + text(R.string.rd_started_on, Formats.day(active.getEpochDay())));
        if (counts) {
            progress.setMax(planned);
            progress.setProgress(done);
            progress.setVisibility(View.VISIBLE);
        }
        mainAction(R.string.resume_workout, true, this::resume);
        String next = nextExercise(active);
        if (next != null) {
            Exercise exercise = ExerciseCatalog.byId(next);
            String name = exercise == null ? next : ExerciseWords.name(today.requireContext(), exercise);
            quietAction(quiet, text(R.string.ux_log_exercise, name), () -> today.startActivity(
                    new Intent(today.requireContext(), WorkoutActivity.class).putExtra("quick_exercise", next)));
        }
        if (active.getSets().isEmpty()) {
            quietAction(quietToo, text(R.string.discard_workout), () -> discard(active));
        }
    }

    /** Hours without a set: the user went home. The length of the workout comes from its sets, not from the clock. */
    private void renderForgotten(Workout active) {
        label.setText(titleOf(active));
        title.setText(text(R.string.forgotten_card, ProgressText.day(ProgressData.day(active, ZoneId.systemDefault()))));
        meta.setText(count(R.plurals.logged_sets, active.workSets().size()));
        mainAction(R.string.forgotten_save, true, () -> finishForgotten(active));
        quietAction(quiet, text(R.string.forgotten_continue), () -> continueForgotten(active));
        quietAction(quietToo, text(R.string.forgotten_delete), () -> discard(active));
    }

    private void finishForgotten(Workout active) {
        if (WorkoutEnd.save(active)) {
            today.startActivity(WorkoutResultActivity.intent(today.requireContext(), active.getId()));
        } else {
            ((BaseActivity) today.requireActivity()).showMessage(R.string.gx_finish_not_saved);
        }
    }

    private void continueForgotten(Workout active) {
        active.setResumedAtMillis(System.currentTimeMillis());
        AppData.get().saveWorkout(active);
        resume();
    }

    private void renderFinished(Workout done) {
        label.setText(R.string.ux_completed_today);
        title.setText(Formats.sessionName(today.requireContext(), done));
        String gym = done.getGymName();
        String line = count(R.plurals.logged_sets, done.workSets().size())
                + (gym == null || gym.isEmpty() ? "" : " · " + gym);
        meta.setText(line);
        mainAction(R.string.ux_view_summary, false, () -> SessionSheet.show(
                (BaseActivity) today.requireActivity(), done, today::render, main));
        quietAction(quiet, text(R.string.ux_start_another), this::chooseDay);
    }

    /** A rest day only when the user's schedule says so. No schedule means no claim. */
    private static boolean isRestDay(UserProfile profile) {
        return !profile.getTrainingDays().isEmpty()
                && !profile.getTrainingDays().contains(LocalDate.now().getDayOfWeek().getValue());
    }

    /** Nothing is expected until the last day of the pause. A workout in it is allowed and does not end it. */
    private void renderPause(UserProfile profile, DayPlan day) {
        int place = Math.floorMod(profile.getNextPlanIndex(), profile.getPlan().size());
        label.setText(R.string.pause_title);
        title.setText(PlanPause.now(today.requireContext()));
        meta.setText(text(R.string.rd_next_session, PlanPause.nextDay(profile),
                Formats.dayName(today.requireContext(), place, day.getTitle())));
        mainAction(R.string.rd_train_anyway, false, () -> openWorkout(place));
        BaseActivity screen = (BaseActivity) today.requireActivity();
        quietAction(quiet, text(R.string.pause_end), () -> PlanPause.end(screen, today::render));
    }

    private void renderRestDay(UserProfile profile, DayPlan day) {
        int place = Math.floorMod(profile.getNextPlanIndex(), profile.getPlan().size());
        label.setText(R.string.rd_scheduled_rest);
        title.setText(R.string.rd_rest_day);
        meta.setText(text(R.string.rd_next_session, PlanPause.nextDay(profile),
                Formats.dayName(today.requireContext(), place, day.getTitle())));
        mainAction(R.string.rd_train_anyway, false, () -> openWorkout(place));
        quietAction(quiet, text(R.string.other_day), this::chooseDay);
        offerLessTime(day, place);
    }

    /** The running rest of the session. On Today it lives in the card, not in a second bar. */
    void renderRest() {
        Workout active = AppData.get().activeWorkout();
        RestStore store = new RestStore(today.requireContext());
        RestClock clock = active == null ? null : store.read();
        long left = clock != null && active.getId().equals(clock.sessionId) ? store.left(clock) : 0;
        rest.setVisibility(left > 0 ? View.VISIBLE : View.GONE);
        if (left > 0) {
            String line = text(R.string.ux_rest_remaining, Formats.clock((int) Math.ceil(left / 1000.0)))
                    + (clock.paused ? text(R.string.ux_paused) : "");
            if (!line.contentEquals(rest.getText())) {
                rest.setText(line);
            }
        }
    }

    /** The exercise of the next set. When all are done, more sets of the first one. */
    @Nullable
    private static String nextExercise(Workout active) {
        if (active.getExerciseOrder().isEmpty()) {
            return null;
        }
        String current = Supersets.current(active);
        return current != null ? current : active.getExerciseOrder().get(0);
    }

    /** The name of the workout in progress: the name it was started with, also if the plan changed since. */
    private String titleOf(Workout active) {
        List<DayPlan> plan = AppData.get().getProfile().getPlan();
        int index = active.getPlanIndex();
        if (active.getPlanTitle() == null && index >= 0 && index < plan.size()) {
            return Formats.dayName(today.requireContext(), index, plan.get(index).getTitle());
        }
        return active.getPlanTitle() == null && index < 0 ? text(R.string.today_in_progress)
                : Formats.sessionName(today.requireContext(), active);
    }

    /** The newest workout that was finished today, or null. */
    @Nullable
    private static Workout workoutOfToday() {
        long epochDay = LocalDate.now().toEpochDay();
        for (Workout workout : AppData.get().getWorkouts()) {
            if (workout.isFinished() && ProgressData.day(workout, ZoneId.systemDefault()) == epochDay) {
                return workout;
            }
        }
        return null;
    }

    private void chooseDay() {
        DaySheet.show((BaseActivity) today.requireActivity(), this::openWorkout, today::render);
    }

    /** Without a day of the plan the screen only opens what is going on and never starts a new workout. */
    private void resume() {
        today.startActivity(new Intent(today.requireContext(), WorkoutActivity.class));
    }

    /** @param planIndex the day of the plan to train, or -1 for a workout without a plan */
    private void openWorkout(int planIndex) {
        openWorkout(planIndex, 0);
    }

    /** @param minutes the time there is today, 0 for the whole day of the plan */
    private void openWorkout(int planIndex, int minutes) {
        today.startActivity(new Intent(today.requireContext(), WorkoutActivity.class)
                .putExtra(WorkoutActivity.EXTRA_PLAN_INDEX, planIndex).putExtra(SessionSetup.EXTRA_TIME, minutes));
    }

    /** Takes a workout away that was not meant. One with sets can be brought back. */
    private void discard(Workout active) {
        AppData.get().deleteWorkout(active);
        today.render();
        if (!active.getSets().isEmpty()) {
            Feedback.undo((BaseActivity) today.requireActivity(), text(R.string.workout_deleted), () -> {
                AppData.get().restoreWorkout(active);
                today.render();
            });
        }
    }
}
