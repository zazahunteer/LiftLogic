package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tests of the class that turns one day of the plan into a real workout.
 * They run on a computer, without a phone.
 */
public class SessionBuilderTest {

    private static final List<Workout> NO_HISTORY = new ArrayList<>();

    private final SessionBuilder builder = new SessionBuilder();

    private DayPlan day(String... exerciseIds) {
        List<PlannedExercise> exercises = new ArrayList<>();
        for (String id : exerciseIds) {
            exercises.add(new PlannedExercise(id, 3));
        }
        return new DayPlan("Test day", exercises);
    }

    @Test
    public void fullGymKeepsThePlanAsItIs() {
        List<SessionBuilder.Item> items = builder.build(day("bench_press", "squat", "barbell_row"),
                TestData.fullGym(), new UserProfile(), NO_HISTORY, null);

        assertEquals(3, items.size());
        assertEquals("bench_press", items.get(0).exercise.getId());
        assertEquals("squat", items.get(1).exercise.getId());
        assertEquals("barbell_row", items.get(2).exercise.getId());
        for (SessionBuilder.Item item : items) {
            assertFalse(item.substituted);
            assertEquals(3, item.target.getSets());
        }
    }

    @Test
    public void exerciseWithoutEquipmentIsReplacedByOneTheGymHas() {
        Gym home = TestData.gym(Equipment.DUMBBELLS, Equipment.BODYWEIGHT);

        List<SessionBuilder.Item> items = builder.build(day("bench_press", "squat"),
                home, new UserProfile(), NO_HISTORY, null);

        assertEquals(2, items.size());
        for (SessionBuilder.Item item : items) {
            assertTrue(item.substituted);
            assertTrue(item.exercise.getName(), home.has(item.exercise.getEquipment()));
        }
    }

    @Test
    public void hiddenExerciseIsReplacedAndNeverComesBack() {
        UserProfile profile = new UserProfile();
        profile.setExcludedExercises(Arrays.asList("bench_press", "push_up"));

        List<SessionBuilder.Item> items = builder.build(day("bench_press"),
                TestData.fullGym(), profile, NO_HISTORY, null);

        assertEquals(1, items.size());
        assertTrue(items.get(0).substituted);
        assertFalse(profile.isExcluded(items.get(0).exercise.getId()));
    }

    @Test
    public void theSameExerciseIsNeverTwiceInOneWorkout() {
        // Without a barbell both presses want a replacement, they must not get the same one.
        Gym home = TestData.gym(Equipment.DUMBBELLS, Equipment.BODYWEIGHT);

        List<SessionBuilder.Item> items = builder.build(day("bench_press", "bench_press", "squat", "squat"),
                home, new UserProfile(), NO_HISTORY, null);

        Set<String> ids = new HashSet<>();
        for (SessionBuilder.Item item : items) {
            assertTrue(item.exercise.getId() + " is twice in the workout", ids.add(item.exercise.getId()));
        }
    }

    @Test
    public void exerciseWithNoReplacementIsLeftOut() {
        // A gym with no equipment: only exercises with the own body weight are possible.
        // The row has no such replacement, the bench press has one.
        List<SessionBuilder.Item> items = builder.build(day("barbell_row", "bench_press"),
                TestData.gym(), new UserProfile(), NO_HISTORY, null);

        assertEquals(1, items.size());
        assertTrue(items.get(0).substituted);
        assertEquals(Equipment.BODYWEIGHT, items.get(0).exercise.getEquipment());
    }

    @Test
    public void unknownExerciseIdIsSkipped() {
        List<SessionBuilder.Item> items = builder.build(day("no_such_exercise", "squat"),
                TestData.fullGym(), new UserProfile(), NO_HISTORY, null);

        assertEquals(Collections.singletonList("squat"), ids(items));
    }

    private List<String> ids(List<SessionBuilder.Item> items) {
        List<String> ids = new ArrayList<>();
        for (SessionBuilder.Item item : items) {
            ids.add(item.exercise.getId());
        }
        return ids;
    }
}
