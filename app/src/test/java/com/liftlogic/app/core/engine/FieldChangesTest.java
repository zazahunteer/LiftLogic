package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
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
}
