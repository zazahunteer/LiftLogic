package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.PlannedExercise.Role;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.SetGoal;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.strength.BenchBlock;
import com.liftlogic.app.core.strength.BenchProgram;
import com.liftlogic.app.core.strength.GoalForecast;
import com.liftlogic.app.core.strength.LiftTimeline;
import com.liftlogic.app.core.strength.StrengthContext;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

/**
 * Twelve weeks of the bench goal from the journal of the owner, workout after workout, with the engine that the
 * app will use. The person of this test gets 0.2 percent stronger a week and does what is asked.
 */
public class BenchGoalRunTest {
    private static final Exercise BENCH = ExerciseCatalog.byId(ExerciseCatalog.BENCH);
    private static final long START = LocalDate.of(2027, 1, 4).toEpochDay();
    private static final double GROWTH = 0.002;
    private final Gym gym = Gym.conventional(null, false);
    private final List<Workout> history = EngineComparisonTest.journal();
    private final UserProfile profile = new UserProfile();

    private StrengthContext context(long day) {
        StrengthContext context = StrengthContext.of(day, ZoneOffset.UTC, UserProfile.Experience.INTERMEDIATE);
        return context.withBlock(BenchBlock.of(profile, day, history, context));
    }

    private Prescription target(long day, String exerciseId, Role role, int sets, int low, int high, int rir) {
        PlannedExercise line = new PlannedExercise(exerciseId, sets);
        line.setRepsMin(low);
        line.setRepsMax(high);
        line.setRir(rir);
        line.setRole(role.name());
        return new ProgressionEngine(context(day)).prescribe(ExerciseCatalog.byId(exerciseId), line, false, history, gym,
                null);
    }

    /** @return the smallest number of reps that were left in a set */
    private double lift(long day, Prescription target, double max) {
        Workout workout = new Workout();
        workout.setId("w" + day);
        workout.setEpochDay(day);
        workout.setDateMillis(day * 86_400_000L);
        workout.setFinished(true);
        SessionTargets.freeze(workout, target, 180);
        SessionTargets.remember(workout, target);
        double least = 100;
        for (int i = 0; i < target.getSets(); i++) {
            SetGoal goal = target.goalOf(i);
            double left = 30 * (max * (1 - 0.0075 * i) / goal.getWeight() - 1) + 1 - goal.getReps();
            least = Math.min(least, left);
            SetEntry set = new SetEntry(target.getExerciseId(), goal.getWeight(), goal.getReps(),
                    (int) Math.max(0, Math.round(left - 0.95)), i);
            set.setEffortRecorded(i == 0);
            workout.getSets().add(set);
        }
        history.add(workout);
        return least;
    }

    private static String text(Prescription target) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < target.getSets(); i++) {
            SetGoal goal = target.goalOf(i);
            int same = 1;
            while (i + 1 < target.getSets() && target.goalOf(i + 1).getWeight() == goal.getWeight()) {
                i++;
                same++;
            }
            text.append(text.length() == 0 ? "" : " + ").append(same).append("x").append(goal.getReps()).append("x")
                    .append(String.format(Locale.US, "%.1f", goal.getWeight()));
        }
        return text.toString();
    }

    @Test
    public void theTwelveWeeksOfTheOwner() {
        BlockPlan block = new BlockPlan(BenchProgram.WEEKS, START);
        block.setKind(BlockPlan.LIFT_GOAL);
        block.setExerciseId(BENCH.getId());
        block.setGoalKg(150);
        block.setGoalEpochDay(START + 12 * 7 - 1);
        block.setTimesAWeek(3);
        profile.setBlock(block);
        LiftTimeline before = LiftTimeline.of(BENCH, history, context(START));
        double start = before.today().max();
        GoalForecast forecast = GoalForecast.of(before.today(), StrengthContext.usualGrowth(
                UserProfile.Experience.INTERMEDIATE), 150, 12);
        System.out.printf(Locale.US, "start %.1f, in 12 weeks %.0f-%.0f, chance of 150: %.0f%%, even chance in %d weeks%n",
                start, forecast.low, forecast.high, forecast.chance * 100, GoalForecast.weeksToEvenChance(before.today(),
                        StrengthContext.usualGrowth(UserProfile.Experience.INTERMEDIATE), 150));
        double best = 135;
        for (int week = 1; week <= BenchProgram.WEEKS; week++) {
            long day = START + (week - 1) * 7L;
            double max = start * Math.exp(GROWTH * (week - 1));
            assertEquals(week, context(day).block().week(Role.STRENGTH_PRIORITY));
            Prescription heavy = target(day, BENCH.getId(), Role.STRENGTH_PRIORITY, 4, 3, 5, 2);
            assertTrue("a cap above the best weight", heavy.goalOf(0).getWeight() <= Math.max(best * 1.05, best + 2.5));
            double left = lift(day, heavy, max);
            best = Math.max(best, heavy.goalOf(0).getWeight());
            Prescription light = target(day + 2, ExerciseCatalog.PAUSED_BENCH, Role.LIGHT_PRACTICE, 3, 3, 3, 4);
            if (week < BenchProgram.WEEKS) {
                lift(day + 2, light, max * 0.93);
            }
            boolean test = context(day + 4).block().isTestDay(Role.VOLUME_PRIORITY);
            assertEquals(week == BenchProgram.WEEKS, test);
            Prescription volume = target(day + 4, BENCH.getId(), Role.VOLUME_PRIORITY, 4, 8, 10, 2);
            System.out.printf(Locale.US, "%d | %s | %s | %s | least left %.1f%n", week, text(heavy), text(volume),
                    week < BenchProgram.WEEKS ? text(light) : "-", left);
            assertTrue("week " + week + " left " + left, left >= 0);
            if (!test) {
                assertTrue("volume of week " + week, lift(day + 4, volume, max) >= 0);
            }
        }
    }
}
