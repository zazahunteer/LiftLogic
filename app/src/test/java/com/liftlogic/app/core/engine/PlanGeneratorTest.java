package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The answers of the user must change the plan, and the plan must fit into the answers. */
public class PlanGeneratorTest {
    private static final List<Integer> THREE_DAYS = Arrays.asList(1, 3, 5);

    private final Gym gym = TestData.fullGym();

    private static UserProfile profile(List<Integer> days, UserProfile.Goal goal,
                                       UserProfile.Experience experience, int exercises, int minutes) {
        UserProfile profile = new UserProfile();
        profile.setTrainingDays(new ArrayList<>(days));
        profile.setGoal(goal.name());
        profile.setExperience(experience.name());
        profile.setExercisesPerSession(exercises);
        profile.setSessionMinutes(minutes);
        return profile;
    }

    private static UserProfile profile(UserProfile.Goal goal, UserProfile.Experience experience) {
        return profile(THREE_DAYS, goal, experience, 5, 60);
    }

    private List<DayPlan> plan(UserProfile profile) {
        return new PlanGenerator().generate(profile, gym);
    }

    private static List<PlannedExercise> lines(List<DayPlan> plan) {
        List<PlannedExercise> lines = new ArrayList<>();
        for (DayPlan day : plan) {
            lines.addAll(day.getExercises());
        }
        return lines;
    }

    private static Set<String> ids(List<DayPlan> plan) {
        Set<String> ids = new HashSet<>();
        for (PlannedExercise line : lines(plan)) {
            ids.add(line.getExerciseId());
        }
        return ids;
    }

    private static int sets(List<DayPlan> plan) {
        int sets = 0;
        for (PlannedExercise line : lines(plan)) {
            sets += line.getSets();
        }
        return sets;
    }

    /** The average of the middle of the rep range over all exercises with a weight. */
    private static double reps(List<DayPlan> plan) {
        double sum = 0;
        int count = 0;
        for (PlannedExercise line : lines(plan)) {
            if (ExerciseCatalog.byId(line.getExerciseId()).isWeighted()) {
                sum += (line.getRepsMin() + line.getRepsMax()) / 2.0;
                count++;
            }
        }
        return sum / count;
    }

    private static double rest(List<DayPlan> plan) {
        double sum = 0;
        for (PlannedExercise line : lines(plan)) {
            sum += line.getRestSeconds();
        }
        return sum / lines(plan).size();
    }

    private static List<List<Integer>> everyWeek() {
        List<List<Integer>> weeks = new ArrayList<>();
        for (int mask = 1; mask < 128; mask++) {
            List<Integer> week = new ArrayList<>();
            for (int day = 1; day <= 7; day++) {
                if ((mask & (1 << (day - 1))) != 0) {
                    week.add(day);
                }
            }
            weeks.add(week);
        }
        return weeks;
    }

    @Test
    public void everyGoalGivesItsOwnRepsRestAndExercises() {
        UserProfile.Experience level = UserProfile.Experience.INTERMEDIATE;
        List<DayPlan> strength = plan(profile(UserProfile.Goal.STRENGTH, level));
        List<DayPlan> muscle = plan(profile(UserProfile.Goal.HYPERTROPHY, level));
        List<DayPlan> general = plan(profile(UserProfile.Goal.GENERAL, level));
        List<DayPlan> endurance = plan(profile(UserProfile.Goal.MUSCULAR_ENDURANCE, level));

        assertTrue(reps(strength) + 1 < reps(muscle));
        assertTrue(reps(muscle) < reps(general));
        assertTrue(reps(general) + 1 < reps(endurance));

        assertTrue(rest(strength) > rest(muscle));
        assertTrue(rest(muscle) > rest(general));
        assertTrue(rest(general) > rest(endurance));

        assertTrue(sets(muscle) > sets(general));
        assertNotEquals(ids(strength), ids(muscle));
        assertNotEquals(ids(muscle), ids(general));
        assertNotEquals(ids(strength), ids(endurance));
    }

    @Test
    public void strengthTrainsTheMainLiftsHeavy() {
        List<DayPlan> plan = plan(profile(UserProfile.Goal.STRENGTH, UserProfile.Experience.INTERMEDIATE));
        Set<String> ids = ids(plan);
        assertTrue(ids.toString(), ids.containsAll(Arrays.asList("squat", "bench_press", "deadlift")));
        for (PlannedExercise line : lines(plan)) {
            if ("squat".equals(line.getExerciseId())) {
                assertTrue(line.getRepsMax() <= 6);
                assertTrue(line.getRestSeconds() >= 180);
            }
        }
    }

    @Test
    public void aStrengthLiftIsHeavyInsideAMusclePlan() {
        UserProfile profile = profile(UserProfile.Goal.HYPERTROPHY, UserProfile.Experience.INTERMEDIATE);
        profile.getLiftGoals().put("overhead_press", "STRENGTH");
        for (PlannedExercise line : lines(plan(profile))) {
            if ("overhead_press".equals(line.getExerciseId())) {
                assertTrue(line.getRepsMax() <= 6);
                return;
            }
        }
        throw new AssertionError("the lift the user cares about is not in the plan");
    }

    @Test
    public void aBeginnerGetsNoHardExerciseWhenThereIsAnEasierOne() {
        Set<String> hard = new HashSet<>(Arrays.asList("deadlift", "front_squat", "pull_up", "chin_up", "dip",
                "nordic_curl", "ab_wheel_rollout", "hanging_leg_raise", "skull_crusher", "pike_push_up"));
        for (UserProfile.Goal goal : UserProfile.Goal.values()) {
            Set<String> found = ids(plan(profile(goal, UserProfile.Experience.BEGINNER)));
            found.retainAll(hard);
            assertTrue(goal + " " + found, found.isEmpty());
        }
        // At home with only a bar for pull-ups there is nothing easier, so the pull-up stays.
        List<DayPlan> home = new PlanGenerator().generate(profile(UserProfile.Goal.HYPERTROPHY,
                UserProfile.Experience.BEGINNER), TestData.gym(Equipment.PULLUP_BAR));
        assertTrue(ids(home).contains("pull_up"));
    }

    @Test
    public void experienceAddsSets() {
        int beginner = sets(plan(profile(THREE_DAYS, UserProfile.Goal.HYPERTROPHY, UserProfile.Experience.BEGINNER, 6, 90)));
        int middle = sets(plan(profile(THREE_DAYS, UserProfile.Goal.HYPERTROPHY, UserProfile.Experience.INTERMEDIATE, 6, 90)));
        int advanced = sets(plan(profile(THREE_DAYS, UserProfile.Goal.HYPERTROPHY, UserProfile.Experience.ADVANCED, 6, 90)));
        assertTrue(beginner + " " + middle, beginner < middle);
        assertTrue(middle + " " + advanced, middle < advanced);
    }

    @Test
    public void everyDayFitsIntoTheTimeOfTheUser() {
        for (UserProfile.Goal goal : UserProfile.Goal.values()) {
            for (UserProfile.Experience experience : UserProfile.Experience.values()) {
                for (int minutes : new int[]{20, 30, 45, 60, 90}) {
                    for (int days = 1; days <= 7; days++) {
                        List<Integer> week = new ArrayList<>();
                        for (int day = 1; day <= days; day++) {
                            week.add(day);
                        }
                        UserProfile profile = profile(week, goal, experience, 8, minutes);
                        List<DayPlan> plan = plan(profile);
                        assertEquals(days, plan.size());
                        for (DayPlan day : plan) {
                            assertFalse(day.getExercises().isEmpty());
                            assertTrue(goal + " " + experience + " " + minutes + ": " + day.getMinutesHigh(),
                                    day.getMinutesHigh() <= minutes);
                        }
                    }
                }
            }
        }
    }

    @Test
    public void lessTimeMeansLessWorkAndMoreTimeIsUsed() {
        UserProfile.Goal goal = UserProfile.Goal.HYPERTROPHY;
        UserProfile.Experience level = UserProfile.Experience.INTERMEDIATE;
        int half = sets(plan(profile(THREE_DAYS, goal, level, 6, 30)));
        int hour = sets(plan(profile(THREE_DAYS, goal, level, 6, 60)));
        int long_ = sets(plan(profile(THREE_DAYS, goal, level, 6, 90)));
        assertTrue(half < hour && hour < long_);
    }

    @Test
    public void theOwnRestOfTheUserIsKeptAndCounted() {
        UserProfile quick = profile(UserProfile.Goal.HYPERTROPHY, UserProfile.Experience.INTERMEDIATE);
        quick.setDefaultRestSeconds(45);
        UserProfile slow = profile(UserProfile.Goal.HYPERTROPHY, UserProfile.Experience.INTERMEDIATE);
        slow.setDefaultRestSeconds(240);
        for (PlannedExercise line : lines(plan(quick))) {
            assertEquals("the default of the user must apply", 0, line.getRestSeconds());
        }
        assertTrue(sets(plan(quick)) > sets(plan(slow)));
    }

    @Test
    public void threeDaysWithFiveExercisesCoverEveryMuscleOfABeginner() {
        UserProfile profile = profile(UserProfile.Goal.HYPERTROPHY, UserProfile.Experience.BEGINNER);
        assertEquals(new ArrayList<MuscleGroup>(), PlanCoverage.of(plan(profile), profile).missing());
    }

    @Test
    public void aShortPlanSaysWhatIsMissingAndWhatHelps() {
        UserProfile profile = profile(Arrays.asList(1, 4), UserProfile.Goal.HYPERTROPHY,
                UserProfile.Experience.INTERMEDIATE, 4, 30);
        PlanCoverage now = PlanCoverage.of(plan(profile), profile);
        assertFalse(now.missing().isEmpty());
        List<PlanCoverage.Option> options = PlanCoverage.options(profile, gym, now);
        assertFalse(options.isEmpty());
        for (PlanCoverage.Option option : options) {
            UserProfile changed = option.applyTo(profile);
            assertEquals(option.missing, PlanCoverage.of(plan(changed), changed).missing().size());
            assertTrue(option.missing < now.missing().size());
        }
        // Only a preview: the answers of the user stay as they were.
        assertEquals(Arrays.asList(1, 4), profile.getTrainingDays());
        assertEquals(30, profile.getSessionMinutes());
        assertEquals(4, profile.getExercisesPerSession());
    }

    @Test
    public void theWeeklyNormGrowsWithExperienceAndIsHighestForMuscle() {
        int before = 0;
        for (UserProfile.Experience experience : UserProfile.Experience.values()) {
            int muscle = VolumeCalculator.targetFor(MuscleGroup.BACK, profile(UserProfile.Goal.HYPERTROPHY, experience)).min;
            int general = VolumeCalculator.targetFor(MuscleGroup.BACK, profile(UserProfile.Goal.GENERAL, experience)).min;
            assertTrue(muscle > before && general < muscle);
            before = muscle;
        }
    }

    @Test
    public void theDeadliftComesOnceAWeek() {
        for (UserProfile.Experience experience : UserProfile.Experience.values()) {
            int times = 0;
            for (PlannedExercise line : lines(plan(profile(UserProfile.Goal.STRENGTH, experience)))) {
                times += "deadlift".equals(line.getExerciseId()) ? 1 : 0;
            }
            assertTrue(experience + " " + times, times <= 1);
        }
    }

    @Test
    public void noMuscleGetsMoreThanItsRange() {
        for (List<Integer> week : everyWeek()) {
            for (UserProfile.Experience experience : UserProfile.Experience.values()) {
                UserProfile profile = profile(week, UserProfile.Goal.HYPERTROPHY, experience, 6, 90);
                PlanCoverage coverage = PlanCoverage.of(plan(profile), profile);
                for (MuscleGroup muscle : MuscleGroup.values()) {
                    double max = VolumeCalculator.targetFor(muscle, profile).max;
                    assertTrue(week + " " + experience + " " + muscle + " " + coverage.sets(muscle),
                            coverage.sets(muscle) <= max + 2);
                }
            }
        }
    }

    @Test
    public void theNumberOfDaysDecidesTheStructure() {
        assertEquals("[FULL, FULL, FULL]", kinds(1, 3, 5));
        assertEquals("[PUSH, PULL, LEGS]", kinds(1, 2, 3));
        assertEquals("[FULL, FULL]", kinds(1, 4));
        assertEquals("[UPPER, LOWER]", kinds(6, 7));
        assertEquals("[UPPER, LOWER, UPPER, LOWER]", kinds(1, 2, 4, 5));
        assertEquals("[UPPER, LOWER, PUSH, PULL, LEGS]", kinds(1, 2, 3, 4, 5));
        assertEquals("[PUSH, PULL, LEGS, PUSH, PULL, LEGS]", kinds(1, 2, 3, 4, 5, 6));
    }

    private String kinds(Integer... days) {
        List<String> kinds = new ArrayList<>();
        for (DayPlan day : plan(profile(Arrays.asList(days), UserProfile.Goal.HYPERTROPHY,
                UserProfile.Experience.INTERMEDIATE, 5, 60))) {
            kinds.add(day.getKind());
        }
        return kinds.toString();
    }

    @Test
    public void daysOfOneKindAreNotCopies() {
        List<DayPlan> plan = plan(profile(UserProfile.Goal.HYPERTROPHY, UserProfile.Experience.INTERMEDIATE));
        for (int first = 0; first < plan.size(); first++) {
            for (int second = first + 1; second < plan.size(); second++) {
                Set<String> same = ids(plan.subList(first, first + 1));
                same.retainAll(ids(plan.subList(second, second + 1)));
                assertTrue(same.toString(), same.size() <= 1);
                assertNotEquals(plan.get(first).getTitle(), plan.get(second).getTitle());
            }
        }
    }

    @Test
    public void bigMusclesRestBetweenNeighbouringDays() {
        for (List<Integer> week : everyWeek()) {
            List<DayPlan> plan = plan(profile(week, UserProfile.Goal.HYPERTROPHY,
                    UserProfile.Experience.INTERMEDIATE, 6, 60));
            for (int i = 0; i < week.size() && week.size() > 1; i++) {
                int next = (i + 1) % week.size();
                if (Math.floorMod(week.get(next) - week.get(i), 7) != 1) {
                    continue;
                }
                Set<MuscleGroup> both = bigMuscles(plan.get(i));
                both.retainAll(bigMuscles(plan.get(next)));
                assertTrue(week + " " + both, both.isEmpty());
            }
        }
    }

    private static Set<MuscleGroup> bigMuscles(DayPlan day) {
        Set<MuscleGroup> muscles = new HashSet<>();
        for (PlannedExercise line : day.getExercises()) {
            Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
            if (!exercise.getPrimary().isSmall()) {
                muscles.add(exercise.getPrimary());
            }
        }
        return muscles;
    }

    @Test
    public void theSameAnswersGiveTheSamePlan() {
        UserProfile profile = profile(UserProfile.Goal.GENERAL, UserProfile.Experience.ADVANCED);
        Gson gson = new Gson();
        assertEquals(gson.toJson(plan(profile)), gson.toJson(plan(profile)));
    }

    @Test
    public void aPlanSavedByAnOlderVersionStillReads() {
        DayPlan old = new Gson().fromJson("{\"title\":\"Chest, Back, Quads\",\"exercises\":"
                + "[{\"exerciseId\":\"bench_press\",\"sets\":3,\"rir\":-1}],\"minutesLow\":0,\"minutesHigh\":0}", DayPlan.class);
        assertEquals("Chest, Back, Quads", old.getTitle());
        assertEquals(null, old.getKind());
        assertEquals(3, old.getExercises().get(0).getSets());
    }

    /** The setup asks for the time only, the number of exercises follows from it. */
    @Test
    public void moreTimeMeansMoreExercises() {
        assertEquals("the default profile", new UserProfile().getExercisesPerSession(),
                SessionTime.exercisesFor(new UserProfile().getSessionMinutes()));
        assertEquals(3, SessionTime.exercisesFor(30));
        assertEquals(8, SessionTime.exercisesFor(120));
        for (int minutes = 30; minutes < 120; minutes += 15) {
            assertTrue(SessionTime.exercisesFor(minutes) <= SessionTime.exercisesFor(minutes + 15));
        }
    }
}
