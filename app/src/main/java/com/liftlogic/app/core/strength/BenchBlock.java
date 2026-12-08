package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.engine.ExerciseHistory;
import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.PlannedExercise.Role;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.List;

/**
 * Where the person is in the twelve weeks. The weeks follow the heavy days that were really done, so after a
 * missed week the program goes on from the same place. Only the end follows the calendar: the last four weeks
 * before the date of the goal are always the peak and the test.
 */
public final class BenchBlock {
    private static final int DAYS = 7;
    private static final int PEAK_WEEKS = BenchProgram.WEEKS - BenchProgram.ROUND;

    private final BlockPlan plan;
    private final long today;
    /** Heavy days done since the start. */
    private final int heavyDays;

    private BenchBlock(BlockPlan plan, long today, int heavyDays) {
        this.plan = plan;
        this.today = today;
        this.heavyDays = heavyDays;
    }

    /** @return null when the profile has no bench goal, before its first day, and for a locked plan */
    public static BenchBlock of(UserProfile profile, long today, List<Workout> history, StrengthContext context) {
        BlockPlan plan = profile == null ? null : profile.getBlock();
        Exercise lift = plan == null || !plan.isLiftGoal() ? null : ExerciseCatalog.byId(plan.getExerciseId());
        if (lift == null || profile.planLocked() || today < plan.getStartEpochDay()) {
            return null;
        }
        int heavy = 0;
        for (Workout workout : ExerciseHistory.sessions(lift, history)) {
            PlannedExercise target = workout.getPrescriptions().get(lift.getId());
            long day = context.dayOf(workout);
            boolean counts = day >= plan.getStartEpochDay() && day <= today;
            heavy += counts && target != null && target.roleValue() == Role.STRENGTH_PRIORITY ? 1 : 0;
        }
        return new BenchBlock(plan, today, heavy);
    }

    /** The week before the date of the goal and the week after it: less work is right there. */
    public static boolean isTestWeek(UserProfile profile, long day) {
        BlockPlan plan = profile.getBlock();
        return plan != null && plan.isLiftGoal() && !profile.planLocked() && plan.getGoalEpochDay() > 0
                && Math.abs(plan.getGoalEpochDay() - day) < DAYS;
    }

    public BlockPlan plan() {
        return plan;
    }

    /** The week of the program for the next heavy day, or for a volume day after the last heavy one. */
    public int week(Role role) {
        return week(role == Role.STRENGTH_PRIORITY ? heavyDays : Math.max(0, heavyDays - 1));
    }

    private int week(int done) {
        long left = plan.getGoalEpochDay() - today;
        if (plan.getGoalEpochDay() > 0 && left >= 0 && left < PEAK_WEEKS * DAYS) {
            return BenchProgram.WEEKS - (int) (left / DAYS);
        }
        return done % BenchProgram.ROUND + 1;
    }

    /** True when this lift is planned by the program and not by its usual rep range. */
    public boolean covers(Exercise exercise, Role role) {
        return exercise.getId().equals(plan.getExerciseId())
                && (role == Role.STRENGTH_PRIORITY || role == Role.VOLUME_PRIORITY);
    }

    /** True on the day where the max is tested instead of the volume day. */
    public boolean isTestDay(Role role) {
        return role == Role.VOLUME_PRIORITY && BenchProgram.phase(week(role)) == BenchProgram.Phase.TEST;
    }
}
