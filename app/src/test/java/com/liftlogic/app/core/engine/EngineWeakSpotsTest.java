package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;
import com.liftlogic.app.core.readiness.TrainingAdvisor;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * What was wrong with the strength engine, measured and kept as numbers. Every test names the
 * present behaviour. When a stage of the engine work repairs one, the test changes to the wanted answer.
 */
public class EngineWeakSpotsTest {

    private static final String BENCH = "bench_press";
    private final ProgressionEngine engine = new ProgressionEngine();

    static UserProfile benchFocus(int... days) {
        UserProfile profile = new UserProfile();
        profile.setExperience(UserProfile.Experience.ADVANCED.name());
        profile.getLiftGoals().put(BENCH, UserProfile.Goal.STRENGTH.name());
        profile.setPriorityMuscles(Collections.singletonList(MuscleGroup.CHEST.name()));
        profile.setSessionMinutes(75);
        profile.setExercisesPerSession(6);
        for (int day : days) {
            profile.getTrainingDays().add(day);
        }
        return profile;
    }

    static Gym gymWithSmallestPlate(double plate) {
        Gym gym = Gym.conventional(null, false);
        gym.getPlates().removeIf(stack -> stack.getWeight() < plate);
        return gym;
    }

    private static List<PlannedExercise> threeHeavyDays() {
        PlannedExercise line = new PlannedExercise(BENCH, 5);
        line.setRepsMin(3);
        line.setRepsMax(5);
        return Arrays.asList(line, line, line);
    }

    private PeopleSimulation oldEngine(double plate) {
        return new PeopleSimulation((history, line, gym, day, hoursShort) ->
                engine.prescribe(PeopleSimulation.BENCH, line, false, history, gym, null),
                gymWithSmallestPlate(plate), threeHeavyDays(), 0, 2, 4);
    }

    @Test
    public void everyBenchDayOfAFocusPlanIsHeavy() {
        int sets = 0;
        for (DayPlan day : new PlanGenerator().generate(benchFocus(1, 3, 5), Gym.conventional(null, false))) {
            for (PlannedExercise line : day.getExercises()) {
                if (BENCH.equals(line.getExerciseId())) {
                    assertEquals("3-5", line.getRepsMin() + "-" + line.getRepsMax());
                    assertEquals("the plan never says how hard, so the app never asks", -1, line.getRir());
                    sets += line.getSets();
                }
            }
        }
        assertEquals("heavy bench sets a week", 14, sets, 1);
    }

    @Test
    public void aChestDayCanHaveFourteenSets() {
        double most = 0;
        for (DayPlan day : new PlanGenerator().generate(benchFocus(1, 2, 3, 5, 6), Gym.conventional(null, false))) {
            double chest = 0;
            for (PlannedExercise line : day.getExercises()) {
                chest += line.getSets() * ExerciseCatalog.byId(line.getExerciseId()).muscleShare(MuscleGroup.CHEST);
            }
            most = Math.max(most, chest);
        }
        assertTrue("most chest sets in a day " + most, most >= 12);
    }

    @Test
    public void manySetsFailForPeopleWhoGrowSlowly() {
        for (double plate : new double[]{1.25, 2.5}) {
            for (double growth : new double[]{0.002, 0.005}) {
                PeopleSimulation.Result result = oldEngine(plate).run(growth);
                System.out.printf("old engine, step %.1f, growth %.1f%%: %s%n", plate * 2, growth * 100, result);
                assertTrue(result.toString(), result.failedShare() > 0.07);
                assertTrue("a growing person is told to deload", result.deloads > 0.01 * result.workouts);
            }
        }
    }

    /** Somebody who never fails and grows faster than any plate: only the plates decide the speed. */
    @Test
    public void thePlatesAndNotThePersonDecideTheSpeed() {
        assertEquals(10, gainInThirteenWeeks(1.25), 2.6);
        assertEquals(20, gainInThirteenWeeks(2.5), 5.1);
    }

    private double gainInThirteenWeeks(double plate) {
        Gym gym = gymWithSmallestPlate(plate);
        PlannedExercise line = threeHeavyDays().get(0);
        List<Workout> history = new ArrayList<>();
        history.add(TestData.workout(0, BENCH, 130, 3, 2, 3));
        double last = 0;
        for (int week = 1; week <= 13; week++) {
            Prescription target =
                    engine.prescribe(PeopleSimulation.BENCH, line, false, history, gym, null);
            last = target.getWeight();
            Workout workout = TestData.workout(week * 7, BENCH, last, target.getReps(), 2, 3);
            SessionTargets.freeze(workout, target, 180);
            SessionTargets.remember(workout, target);
            history.add(workout);
        }
        return last - 130;
    }

    @Test
    public void slowGrowthLooksLikeAPlateau() {
        int stuck = 0;
        int people = 1000;
        for (int seed = 0; seed < people; seed++) {
            Random random = new Random(seed);
            double growth = 0.001 + random.nextDouble() * 0.0025;
            List<Workout> history = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                double max = 120 * Math.pow(1 + growth, i / 2.0) * (1 + random.nextGaussian() * 0.02);
                double left = 1 + 30 * (max / 100 - 1) - 5;
                int stated = (int) Math.max(0, Math.min(4, Math.round(left - 0.95 + random.nextGaussian() * 0.8)));
                history.add(TestData.workout(i * 7L / 2, BENCH, 100, 5, stated, 3));
            }
            stuck += engine.isStuck(PeopleSimulation.BENCH, history) ? 1 : 0;
        }
        System.out.println("old plateau rule: " + stuck * 100 / people + "% of slowly growing people are \"stuck\"");
        assertTrue("stuck " + stuck, stuck > people * 0.3);
    }

    @Test
    public void aSingleIsWorthMoreThanItsWeight() {
        assertEquals(139.5, new SetEntry(BENCH, 135, 1, 0, 0).estimatedMax(), 0.01);
    }

    @Test
    public void oneEasySetDropsTheEstimatedMax() {
        assertEquals(113.75, new SetEntry(BENCH, 97.5, 5, 0, 0).estimatedMax(), 0.01);
        assertEquals(84.6, new SetEntry(BENCH, 72.5, 5, 0, 0).estimatedMax(), 0.05);
    }

    @Test
    public void theSmallestPlateIsAlwaysTheSame() {
        Gym saved = Gym.createDefault("No small plates here");
        saved.getPlates().removeIf(stack -> stack.getWeight() < 2.5);
        assertEquals(1.25, Gym.conventional(saved, false).smallestPlate(), 0);
    }

    @Test
    public void theWatchNeverChangesTheWeight() {
        for (TrainingAdvisor.Level level : TrainingAdvisor.Level.values()) {
            TrainingAdvice advice = new TrainingAdvisor().adviceFor(level);
            assertTrue(level.name(), advice == null || advice.getWeightMultiplier() == 1);
        }
    }
}
