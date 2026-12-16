package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

/** The answer to "how hard was it" when the same workout was saved on two devices. */
public class SessionRatingMergeTest {

    private static Workout rated(int effort, long at) {
        Workout workout = new Workout();
        workout.setId("w1");
        if (at > 0) {
            workout.rate(effort, at);
        }
        return workout;
    }

    @Test
    public void anAnswerFromTheOtherDeviceIsKept() {
        assertEquals(8, WorkoutMerge.merge(rated(8, 100), rated(-1, 0)).getSessionRpe());
        assertEquals(8, WorkoutMerge.merge(rated(-1, 0), rated(8, 100)).getSessionRpe());
    }

    @Test
    public void theNewestAnswerWinsAlsoWhenItWasTakenBack() {
        assertEquals(6, WorkoutMerge.merge(rated(6, 200), rated(8, 100)).getSessionRpe());
        assertEquals(6, WorkoutMerge.merge(rated(8, 100), rated(6, 200)).getSessionRpe());
        assertEquals(-1, WorkoutMerge.merge(rated(-1, 300), rated(8, 100)).getSessionRpe());
    }

    @Test
    public void aWorkoutSavedBeforeTheQuestionHasNoAnswer() {
        Workout old = new Gson().fromJson("{\"id\":\"w1\",\"finished\":true}", Workout.class);
        assertEquals(-1, old.getSessionRpe());
        assertEquals(7, WorkoutMerge.merge(old, rated(7, 100)).getSessionRpe());
    }
}
