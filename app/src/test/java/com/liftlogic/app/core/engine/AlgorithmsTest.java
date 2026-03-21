package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Tests of the algorithms: plates, plateau, substitution graph, plan, volume, voice.
 */
public class AlgorithmsTest {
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
}
