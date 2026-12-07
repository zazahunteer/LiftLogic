package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.PlannedExercise.Role;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The new plan with a focus lift: a heavy and a volume day two days apart, and no day with too much of a muscle. */
public class FocusPlanTest {
    private static final int[][] WEEKS = {{1, 3, 5}, {1, 2, 3}, {2, 3, 6}, {1, 2, 4, 5}, {1, 2, 3, 4}, {1, 2, 3, 5, 6},
            {1, 2, 3, 4, 5}, {1, 2, 3, 4, 5, 6}, {1, 2, 3, 4, 5, 6, 7}};

    private static UserProfile profile(UserProfile.Experience experience, List<String> lifts, int... days) {
        UserProfile profile = EngineWeakSpotsTest.benchFocus(days);
        profile.setExperience(experience.name());
        Map<String, String> goals = new HashMap<>();
        for (String lift : lifts) {
            goals.put(lift, UserProfile.Goal.STRENGTH.name());
        }
        profile.setLiftGoals(goals);
        return profile;
    }

    private static List<DayPlan> plan(UserProfile profile) {
        return new PlanGenerator(true).generate(profile, Gym.conventional(null, false));
    }

    /** The day of the week of every role of a lift. */
    private static Map<Role, Integer> days(List<DayPlan> plan, UserProfile profile, String lift) {
        List<Integer> weekdays = new ArrayList<>(profile.getTrainingDays());
        Map<Role, Integer> result = new EnumMap<>(Role.class);
        for (int i = 0; i < plan.size(); i++) {
            for (PlannedExercise line : plan.get(i).getExercises()) {
                boolean paused = ExerciseCatalog.PAUSED_BENCH.equals(line.getExerciseId()) && lift.equals("bench_press");
                if (line.roleValue() != null && (paused || lift.equals(line.getExerciseId()))) {
                    assertNull(lift + " twice as " + line.getRole(), result.put(line.roleValue(), weekdays.get(i)));
                }
            }
        }
        return result;
    }

    private static int apart(int first, int second) {
        int days = Math.abs(first - second);
        return Math.min(days, 7 - days);
    }

    @Test
    public void benchHasAHeavyAndAVolumeDayTwoDaysApart() {
        for (UserProfile.Experience experience : UserProfile.Experience.values()) {
            for (int[] week : WEEKS) {
                UserProfile profile = profile(experience, Arrays.asList("bench_press"), week);
                Map<Role, Integer> days = days(plan(profile), profile, "bench_press");
                String text = experience + " " + Arrays.toString(week) + " " + days;
                assertNotNull(text, days.get(Role.STRENGTH_PRIORITY));
                assertNotNull(text, days.get(Role.VOLUME_PRIORITY));
                assertTrue(text, apart(days.get(Role.STRENGTH_PRIORITY), days.get(Role.VOLUME_PRIORITY)) >= 2);
            }
        }
    }

    @Test
    public void threeFreeDaysAddALightPausedDay() {
        UserProfile profile = profile(UserProfile.Experience.ADVANCED, Arrays.asList("bench_press"), 1, 3, 5);
        List<DayPlan> plan = plan(profile);
        assertEquals(5, (int) days(plan, profile, "bench_press").get(Role.LIGHT_PRACTICE));
        for (PlannedExercise line : plan.get(2).getExercises()) {
            if (line.roleValue() == Role.LIGHT_PRACTICE) {
                assertEquals(ExerciseCatalog.PAUSED_BENCH, line.getExerciseId());
                assertEquals(4, line.getRir());
            }
        }
    }

    @Test
    public void everyFocusLiftGetsItsOwnHeavyDayWhenThereAreEnoughDays() {
        for (int[] week : WEEKS) {
            UserProfile profile = profile(UserProfile.Experience.INTERMEDIATE, Arrays.asList("bench_press", "squat"), week);
            List<DayPlan> plan = plan(profile);
            String text = Arrays.toString(week) + days(plan, profile, "bench_press") + days(plan, profile, "squat");
            assertNotNull(text, days(plan, profile, "bench_press").get(Role.VOLUME_PRIORITY));
            assertNotNull(text, days(plan, profile, "squat").get(Role.STRENGTH_PRIORITY));
        }
    }

    @Test
    public void noMuscleGetsMoreThanTenSetsInADay() {
        for (UserProfile.Goal goal : UserProfile.Goal.values()) {
            for (UserProfile.Experience experience : UserProfile.Experience.values()) {
                for (int[] week : WEEKS) {
                    UserProfile profile = profile(experience, Arrays.asList("bench_press"), week);
                    profile.setGoal(goal.name());
                    profile.setPriorityMuscles(Arrays.asList(MuscleGroup.CHEST.name(), MuscleGroup.TRICEPS.name()));
                    profile.setSessionMinutes(120);
                    for (DayPlan day : plan(profile)) {
                        assertDayIsNotTooMuch(day, goal + " " + experience + " " + Arrays.toString(week));
                    }
                }
            }
        }
    }

    private static void assertDayIsNotTooMuch(DayPlan day, String text) {
        assertTrue(text, !day.getExercises().isEmpty());
        for (MuscleGroup muscle : MuscleGroup.values()) {
            double sets = 0;
            for (PlannedExercise line : day.getExercises()) {
                Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
                sets += line.getSets() * exercise.muscleShare(muscle);
            }
            assertTrue(text + ": " + sets + " sets of " + muscle + " on " + day.getTitle(), sets <= 10);
        }
    }

    @Test
    public void theBigLiftsSayHowManyRepsToLeave() {
        UserProfile profile = profile(UserProfile.Experience.ADVANCED, Arrays.asList("bench_press"), 1, 2, 4, 5);
        for (DayPlan day : plan(profile)) {
            StringBuilder text = new StringBuilder(day.getTitle()).append(": ");
            int asked = 0;
            for (PlannedExercise line : day.getExercises()) {
                text.append(line.getExerciseId()).append(' ').append(line.getSets()).append("x").append(line.getRepsMin())
                        .append('-').append(line.getRepsMax()).append(" rir ").append(line.getRir()).append(", ");
                asked += line.getRir() >= 0 ? 1 : 0;
            }
            System.out.println(text);
            assertTrue(text.toString(), asked >= 1);
        }
    }
}
