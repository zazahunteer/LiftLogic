package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.PlanRevision;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The history of plans: what changed, and when a new version starts. */
public class PlanDiffTest {

    private static PlannedExercise line(String id, int sets, int min, int max) {
        PlannedExercise line = new PlannedExercise(id, sets);
        line.setRepsMin(min);
        line.setRepsMax(max);
        return line;
    }

    private static DayPlan day(PlannedExercise... lines) {
        return new DayPlan("Day", new ArrayList<>(Arrays.asList(lines)));
    }

    @Test
    public void namesWhatWasAddedRemovedAndChanged() {
        List<DayPlan> before = Arrays.asList(day(line("bench_press", 3, 6, 10), line("dip", 3, 6, 15)),
                day(line("bench_press", 2, 6, 10)));
        List<DayPlan> after = Arrays.asList(day(line("bench_press", 4, 4, 6), line("squat", 3, 6, 10)));

        List<PlanDiff.Change> changes = PlanDiff.between(before, after);

        assertEquals(3, changes.size());
        assertEquals(PlanDiff.Kind.ADDED, changes.get(0).kind);
        assertEquals("squat", changes.get(0).exerciseId);
        assertEquals(PlanDiff.Kind.REMOVED, changes.get(1).kind);
        assertEquals("dip", changes.get(1).exerciseId);
        assertEquals(5, changes.get(2).setsBefore);
        assertEquals(4, changes.get(2).setsAfter);
        assertEquals("6\u201310", changes.get(2).repsBefore);
        assertEquals("4\u20136", changes.get(2).repsAfter);
    }

    @Test
    public void theSameWorkInAnotherFormatIsNoChange() {
        // Older versions wrote no range for a generated line. It means the range of the exercise.
        assertTrue(PlanDiff.between(Arrays.asList(day(new PlannedExercise("bench_press", 3))),
                Arrays.asList(day(line("bench_press", 3, 6, 10)))).isEmpty());
    }

    @Test
    public void editsOfOneDayAreOneVersion() {
        UserProfile profile = new UserProfile();
        profile.setPlanSource("generated");
        profile.setPlanStartEpochDay(100);
        assertFalse(PlanRevision.continuesEdit(profile, 100));
        profile.setPlanSource(PlanRevision.SOURCE_EDITED);
        assertTrue(PlanRevision.continuesEdit(profile, 100));
        assertFalse(PlanRevision.continuesEdit(profile, 101));
    }

    @Test
    public void aRevisionOfAnOlderVersionStillReads() {
        PlanRevision old = new Gson().fromJson("{\"revision\":2,\"source\":\"csv\",\"mode\":\"CUSTOM_LOCKED\","
                + "\"startEpochDay\":20000,\"replacedAtMillis\":5,\"plan\":[{\"title\":\"A\",\"exercises\":"
                + "[{\"exerciseId\":\"squat\",\"sets\":5,\"rir\":-1}]}]}", PlanRevision.class);
        assertEquals(2, old.getRevision());
        assertEquals("squat", old.getPlan().get(0).getExercises().get(0).getExerciseId());
    }
}
