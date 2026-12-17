package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.CheckIn;
import com.liftlogic.app.data.DayLog;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Only what changed is sent, so two phones do not undo each other. */
public class FieldChangesTest {

    @Test
    public void onlyTheChangedFieldsAreNamed() {
        FieldChanges changes = new FieldChanges();
        UserProfile profile = new UserProfile();
        profile.setName("A");
        changes.remember("me", profile);
        assertTrue(changes.since("me", profile, new UserProfile()).isEmpty());

        profile.setUnits("LB");
        profile.setTrainingDays(Arrays.asList(1, 4));
        assertEquals(Arrays.asList("trainingDays", "units"), changes.since("me", profile, new UserProfile()));
        changes.remember("me", profile);
        assertTrue(changes.since("me", profile, new UserProfile()).isEmpty());
    }

    @Test
    public void aChangeDeepInThePlanIsSeen() {
        UserProfile profile = new UserProfile();
        PlannedExercise line = new PlannedExercise("squat", 3);
        profile.setPlan(Collections.singletonList(new DayPlan("A", new ArrayList<>(Collections.singletonList(line)))));
        FieldChanges changes = new FieldChanges();
        changes.remember("me", profile);
        line.setSets(4);
        assertEquals(Collections.singletonList("plan"), changes.since("me", profile, new UserProfile()));
    }

    @Test
    public void anEmptiedFieldIsAChange() {
        UserProfile profile = new UserProfile();
        profile.setGroupId("g");
        FieldChanges changes = new FieldChanges();
        changes.remember("me", profile);
        profile.setGroupId(null);
        assertEquals(Collections.singletonList("groupId"), changes.since("me", profile, new UserProfile()));
    }

    @Test
    public void aDayThatWasNeverReadSendsOnlyWhatWasEntered() {
        DayLog day = new DayLog();
        day.setEpochDay(100);
        day.setManualSleepMinutes(420);
        List<String> fields = new FieldChanges().since("100", day, new DayLog());
        assertTrue(fields.contains("manualSleepMinutes"));
        assertTrue("the food of the other phone stays", !fields.contains("nutrition") && !fields.contains("checkIn"));
    }

    @Test
    public void arejectedFieldIsSentAgain() {
        UserProfile profile = new UserProfile();
        FieldChanges changes = new FieldChanges();
        profile.setUnits("LB");
        profile.setGroupId(null);
        changes.remember("me", profile);
        changes.notSaved("me", Arrays.asList("units", "groupId"));
        assertEquals(Arrays.asList("groupId", "units"), changes.since("me", profile, new UserProfile()));
    }

    @Test
    public void theServerCopyIsTakenOverInPlace() {
        UserProfile here = new UserProfile();
        here.setPlan(Collections.singletonList(new DayPlan("A", new ArrayList<>())));
        DayPlan shown = here.getPlan().get(0);
        UserProfile server = new UserProfile();
        server.setPlan(Collections.singletonList(new DayPlan("A", new ArrayList<>())));
        server.setUnits("LB");
        assertEquals(Collections.singletonList("units"), FieldChanges.update(here, server));
        assertEquals("LB", here.getUnits());
        assertSame("a screen that shows this day still holds the real one", shown, here.getPlan().get(0));
    }

    /** Firestore names a field after its getter, this class after the Java field. They must agree. */
    @Test
    public void theNamesAreTheNamesOfTheCloud() {
        for (Class<?> type : new Class<?>[]{UserProfile.class, DayLog.class, Gym.class}) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || Modifier.isTransient(field.getModifiers())
                        || field.isSynthetic()) {
                    continue;
                }
                String end = Character.toUpperCase(field.getName().charAt(0)) + field.getName().substring(1);
                Method getter = null;
                for (Method method : type.getMethods()) {
                    if (method.getParameterCount() == 0
                            && (method.getName().equals("get" + end) || method.getName().equals("is" + end))) {
                        getter = method;
                    }
                }
                assertNotNull(type.getSimpleName() + "." + field.getName(), getter);
            }
        }
        assertNotNull(new CheckIn());
    }

    /** The quick comparison of a refresh must find every difference that the saved text of a document has. */
    @Test
    public void theQuickComparisonAgreesWithTheSavedText() {
        Gson json = new Gson();
        Random random = new Random(7);
        int changed = 0;
        for (int round = 0; round < 300; round++) {
            Workout here = workout();
            Workout fresh = json.fromJson(json.toJson(here), Workout.class);
            for (int i = random.nextInt(3); i > 0; i--) {
                change(fresh, random);
            }
            List<String> expected = FieldChanges.between(here, fresh);
            changed += expected.isEmpty() ? 0 : 1;
            assertEquals(expected, FieldChanges.update(here, fresh));
            assertTrue(FieldChanges.between(here, fresh).isEmpty());
        }
        assertTrue(changed > 100);
    }

    @Test
    public void numbersOfTheCloudAndOfThePhoneAreTheSame() {
        assertTrue(SameData.same(Collections.singletonMap("a", 5L), Collections.singletonMap("a", 5)));
        assertTrue(SameData.same(Double.NaN, Double.NaN));
        assertTrue(SameData.same(Collections.singletonMap("a", null), Collections.emptyMap()));
        assertFalse(SameData.same(Collections.singletonMap("a", 5), Collections.singletonMap("b", 5)));
        assertFalse(SameData.same(Collections.emptyMap(), Collections.singletonMap("b", 5)));
        assertFalse(SameData.same(Arrays.asList(1, 2), Arrays.asList(2, 1)));
        assertFalse(SameData.same(null, Collections.emptyList()));
        assertFalse(SameData.same(5, "5"));
    }

    private static Workout workout() {
        Workout workout = new Workout();
        workout.setId("w");
        workout.setGymSnapshot(new Gym());
        workout.getPrescriptions().put("squat", new PlannedExercise("squat", 5));
        workout.getRestOverrides().put("squat", 90);
        for (int i = 0; i < 5; i++) {
            workout.getSets().add(new SetEntry("squat", 80 + i, 5, 2, 1000L * i));
        }
        return workout;
    }

    private static void change(Workout workout, Random random) {
        SetEntry set = workout.getSets().get(random.nextInt(workout.getSets().size()));
        Gym other = new Gym();
        other.setName("Other");
        List<Runnable> changes = Arrays.asList(
                () -> set.setWeight(set.getWeight() + 2.5),
                () -> set.setReps(set.getReps() + 1),
                () -> set.setNote("hard"),
                () -> workout.getSets().add(new SetEntry("deadlift", 100, 5, 2, 9L)),
                () -> workout.setFinished(!workout.isFinished()),
                () -> workout.setGymSnapshot(other),
                () -> workout.setGymSnapshot(null),
                () -> workout.getPrescriptions().get("squat").setSets(random.nextInt(9)),
                () -> workout.getRestOverrides().put("squat", random.nextInt(200)),
                () -> Collections.reverse(workout.getSets()));
        changes.get(random.nextInt(changes.size())).run();
    }
}
