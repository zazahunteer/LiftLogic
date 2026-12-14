package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.PlateStack;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tests of the algorithms: plates, plateau, substitution graph, plan, volume, voice.
 */
public class AlgorithmsTest {
    private static final List<String> NOTHING_BLOCKED = Collections.emptyList();

    @Test
    public void platesWhereTakingTheBiggestFirstFails() {
        List<PlateStack> stacks = Arrays.asList(new PlateStack(25, 1), new PlateStack(10, 3));
        PlateResult result = new PlateCalculator().solve(80, 20, stacks);

        assertTrue(result.isExact());
        assertEquals(Arrays.asList(10.0, 10.0, 10.0), result.getPlatesPerSide());
        assertEquals(80, result.getTotalWeight(), 0.0001);
    }

    @Test
    public void platesUseAsFewPiecesAsPossible() {
        PlateResult result = new PlateCalculator().solve(82.5, 20, TestData.fullGym().getPlates());

        assertTrue(result.isExact());
        assertEquals(Arrays.asList(20.0, 10.0, 1.25), result.getPlatesPerSide());
    }

    @Test
    public void impossibleWeightGivesTheClosestLighterOne() {
        List<PlateStack> stacks = Arrays.asList(new PlateStack(10, 1), new PlateStack(5, 1));
        PlateResult result = new PlateCalculator().solve(63, 20, stacks);

        assertFalse(result.isExact());
        assertEquals(50, result.getTotalWeight(), 0.0001);
        assertEquals(Arrays.asList(10.0, 5.0), result.getPlatesPerSide());
    }

    @Test
    public void barAloneAndNoPlates() {
        PlateCalculator calculator = new PlateCalculator();
        assertTrue(calculator.solve(20, 20, TestData.fullGym().getPlates()).isExact());
        assertTrue(calculator.solve(20, 20, TestData.fullGym().getPlates()).getPlatesPerSide().isEmpty());
        assertFalse(calculator.solve(10, 20, TestData.fullGym().getPlates()).isExact());

        PlateResult noPlates = calculator.solve(60, 20, new ArrayList<PlateStack>());
        assertFalse(noPlates.isExact());
        assertEquals(20, noPlates.getTotalWeight(), 0.0001);
    }

    @Test
    public void slopeOfAStraightLine() {
        assertEquals(1, PlateauDetector.slope(Arrays.asList(1.0, 2.0, 3.0, 4.0)), 0.0001);
        assertEquals(0, PlateauDetector.slope(Arrays.asList(5.0, 5.0, 5.0)), 0.0001);
        assertEquals(0, PlateauDetector.slope(Arrays.asList(5.0)), 0.0001);
        assertEquals(-2, PlateauDetector.slope(Arrays.asList(10.0, 8.0, 6.0)), 0.0001);
    }

    @Test
    public void trendOfTheLastFiveSessions() {
        List<Double> sameWeight = Arrays.asList(80.0, 80.0, 80.0, 80.0, 80.0);

        assertEquals(PlateauDetector.Trend.NOT_ENOUGH_DATA, PlateauDetector.analyze(
                Arrays.asList(100.0, 100.0, 100.0, 100.0), Arrays.asList(80.0, 80.0, 80.0, 80.0)));
        assertEquals(PlateauDetector.Trend.PLATEAU, PlateauDetector.analyze(
                Arrays.asList(100.0, 100.0, 100.5, 100.0, 100.0), sameWeight));
        assertEquals(PlateauDetector.Trend.PROGRESSING, PlateauDetector.analyze(
                Arrays.asList(100.0, 101.0, 102.0, 103.0, 104.0), sameWeight));
        assertEquals(PlateauDetector.Trend.REGRESSING, PlateauDetector.analyze(
                Arrays.asList(104.0, 102.0, 100.0, 98.0, 96.0), sameWeight));
        // The score dipped, but the weight on the bar went up: still progress.
        assertEquals(PlateauDetector.Trend.PROGRESSING, PlateauDetector.analyze(
                Arrays.asList(104.0, 104.0, 104.0, 100.0, 101.0),
                Arrays.asList(80.0, 80.0, 80.0, 82.5, 82.5)));
    }

    @Test
    public void catalogLinksPointToRealExercises() {
        for (ExerciseCatalog.Link link : ExerciseCatalog.links()) {
            assertNotNull(link.from, ExerciseCatalog.byId(link.from));
            assertNotNull(link.to, ExerciseCatalog.byId(link.to));
            assertTrue(link.distance > 0);
        }
        for (Exercise exercise : ExerciseCatalog.all()) {
            assertTrue(exercise.getId(), exercise.getMinReps() < exercise.getMaxReps());
        }
    }

    @Test
    public void dijkstraFindsTheShortestWay() {
        Map<String, Integer> distances = new SubstitutionGraph().shortestDistances("bench_press");

        assertEquals(Integer.valueOf(0), distances.get("bench_press"));
        assertEquals(Integer.valueOf(1), distances.get("db_bench_press"));
        assertEquals(Integer.valueOf(2), distances.get("incline_db_press"));
        // Two ways lead to the push-up, both through one stop: 1 + 2.
        assertEquals(Integer.valueOf(3), distances.get("push_up"));
        // The cable fly is 3 away through the dumbbell press, not 6 through the push-up.
        assertEquals(Integer.valueOf(3), distances.get("cable_fly"));
        assertNull(distances.get("squat"));
    }

    @Test
    public void substituteDependsOnTheGym() {
        SubstitutionGraph graph = new SubstitutionGraph();
        Exercise bench = ExerciseCatalog.byId("bench_press");

        assertEquals("db_bench_press",
                graph.findSubstitute(bench, TestData.gym(Equipment.DUMBBELLS), NOTHING_BLOCKED).getId());
        assertEquals("push_up",
                graph.findSubstitute(bench, TestData.gym(), NOTHING_BLOCKED).getId());
        assertEquals("incline_db_press", graph.findSubstitute(bench, TestData.gym(Equipment.DUMBBELLS),
                Arrays.asList("db_bench_press")).getId());

        // Without any equipment there is nothing for the back.
        assertNull(graph.findSubstitute(ExerciseCatalog.byId("barbell_row"), TestData.gym(), NOTHING_BLOCKED));

        List<Exercise> forSquat = graph.alternatives(ExerciseCatalog.byId("squat"),
                TestData.fullGym(), NOTHING_BLOCKED, 3);
        assertEquals(3, forSquat.size());
        for (Exercise exercise : forSquat) {
            assertEquals(MuscleGroup.QUADS, exercise.getPrimary());
        }
    }

    private UserProfile profile(int days, int perSession, MuscleGroup... priority) {
        UserProfile profile = new UserProfile();
        List<Integer> trainingDays = new ArrayList<>();
        for (int day = 1; day <= days; day++) {
            trainingDays.add(day);
        }
        profile.setTrainingDays(trainingDays);
        profile.setExercisesPerSession(perSession);
        // The numbers in these tests are the weekly norms of this level.
        profile.setExperience(UserProfile.Experience.INTERMEDIATE.name());
        List<String> names = new ArrayList<>();
        for (MuscleGroup muscle : priority) {
            names.add(muscle.name());
        }
        profile.setPriorityMuscles(names);
        return profile;
    }

    private double plannedSets(List<DayPlan> plan, MuscleGroup muscle) {
        double sets = 0;
        for (DayPlan day : plan) {
            for (PlannedExercise planned : day.getExercises()) {
                sets += planned.getSets() * ExerciseCatalog.byId(planned.getExerciseId()).muscleShare(muscle);
            }
        }
        return sets;
    }

    @Test
    public void planFillsEveryDayWithoutRepeatsInsideADay() {
        List<DayPlan> plan = new PlanGenerator().generate(profile(4, 5), TestData.fullGym());

        assertEquals(4, plan.size());
        for (DayPlan day : plan) {
            assertEquals(5, day.getExercises().size());
            assertFalse(day.getTitle().isEmpty());
            Set<String> ids = new HashSet<>();
            for (PlannedExercise planned : day.getExercises()) {
                assertTrue(ids.add(planned.getExerciseId()));
            }
        }
        for (MuscleGroup muscle : MuscleGroup.values()) {
            assertTrue(muscle.name(), plannedSets(plan, muscle) > 0);
        }
    }

    @Test
    public void planUsesOnlyWhatTheGymHasAndSkipsExcludedExercises() {
        Gym home = TestData.gym(Equipment.DUMBBELLS, Equipment.PULLUP_BAR);
        UserProfile profile = profile(3, 6);
        profile.setExcludedExercises(Arrays.asList("goblet_squat", "push_up"));

        List<DayPlan> plan = new PlanGenerator().generate(profile, home);

        assertEquals(3, plan.size());
        for (DayPlan day : plan) {
            for (PlannedExercise planned : day.getExercises()) {
                Exercise exercise = ExerciseCatalog.byId(planned.getExerciseId());
                assertTrue(exercise.getName(), home.has(exercise.getEquipment()));
                assertFalse(profile.isExcluded(exercise.getId()));
            }
        }
    }

    @Test
    public void priorityMusclesGetMoreSets() {
        List<DayPlan> normal = new PlanGenerator().generate(profile(4, 5), TestData.fullGym());
        List<DayPlan> withPriority = new PlanGenerator().generate(
                profile(4, 5, MuscleGroup.CALVES), TestData.fullGym());

        assertTrue(plannedSets(withPriority, MuscleGroup.CALVES) > plannedSets(normal, MuscleGroup.CALVES));
    }

    @Test
    public void planWithNoPossibleExerciseIsEmpty() {
        UserProfile profile = profile(3, 5);
        List<String> everything = new ArrayList<>();
        for (Exercise exercise : ExerciseCatalog.all()) {
            everything.add(exercise.getId());
        }
        profile.setExcludedExercises(everything);

        assertTrue(new PlanGenerator().generate(profile, TestData.fullGym()).isEmpty());
    }

    @Test
    public void setsCountFullForTheMainMuscleAndHalfForHelpers() {
        List<Workout> workouts = Arrays.asList(
                TestData.workout(100, "bench_press", 80, 8, 2, 3),
                TestData.workout(101, "triceps_pushdown", 30, 12, 2, 2),
                TestData.workout(90, "bench_press", 80, 8, 2, 3));

        Map<MuscleGroup, Double> sets = VolumeCalculator.setsPerMuscle(workouts, 95, 101);

        assertEquals(3.0, sets.get(MuscleGroup.CHEST), 0.0001);
        assertEquals(3.5, sets.get(MuscleGroup.TRICEPS), 0.0001);
        assertEquals(1.5, sets.get(MuscleGroup.SHOULDERS), 0.0001);
        assertEquals(0.0, sets.get(MuscleGroup.QUADS), 0.0001);
    }

    @Test
    public void targetsAndStatus() {
        UserProfile profile = profile(3, 5, MuscleGroup.QUADS);
        profile.getExtraSets().put(MuscleGroup.CHEST.name(), 2);

        VolumeCalculator.Target chest = VolumeCalculator.targetFor(MuscleGroup.CHEST, profile);
        VolumeCalculator.Target quads = VolumeCalculator.targetFor(MuscleGroup.QUADS, profile);
        VolumeCalculator.Target calves = VolumeCalculator.targetFor(MuscleGroup.CALVES, profile);

        assertEquals(10, chest.min);
        assertEquals(20, chest.max);
        assertEquals(12, quads.min);
        assertEquals(4, calves.min);
        assertEquals(VolumeCalculator.Status.BELOW, VolumeCalculator.status(3, calves));
        assertEquals(VolumeCalculator.Status.IN_RANGE, VolumeCalculator.status(12, calves));
        assertEquals(VolumeCalculator.Status.ABOVE, VolumeCalculator.status(12.5, calves));
    }

    @Test
    public void weeklySummary() {
        List<Workout> history = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            history.add(TestData.workout(75 + i * 5, "bench_press", 80, 8, 2, 3));
        }
        UserProfile profile = profile(3, 5);
        WeeklyStats stats = WeeklyStats.build(history, profile, 100);

        // The week is days 94 to 100, so it holds the sessions of day 95 and day 100.
        assertEquals(2, stats.getWorkouts());
        assertEquals(6, stats.getSets());
        assertEquals(6 * 80 * 8, stats.getVolume(), 0.0001);
        assertTrue(stats.getBelow().contains(MuscleGroup.CHEST));
        assertEquals(Arrays.asList(ExerciseCatalog.byId("bench_press")), stats.getStuckExercises());
        assertTrue(stats.toText(profile).contains("Chest (CHEST): 6.0 sets, target 8 to 18"));

        assertEquals(0, WeeklyStats.daysSinceTrained(MuscleGroup.CHEST, history, 100));
        assertEquals(3, WeeklyStats.daysSinceTrained(MuscleGroup.CHEST, history, 103));
        assertEquals(-1, WeeklyStats.daysSinceTrained(MuscleGroup.QUADS, history, 100));
    }

    @Test
    public void recordEventFiresOnlyForABetterSet() {
        List<Workout> history = Arrays.asList(TestData.workout(100, "bench_press", 80, 8, 2, 3));
        RecordTracker tracker = new RecordTracker(history);
        final List<String> events = new ArrayList<>();
        tracker.setListener(new PersonalRecordListener() {
            @Override
            public void onPersonalRecord(String exerciseId, double oldBest, double newBest) {
                events.add(exerciseId + " " + Math.round(oldBest) + " " + Math.round(newBest));
            }
        });

        tracker.onSetLogged(new SetEntry("bench_press", 80, 8, 2, 0));
        tracker.onSetLogged(new SetEntry("squat", 100, 5, 2, 0));
        assertTrue(events.isEmpty());

        tracker.onSetLogged(new SetEntry("bench_press", 82.5, 8, 2, 0));
        tracker.onSetLogged(new SetEntry("bench_press", 82.5, 8, 2, 0));
        assertEquals(Arrays.asList("bench_press 107 110"), events);
    }

    @Test
    public void spokenSets() {
        VoiceSetParser.Result both = VoiceSetParser.parse("80 by 8");
        assertTrue(both.hasWeight);
        assertEquals(80, both.weight, 0.0001);
        assertEquals(8, both.reps);

        VoiceSetParser.Result half = VoiceSetParser.parse("82 and a half times 6");
        assertEquals(82.5, half.weight, 0.0001);
        assertEquals(6, half.reps);

        VoiceSetParser.Result comma = VoiceSetParser.parse("62,5 x 10");
        assertEquals(62.5, comma.weight, 0.0001);

        VoiceSetParser.Result repsOnly = VoiceSetParser.parse("12 reps");
        assertFalse(repsOnly.hasWeight);
        assertEquals(12, repsOnly.reps);

        assertNull(VoiceSetParser.parse("hello"));
        assertNull(VoiceSetParser.parse(null));
    }
}
