package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.TrainingPause;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * What the widget on the home screen has to know. It is saved on the phone, because the widget is drawn
 * also when the app is not running, and it stays right for later days: a rest day becomes a training day
 * at midnight without the app. The names of the fields are saved and must not change.
 */
public final class NextWorkout {
    public enum Kind { NO_PLAN, ACTIVE, DONE, REST_DAY, READY, PAUSE }

    /** Days of the week, 1 is Monday. Empty: no schedule, so every day may be a training day. */
    public List<Integer> trainingDays = new ArrayList<>();
    /** The pauses of the plan. Null in a copy that an older version saved is no pause. */
    public List<TrainingPause> pauses = new ArrayList<>();
    /** The day of the plan that comes next, from 0. -1 without a plan. */
    public int nextIndex = -1;
    public String nextTitle;
    public int nextExercises;

    /** The running workout, or the last one that was finished. */
    public boolean active;
    public int workoutIndex = -1;
    public String workoutTitle;
    public int setsDone;
    /** 0 when an exercise has no saved target. */
    public int setsPlanned;
    /** The day of the finished workout as days since 1970-01-01. */
    public long finishedDay = -1;

    public static NextWorkout of(UserProfile profile, List<Workout> workouts, ZoneId zone) {
        NextWorkout next = new NextWorkout();
        next.trainingDays.addAll(profile.getTrainingDays());
        next.pauses.addAll(profile.getPauses());
        DayPlan day = profile.nextDay();
        if (day != null) {
            next.nextIndex = Math.floorMod(profile.getNextPlanIndex(), profile.getPlan().size());
            next.nextTitle = day.getTitle();
            next.nextExercises = day.getExercises().size();
        }
        Workout shown = null;
        for (Workout workout : workouts) {
            if (!workout.isFinished()) {
                shown = workout;
                break;
            }
            if (shown == null || workout.getDateMillis() > shown.getDateMillis()) {
                shown = workout;
            }
        }
        if (shown != null) {
            next.active = !shown.isFinished();
            next.workoutIndex = shown.getPlanIndex();
            next.workoutTitle = shown.getPlanTitle();
            next.setsDone = shown.workSets().size();
            next.setsPlanned = plannedSets(shown);
            next.finishedDay = next.active ? -1 : ProgressData.day(shown, zone);
        }
        return next;
    }

    public Kind on(LocalDate today) {
        if (active) {
            return Kind.ACTIVE;
        }
        if (finishedDay == today.toEpochDay()) {
            return Kind.DONE;
        }
        if (nextIndex < 0) {
            return Kind.NO_PLAN;
        }
        if (PauseCalendar.of(pauses).isPaused(today.toEpochDay())) {
            return Kind.PAUSE;
        }
        return trainingDays.isEmpty() || trainingDays.contains(today.getDayOfWeek().getValue()) ? Kind.READY
                : Kind.REST_DAY;
    }

    /** The last day of the pause of this day. Asked only on a paused day. */
    public long pausedUntil(LocalDate today) {
        return PauseCalendar.of(pauses).on(today.toEpochDay()).getToEpochDay();
    }

    /** The next training day after today, or null without a schedule or a plan. */
    public LocalDate dateAfter(LocalDate today) {
        if (trainingDays.isEmpty() || nextIndex < 0) {
            return null;
        }
        return LocalDate.ofEpochDay(PauseCalendar.of(pauses).nextTraining(trainingDays, today.toEpochDay() + 1));
    }

    /** All sets of a workout, or 0 when an exercise has no saved target and the total is not reliable. */
    public static int plannedSets(Workout workout) {
        int total = 0;
        for (String id : workout.getExerciseOrder()) {
            PlannedExercise line = workout.getPrescriptions().get(id);
            if (line == null) {
                return 0;
            }
            total += Math.max(line.getSets(), workout.plannedSetsDone(id));
        }
        return total;
    }
}
