package com.liftlogic.app.core.strength;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.engine.ProgressionEngine;
import com.liftlogic.app.core.engine.SessionTargets;
import com.liftlogic.app.core.engine.TrainingBlock;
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

import com.google.gson.Gson;

import org.junit.Test;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** The twelve weeks of a bench goal: the weights of the control example, the order of the weeks and the test day. */
public class BenchProgramTest {
    private static final Exercise BENCH = ExerciseCatalog.byId("bench_press");
    private static final long START = 20_800;
    private final Gym gym = Gym.conventional(null, false);
    private final List<Workout> history = new ArrayList<>();
    private final UserProfile profile = profile(0);

    private static UserProfile profile(long goalDay) {
        UserProfile profile = new UserProfile();
        BlockPlan block = new BlockPlan(BenchProgram.WEEKS, START);
        block.setKind(BlockPlan.LIFT_GOAL);
        block.setExerciseId(BENCH.getId());
        block.setGoalKg(150);
        block.setGoalEpochDay(goalDay);
        profile.setBlock(block);
        return profile;
    }

    private static StrengthContext context(long day) {
        return StrengthContext.of(day, ZoneOffset.UTC, UserProfile.Experience.ADVANCED);
    }

    private static String text(List<SetGoal> goals) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < goals.size(); i++) {
            SetGoal goal = goals.get(i);
            int same = 1;
            while (i + 1 < goals.size() && goals.get(i + 1).getWeight() == goal.getWeight()
                    && goals.get(i + 1).getReps() == goal.getReps()) {
                i++;
                same++;
            }
            text.append(text.length() == 0 ? "" : ", ").append(same).append(" x ").append(goal.getReps()).append(" x ")
                    .append(goal.getWeight());
        }
        return text.toString();
    }

    private String week(int week, Role role) {
        double max = 146 * Math.exp(0.002 * (week - 1));
        return text(BenchProgram.goals(week, role, false, max, 0, BENCH, gym));
    }

    /** The control example: max 146 kg, growth 0.2 percent a week, plates of 1.25 kg, without the cap. */
    @Test
    public void theControlExample() {
        assertEquals("1 x 5 x 122.5, 3 x 5 x 112.5", week(1, Role.STRENGTH_PRIORITY));
        assertEquals("4 x 9 x 107.5", week(1, Role.VOLUME_PRIORITY));
        assertEquals("1 x 3 x 130.0, 3 x 4 x 117.5", week(5, Role.STRENGTH_PRIORITY));
        assertEquals("4 x 7 x 112.5", week(5, Role.VOLUME_PRIORITY));
        assertEquals("1 x 2 x 140.0, 3 x 3 x 122.5", week(9, Role.STRENGTH_PRIORITY));
        assertEquals("3 x 6 x 115.0", week(9, Role.VOLUME_PRIORITY));
    }

    @Test
    public void theCapHoldsTheHeavySet() {
        List<SetGoal> goals = BenchProgram.goals(9, Role.STRENGTH_PRIORITY, false, 148.3, 137.5, BENCH, gym);
        assertEquals(137.5, goals.get(0).getWeight(), 0);
    }

    @Test
    public void shortOnTimeKeepsTheHeavyDayAndOneSetOfVolume() {
        assertEquals(4, BenchProgram.goals(2, Role.STRENGTH_PRIORITY, true, 146, 0, BENCH, gym).size());
        assertEquals(1, BenchProgram.goals(2, Role.VOLUME_PRIORITY, true, 146, 0, BENCH, gym).size());
    }

    @Test
    public void everyWeekOfEveryPhaseCanBeLoadedWithBigPlates() {
        Gym big = Gym.conventional(null, false);
        big.getPlates().removeIf(stack -> stack.getWeight() < 2.5);
        for (int week = 1; week <= BenchProgram.WEEKS; week++) {
            for (Role role : new Role[]{Role.STRENGTH_PRIORITY, Role.VOLUME_PRIORITY}) {
                for (SetGoal goal : BenchProgram.goals(week, role, false, 131.3, 0, BENCH, big)) {
                    assertEquals("week " + week, 0, (goal.getWeight() - 20) % 5, 1e-9);
                    assertTrue(goal.getReps() >= 1 && goal.getReps() <= 10);
                }
            }
        }
    }

    private int week(long day, Role role) {
        return BenchBlock.of(profile, day, history, context(day)).week(role);
    }

    private void did(long day, Role role) {
        did(day, role, 5, 120);
    }

    private void did(long day, Role role, int reps, double kg) {
        Workout workout = new Workout();
        workout.setId("w" + day);
        workout.setDateMillis(day * 86_400_000L);
        workout.setFinished(true);
        SetEntry set = new SetEntry(BENCH.getId(), kg, reps, 2, 0);
        set.setEffortRecorded(true);
        workout.getSets().add(set);
        SessionTargets.freeze(workout, new Prescription(BENCH.getId(), kg, reps, 1, Prescription.Reason.BLOCK_WEEK)
                .withRole(role.name()), 180);
        history.add(workout);
    }

    @Test
    public void aMissedWeekIsNotSkipped() {
        assertEquals(1, week(START, Role.STRENGTH_PRIORITY));
        did(START, Role.STRENGTH_PRIORITY);
        assertEquals("the volume day belongs to the heavy day before it", 1, week(START + 3, Role.VOLUME_PRIORITY));
        did(START + 3, Role.VOLUME_PRIORITY);
        assertEquals(2, week(START + 7, Role.STRENGTH_PRIORITY));
        assertEquals("three weeks later it is still week 2", 2, week(START + 28, Role.STRENGTH_PRIORITY));
    }

    @Test
    public void withoutADateTheFirstEightWeeksGoRound() {
        for (int i = 0; i < 8; i++) {
            assertEquals(i + 1, week(START + i * 7L, Role.STRENGTH_PRIORITY));
            did(START + i * 7L, Role.STRENGTH_PRIORITY);
        }
        assertEquals(1, week(START + 56, Role.STRENGTH_PRIORITY));
        assertEquals(8, week(START + 59, Role.VOLUME_PRIORITY));
    }

    @Test
    public void theLastFourWeeksBeforeTheDateAreThePeakAndTheTest() {
        long goal = START + 12 * 7 - 1;
        profile.getBlock().setGoalEpochDay(goal);
        assertEquals(1, week(START, Role.STRENGTH_PRIORITY));
        assertEquals("even when many weeks were missed", 9, week(START + 8 * 7, Role.STRENGTH_PRIORITY));
        assertEquals(12, week(goal - 6, Role.STRENGTH_PRIORITY));
        assertEquals(12, week(goal, Role.VOLUME_PRIORITY));
        BenchBlock last = BenchBlock.of(profile, goal, history, context(goal));
        assertTrue(last.isTestDay(Role.VOLUME_PRIORITY));
        assertFalse(last.isTestDay(Role.STRENGTH_PRIORITY));
    }

    @Test
    public void anOlderVersionSeesNoBlockAndReadsTheRest() {
        assertNull(TrainingBlock.of(profile, START));
        // The rule of the older version, before the kind existed: 4 to 8 weeks or nothing.
        assertTrue(BenchProgram.WEEKS > TrainingBlock.MAX_WEEKS);
        BlockPlan old = new Gson().fromJson("{\"weeks\":6,\"startEpochDay\":20000}", BlockPlan.class);
        assertFalse(old.isLiftGoal());
        assertEquals(6, old.getWeeks());
    }

    @Test
    public void theEngineAsksForDifferentSetsAndTheWorkoutKeepsThem() {
        did(START - 7, Role.STRENGTH_PRIORITY, 5, 122.5);
        PlannedExercise line = new PlannedExercise(BENCH.getId(), 4);
        line.setRepsMin(3);
        line.setRepsMax(5);
        line.setRole(Role.STRENGTH_PRIORITY.name());
        StrengthContext context = context(START);
        context = context.withBlock(BenchBlock.of(profile, START, history, context));
        Prescription target = new ProgressionEngine(context).prescribe(BENCH, line, false, history, gym, null);
        assertEquals(4, target.getGoals().size());
        assertTrue(target.goalOf(0).getWeight() > target.goalOf(1).getWeight());
        assertEquals("an older version shows the lighter sets", target.goalOf(3).getWeight(), target.getWeight(), 0);
        assertEquals("an extra set repeats the last target", target.goalOf(3).getWeight(), target.goalOf(9).getWeight(), 0);

        Workout workout = new Workout();
        SessionTargets.freeze(workout, target, 180);
        SessionTargets.remember(workout, target);
        Prescription again = SessionTargets.restore(workout, BENCH.getId(), 90);
        assertEquals(text(target.getGoals()), text(again.getGoals()));
        assertEquals(Role.STRENGTH_PRIORITY.name(), again.getRole());
        assertEquals(Prescription.Reason.BLOCK_WEEK, again.getReason());
        assertEquals(2, again.withSets(2).getGoals().size());
    }

    /** The heavy set has fewer reps than the lighter ones after it. That is the plan and not a failure. */
    @Test
    public void aHeavyDoubleIsNotAFailedTriple() {
        did(START, Role.STRENGTH_PRIORITY, 5, 125);
        double before = LiftTimeline.of(BENCH, history, context(START + 7)).today().max();
        Workout workout = new Workout();
        workout.setId("double");
        workout.setDateMillis((START + 7) * 86_400_000L);
        SetEntry set = new SetEntry(BENCH.getId(), 140, 2, 0, 0);
        set.setEffortRecorded(false);
        workout.getSets().add(set);
        List<SetGoal> goals = new ArrayList<>();
        goals.add(new SetGoal(140, 2, 1));
        goals.add(new SetGoal(122.5, 3, 3));
        SessionTargets.freeze(workout, new Prescription(BENCH.getId(), 122.5, 3, 2, Prescription.Reason.BLOCK_WEEK)
                .withGoals(goals), 180);
        history.add(workout);
        assertTrue(LiftTimeline.of(BENCH, history, context(START + 7)).today().max() >= before - 0.5);
    }

    @Test
    public void theFirstPausedWorkoutStartsALittleLighterAndThenHasItsOwnNumbers() {
        did(START - 3, Role.STRENGTH_PRIORITY, 5, 122.5);
        PlannedExercise line = new PlannedExercise(ExerciseCatalog.PAUSED_BENCH, 3);
        line.setRepsMin(3);
        line.setRepsMax(3);
        line.setRir(4);
        Exercise paused = ExerciseCatalog.byId(ExerciseCatalog.PAUSED_BENCH);
        ProgressionEngine engine = new ProgressionEngine(context(START));
        double first = engine.prescribe(paused, line, false, history, gym, null).getWeight();
        assertTrue("first " + first, first >= 110 && first <= 117.5);
        Workout own = new Workout();
        own.setId("own");
        own.setDateMillis((START - 1) * 86_400_000L);
        SetEntry set = new SetEntry(ExerciseCatalog.PAUSED_BENCH, 90, 3, 2, 0);
        set.setEffortRecorded(true);
        own.getSets().add(set);
        history.add(own);
        assertTrue(engine.prescribe(paused, line, false, history, gym, null).getWeight() < 95);
    }

    @Test
    public void theTestGoesUpInThreeStepsAndNeverChasesAFarGoal() {
        assertEquals("1 x 1 x 135.0, 1 x 1 x 142.5, 1 x 1 x 150.0", text(BenchProgram.testDay(149, 150, BENCH, gym)));
        List<SetGoal> far = BenchProgram.testDay(140, 170, BENCH, gym);
        assertEquals(140, far.get(2).getWeight(), 0);
        assertTrue(BenchProgram.mayTryAgain(true, 1));
        assertFalse(BenchProgram.mayTryAgain(true, 0));
        assertFalse(BenchProgram.mayTryAgain(true, null));
        assertFalse(BenchProgram.mayTryAgain(false, 0));
    }
}
