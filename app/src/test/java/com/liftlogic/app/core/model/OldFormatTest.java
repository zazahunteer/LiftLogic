package com.liftlogic.app.core.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import com.liftlogic.app.core.readiness.CheckIn;

import org.junit.Test;

/** Workouts saved by older versions of the app must still be read, with the same meaning. */
public class OldFormatTest {

    private static Workout read(String json) {
        return new Gson().fromJson(json, Workout.class);
    }

    @Test
    public void aSetWithoutTheEffortFlagKeepsItsNumber() {
        Workout old = read("{\"id\":\"w1\",\"finished\":true,\"sets\":["
                + "{\"exerciseId\":\"bench_press\",\"weight\":80,\"reps\":8,\"rir\":2,\"timeMillis\":5}]}");
        SetEntry set = old.getSets().get(0);
        assertNull(set.getEffortRecorded());
        assertTrue(set.effortKnown());
        assertEquals(2, set.repsInReserve());
        assertEquals(OneRepMax.epley(80, 10), set.estimatedMax(), 1e-9);
    }

    @Test
    public void aCheckInSavedBeforeThePainPlacesStillOpens() {
        CheckIn old = new Gson().fromJson("{\"energy\":4,\"pain\":true,\"timeMillis\":5}", CheckIn.class);
        assertTrue(old.isPain());
        assertTrue(old.getPainAreas().isEmpty());
    }

    @Test
    public void aSetSavedWithoutAnAnswerIsNotZeroInReserve() {
        Workout saved = read("{\"id\":\"w1\",\"finished\":true,\"sets\":["
                + "{\"exerciseId\":\"bench_press\",\"weight\":80,\"reps\":8,\"rir\":0,\"effortRecorded\":false}]}");
        assertFalse(saved.getSets().get(0).effortKnown());
        assertEquals(OneRepMax.epley(80, 8), saved.getSets().get(0).estimatedMax(), 1e-9);
    }
}
