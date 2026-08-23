package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * How much of the own plan is done in one week. A group compares these numbers, so a beginner with
 * three finished workouts out of three stands above someone who lifts twice as much but skips days.
 */
public final class PlanFulfilment {
    private static final int WEEK = 7;

    /** Workouts the plan asks for in a week. 0 without a plan. */
    public final int planned;
    /** Workouts of the plan that were done, never more than planned. */
    public final int done;
    /** 0 to 100. A workout counts with the share of its sets that was done. */
    public final int percent;

    private PlanFulfilment(int planned, List<Double> shares) {
        this.planned = planned;
        shares.sort(Collections.reverseOrder());
        List<Double> counted = shares.subList(0, Math.min(planned, shares.size()));
        done = counted.size();
        double sum = 0;
        for (double share : counted) {
            sum += share;
        }
        // Rounded down: 100 only when everything is done. The tiny part repairs sums like 2.9999999.
        percent = planned == 0 ? 0 : (int) (sum * 100 / planned + 1e-6);
    }

    /** @param weekStart the first day of the week, as days since 1970-01-01 */
    public static PlanFulfilment of(List<Workout> workouts, UserProfile profile, long weekStart) {
        List<Double> shares = new ArrayList<>();
        for (Workout workout : workouts) {
            boolean thisWeek = workout.getEpochDay() >= weekStart && workout.getEpochDay() < weekStart + WEEK;
            if (thisWeek && workout.isFinished() && workout.getPlanIndex() >= 0 && !workout.workSets().isEmpty()) {
                shares.add(share(workout));
            }
        }
        return new PlanFulfilment(profile.hasPlan() ? asked(profile, weekStart) : 0, shares);
    }

    /** Workouts the plan asks for in this week. Paused days ask for nothing. */
    private static int asked(UserProfile profile, long weekStart) {
        boolean noSchedule = profile.getTrainingDays().isEmpty();
        PauseCalendar pauses = PauseCalendar.of(profile.getPauses());
        int paused = pauses.pausedDays(weekStart, weekStart + WEEK - 1);
        if (paused == 0) {
            return noSchedule ? profile.getPlan().size() : profile.getTrainingDays().size();
        }
        return noSchedule ? Math.round(profile.getPlan().size() * (float) (WEEK - paused) / WEEK)
                : pauses.expected(profile.getTrainingDays(), weekStart, weekStart + WEEK - 1);
    }

    /**
     * The share of the sets the app asked for on that day, so an easy day done to the end is a full one.
     * An exercise that was taken out does not count: nobody should train a painful place for a table.
     */
    private static double share(Workout workout) {
        int asked = 0;
        int done = 0;
        for (String id : workout.getExerciseOrder()) {
            PlannedExercise line = workout.getPrescriptions().get(id);
            if (line != null && !SlotReplacement.isClosed(workout, id)) {
                asked += line.getSets();
                done += Math.min(line.getSets(), workout.plannedSetsDone(id));
            }
        }
        // Workouts of older versions have no stored targets.
        return asked == 0 ? 1 : (double) done / asked;
    }
}
