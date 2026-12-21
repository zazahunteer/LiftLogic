package com.liftlogic.app.ui;

import android.content.Intent;

import com.google.gson.Gson;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PlanGenerator;
import com.liftlogic.app.core.engine.ProgressionEngine;
import com.liftlogic.app.core.engine.QuickReplacement;
import com.liftlogic.app.core.engine.SessionBuilder;
import com.liftlogic.app.core.engine.SessionTargets;
import com.liftlogic.app.core.engine.ShortSession;
import com.liftlogic.app.core.engine.SlotReplacement;
import com.liftlogic.app.core.engine.TargetBasis;
import com.liftlogic.app.core.model.BodyArea;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.core.readiness.TrainingAdvice;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Starts a workout from a day of the plan and gives every exercise in it a target. */
final class SessionSetup {
    /** The time the user has today, in minutes. Without it the whole day is asked for. */
    static final String EXTRA_TIME = "time_today";

    private final BaseActivity screen;
    private final SessionBuilder sessionBuilder = new SessionBuilder();
    private final ProgressionEngine engine = new ProgressionEngine();

    SessionSetup(BaseActivity screen) {
        this.screen = screen;
    }

    /**
     * The gym of the workout in progress, or of the next one. No inventory is needed: the convention
     * allows all equipment and keeps the user's own saved steps (from the snapshot of this session,
     * or the old gym) when they exist.
     */
    static Gym gymOf(Workout workout) {
        AppData data = AppData.get();
        if (workout == null) {
            return data.gyms().forTraining();
        }
        return data.gyms().conventional(workout.getGymSnapshot() != null ? workout.getGymSnapshot()
                : findGym(workout.getGymId()));
    }

    private static Gym findGym(String gymId) {
        for (Gym candidate : AppData.get().gyms().all()) {
            if (candidate.getId() != null && candidate.getId().equals(gymId)) {
                return candidate;
            }
        }
        return AppData.get().gyms().active();
    }

    static Gym copyOf(Gym gym) {
        return new Gson().fromJson(new Gson().toJson(gym), Gym.class);
    }

    /** Only what the user chose: a block with its easy week, or a lighter day. Readiness alone changes nothing. */
    private static TrainingAdvice advice() {
        return AppData.get().days().adviceToday();
    }

    /** Replacements for the exercises of this workout, with the first weight for each. */
    static QuickReplacement replacements(Workout workout) {
        AppData data = AppData.get();
        return new QuickReplacement(data.finishedWorkouts(), gymOf(workout), data.getProfile().planLocked(), advice());
    }

    /**
     * Starts a new workout. With a plan day the exercises come from the session builder.
     *
     * @param start says which day of the plan, and how much time there is for it
     */
    Workout create(Intent start, Gym gym) {
        AppData data = AppData.get();
        int planIndex = start.getIntExtra(WorkoutActivity.EXTRA_PLAN_INDEX, -1);
        Workout created = new Workout();
        created.setId(data.newWorkoutId());
        created.setDateMillis(System.currentTimeMillis());
        created.setEpochDay(LocalDate.now().toEpochDay());
        // Only a real saved gym is recorded by id and name; the convention is not a place.
        created.setGymId(Gym.CONVENTION_ID.equals(gym.getId()) ? null : gym.getId());
        created.setGymName(gym.getName());
        created.setGymSnapshot(copyOf(gym));
        created.setZoneId(ZoneId.systemDefault().getId());

        // The number is kept only when the rules allowed showing it.
        ReadinessSnapshot readiness = data.getReadiness();
        if (readiness.showScore) {
            created.setReadinessScore(readiness.displayScore());
        }
        List<DayPlan> plan = data.getProfile().getPlan();
        if (planIndex >= 0 && planIndex < plan.size()) {
            fillFromPlan(created, planIndex, gym, start.getIntExtra(EXTRA_TIME, 0));
        }
        data.saveWorkout(created);
        return created;
    }

    private void fillFromPlan(Workout created, int planIndex, Gym gym, int minutes) {
        UserProfile profile = AppData.get().getProfile();
        DayPlan whole = profile.getPlan().get(planIndex);
        ShortSession less = minutes <= 0 ? null : ShortSession.of(whole, profile, usualRest(), minutes);
        DayPlan day = less == null ? whole : less.day;
        created.setShortMinutes(less == null ? 0 : less.minutes);
        created.setPlanIndex(planIndex);
        // The name and the revision stay with the workout, also when the plan is replaced later.
        created.setPlanTitle(day.getTitle());
        created.setPlanRevision(profile.getPlanRevision());
        int replaced = 0;
        for (SessionBuilder.Item item : sessionBuilder.build(day, gym, profile, AppData.get().finishedWorkouts(),
                advice())) {
            created.getExerciseOrder().add(item.exercise.getId());
            if (less != null) {
                // Later the target would come from the plan, and the plan still has all the sets.
                SessionTargets.freeze(created, item.target, item.planned, day, profile, usualRest());
                SessionTargets.remember(created, item.target);
            }
            if (item.substituted) {
                replaced++;
            }
        }
        if (replaced > 0) {
            // Only exclusions replace an exercise now; inventory no longer does.
            screen.showMessage(screen.getResources()
                    .getQuantityString(R.plurals.gx_excluded_replaced, replaced, replaced));
        }
    }

    /** One row for every exercise of the workout, in its order. */
    List<WorkoutRow> rows(Workout workout, Gym gym, List<BodyArea> painful) {
        List<WorkoutRow> rows = new ArrayList<>();
        List<Workout> history = AppData.get().finishedWorkouts();
        for (String id : workout.getExerciseOrder()) {
            Exercise exercise = ExerciseCatalog.byId(id);
            if (exercise == null) {
                continue;
            }
            Prescription target = target(workout, exercise, gym, history);
            String note = null;
            if (SlotReplacement.isClosed(workout, id)) {
                int logged = workout.setsOf(id).size();
                target = target.withSets(Math.max(1, logged));
                note = screen.getString(R.string.gx_closed_original,
                        screen.getResources().getQuantityString(R.plurals.planned_sets, logged, logged));
            } else if (workout.getSubstitutions().containsKey(id)) {
                Exercise replaced = ExerciseCatalog.byId(workout.getSubstitutions().get(id));
                note = screen.getString(R.string.gx_replaced_from,
                        replaced == null ? workout.getSubstitutions().get(id) : ExerciseWords.name(screen, replaced));
            }
            rows.add(new WorkoutRow(exercise, target, TargetBasis.of(exercise, target, history), note,
                    PainText.mark(screen, exercise, painful)));
            SessionTargets.remember(workout, target);
        }
        return rows;
    }

    /** The target the workout started with, or a new one from the progression engine. */
    private Prescription target(Workout workout, Exercise exercise, Gym gym, List<Workout> history) {
        Prescription target = SessionTargets.restore(workout, exercise.getId(), usualRest());
        if (target != null) {
            return target;
        }
        UserProfile profile = AppData.get().getProfile();
        DayPlan day = planDay(workout);
        // A line of the plan may carry its own rep range, effort and rest.
        PlannedExercise planned = plannedLine(day, exercise.getId());
        target = planned == null
                ? engine.prescribe(exercise, history, gym, PlanGenerator.SETS_PER_EXERCISE, advice())
                : engine.prescribe(exercise, planned, profile.planLocked(), history, gym, advice());
        SessionTargets.freeze(workout, target, planned, day, profile, usualRest());
        return target;
    }

    private int usualRest() {
        return new Prefs(screen).getRestSeconds();
    }

    /** The day of the plan this workout was started from, or null. */
    private static DayPlan planDay(Workout workout) {
        List<DayPlan> plan = AppData.get().getProfile().getPlan();
        int index = workout.getPlanIndex();
        return index >= 0 && index < plan.size() ? plan.get(index) : null;
    }

    /** The line of the plan for this exercise, or null when it was added or swapped in by hand. */
    private static PlannedExercise plannedLine(DayPlan day, String exerciseId) {
        if (day != null) {
            for (PlannedExercise planned : day.getExercises()) {
                if (planned.getExerciseId().equals(exerciseId)) {
                    return planned;
                }
            }
        }
        return null;
    }
}
