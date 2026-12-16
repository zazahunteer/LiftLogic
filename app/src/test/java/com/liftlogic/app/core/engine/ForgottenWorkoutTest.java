package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

/** The user walked away and never pressed Finish. */
public class ForgottenWorkoutTest {

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long START = 1_700_000_000_000L;

    /** Three sets, 10, 15 and 20 minutes after the start. */
    private static Workout open() {
        Workout workout = new Workout();
        workout.setId("w");
        workout.setDateMillis(START);
        for (int minute = 10; minute <= 20; minute += 5) {
            workout.getSets().add(new SetEntry("bench_press", 60, 8, 2, START + minute * MINUTE));
        }
        return workout;
    }

    @Test
    public void aWorkoutLeftOpenForDaysEndsAtItsLastSet() {
        Workout workout = open();
        long now = START + 225 * HOUR;
        assertTrue(WorkoutCompletion.forgotten(workout, now));
        assertTrue(WorkoutCompletion.complete(workout, now));
        assertEquals(20 * 60, workout.getDurationSeconds());
        assertEquals(START + 20 * MINUTE, workout.getFinishedAtMillis());
    }

    @Test
    public void aLongPauseInsideTheWorkoutIsNotTraining() {
        Workout workout = open();
        workout.getSets().add(new SetEntry("bench_press", 60, 8, 2, START + 100 * MINUTE));
        assertFalse(WorkoutCompletion.forgotten(workout, START + 105 * MINUTE));
        WorkoutCompletion.complete(workout, START + 105 * MINUTE);
        assertEquals(45 * 60, workout.getDurationSeconds());
        assertEquals(START + 105 * MINUTE, workout.getFinishedAtMillis());
    }

    @Test
    public void continuingStartsTheClockAgain() {
        Workout workout = open();
        long back = START + 20 * HOUR;
        workout.setResumedAtMillis(back);
        assertFalse(WorkoutCompletion.forgotten(workout, back + 5 * MINUTE));
        // 20 minutes of sets, the longest pause that counts, and 5 minutes since the return.
        assertEquals(45 * MINUTE, WorkoutCompletion.activeMillis(workout, back + 5 * MINUTE));
        assertTrue(WorkoutCompletion.forgotten(workout, back + 4 * HOUR));
    }

    @Test
    public void aWorkoutWithoutSetsIsForgottenToo() {
        Workout workout = new Workout();
        workout.setDateMillis(START);
        assertFalse(WorkoutCompletion.forgotten(workout, START + HOUR));
        assertFalse("three hours exactly are still a long pause", WorkoutCompletion.forgotten(workout, START + 3 * HOUR));
        assertTrue(WorkoutCompletion.forgotten(workout, START + 3 * HOUR + MINUTE));
        assertFalse("a finished one is never asked about", WorkoutCompletion.forgotten(finished(HOUR), START + 90 * HOUR));
    }

    private static Workout finished(long duration) {
        Workout workout = open();
        workout.setFinished(true);
        workout.setDurationSeconds((int) (duration / 1000));
        return workout;
    }

    @Test
    public void anOldRecordIsShownCorrectedAndStaysAsItWas() {
        Workout old = finished(225 * HOUR);
        assertTrue(WorkoutCompletion.durationCorrected(old));
        assertEquals(20 * 60, WorkoutCompletion.shownSeconds(old));
        assertEquals("the record itself is not rewritten", 225 * 3600, old.getDurationSeconds());

        Workout normal = finished(25 * MINUTE);
        assertFalse(WorkoutCompletion.durationCorrected(normal));
        assertEquals(25 * 60, WorkoutCompletion.shownSeconds(normal));
    }

    @Test
    public void withoutMomentsOfSetsOnlyAnImpossibleLengthIsHidden() {
        Workout imported = new Workout();
        imported.setDateMillis(START);
        imported.getSets().add(new SetEntry("squat", 100, 5, 2, START));
        imported.setFinished(true);
        imported.setDurationSeconds(70 * 60);
        assertEquals(70 * 60, WorkoutCompletion.shownSeconds(imported));
        imported.setDurationSeconds(225 * 3600);
        assertEquals("the real length is not known", 0, WorkoutCompletion.shownSeconds(imported));
    }

    @Test
    public void theFirstFinishWinsWithItsOwnLength() {
        Gson json = new Gson();
        Workout forgotten = open();
        WorkoutMerge.normalize(forgotten);
        Workout phone = json.fromJson(json.toJson(forgotten), Workout.class);
        phone.setFinished(true);
        phone.setFinishedAtMillis(START + 225 * HOUR);
        phone.setDurationSeconds(225 * 3600);
        WorkoutCompletion.complete(forgotten, START + 300 * HOUR);
        assertEquals(20 * 60, WorkoutMerge.merge(phone, forgotten).getDurationSeconds());
        assertEquals(20 * 60, WorkoutMerge.merge(forgotten, phone).getDurationSeconds());
    }

    @Test
    public void aWorkoutOfAnOlderVersionReadsWithoutAReturn() {
        Workout old = new Gson().fromJson("{\"id\":\"w\",\"dateMillis\":" + START + ",\"finished\":false,\"sets\":[]}",
                Workout.class);
        assertEquals(0, old.getResumedAtMillis());
        assertEquals(10 * MINUTE, WorkoutCompletion.activeMillis(old, START + 10 * MINUTE));
    }
}
