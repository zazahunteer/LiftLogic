package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.PlannedExercise.Role;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/** The week around a bench goal: two or three bench days, a few exercises that help, and enough back. */
public class BenchGoalPlanTest {
    private static final int[][] WEEKS = {{1, 3, 5}, {1, 2, 3}, {1, 2, 4, 5}, {1, 2, 3, 5, 6}, {1, 2, 3, 4, 5, 6}};

    static UserProfile goal(int timesAWeek, UserProfile.Experience experience, int... days) {
        UserProfile profile = EngineWeakSpotsTest.benchFocus(days);
        profile.getLiftGoals().clear();
        profile.setExperience(experience.name());
        BlockPlan block = new BlockPlan(12, 20_800);
        block.setKind(BlockPlan.LIFT_GOAL);
        block.setExerciseId(ExerciseCatalog.BENCH);
        block.setTimesAWeek(timesAWeek);
        profile.setBlock(block);
        return profile;
    }

    private static List<DayPlan> plan(UserProfile profile) {
        return BenchGoalPlan.build(profile, Gym.conventional(null, false));
    }

    private static int count(List<DayPlan> plan, Role role) {
        int count = 0;
        for (DayPlan day : plan) {
            for (PlannedExercise line : day.getExercises()) {
                count += line.roleValue() == role ? 1 : 0;
            }
        }
        return count;
    }

    @Test
    public void twoTimesAWeekHasNoLightDayAndThreeTimesHasOne() {
        for (UserProfile.Experience experience : UserProfile.Experience.values()) {
            for (int[] week : WEEKS) {
                String text = experience + Arrays.toString(week);
                List<DayPlan> two = plan(goal(2, experience, week));
                assertEquals(text, 1, count(two, Role.STRENGTH_PRIORITY));
                assertEquals(text, 1, count(two, Role.VOLUME_PRIORITY));
                assertEquals(text, 0, count(two, Role.LIGHT_PRACTICE));
            }
            assertEquals(1, count(plan(goal(3, experience, 1, 3, 5)), Role.LIGHT_PRACTICE));
        }
    }

    @Test
    public void theBackGetsAtLeastAsMuchAsTheChestAndTheTricepsIsThere() {
        for (UserProfile.Experience experience : UserProfile.Experience.values()) {
            for (int[] week : WEEKS) {
                for (int times = 2; times <= 3; times++) {
                    UserProfile profile = goal(times, experience, week);
                    List<DayPlan> plan = plan(profile);
                    String text = experience + Arrays.toString(week) + times;
                    double chest = BenchGoalPlan.sets(plan, MuscleGroup.CHEST);
                    double back = BenchGoalPlan.sets(plan, MuscleGroup.BACK);
                    assertTrue(text + " chest " + chest + ", back " + back, back >= chest);
                    assertTrue(text, helpers(plan, MuscleGroup.CHEST) >= 1);
                    assertTrue(text, helpers(plan, MuscleGroup.TRICEPS) >= 1);
                }
            }
        }
    }

    @Test
    public void theHelpersHaveSixToTwelveRepsAndTheDaysKeepTheirLimits() {
        for (UserProfile.Goal main : UserProfile.Goal.values()) {
            for (int[] week : WEEKS) {
                UserProfile profile = goal(3, UserProfile.Experience.INTERMEDIATE, week);
                profile.setGoal(main.name());
                for (DayPlan day : plan(profile)) {
                    for (MuscleGroup muscle : MuscleGroup.values()) {
                        assertTrue(main + " " + muscle, PlanAdjuster.setsOn(day, muscle) <= PlanDay.MOST_SETS_A_MUSCLE);
                    }
                    for (PlannedExercise line : day.getExercises()) {
                        assertHelper(line);
                    }
                }
            }
        }
    }

    private static void assertHelper(PlannedExercise line) {
        Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
        MuscleGroup muscle = exercise.getPrimary();
        boolean helps = muscle == MuscleGroup.CHEST || muscle == MuscleGroup.TRICEPS || muscle == MuscleGroup.BACK;
        if (line.roleValue() != null || !exercise.isWeighted() || !helps) {
            return;
        }
        String text = line.getExerciseId() + " " + line.getRepsMin() + "-" + line.getRepsMax();
        assertTrue(text, line.getRepsMin() >= 6 && line.getRepsMax() <= 12 && line.getRepsMax() - line.getRepsMin() >= 2);
        assertTrue(text, line.getRir() == 1 || line.getRir() == 2);
    }

    private static int helpers(List<DayPlan> plan, MuscleGroup muscle) {
        int count = 0;
        for (DayPlan day : plan) {
            for (PlannedExercise line : day.getExercises()) {
                count += line.roleValue() == null
                        && ExerciseCatalog.byId(line.getExerciseId()).getPrimary() == muscle ? 1 : 0;
            }
        }
        return count;
    }
}
