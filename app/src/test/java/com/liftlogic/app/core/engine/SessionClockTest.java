package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * Tests of the workout clock: a forgotten workout must not "last" 14 hours.
 */
public class SessionClockTest {

    private static final long MINUTE = 60_000L;
    private static final long START = 1_000_000_000L;

    @Test
    public void normalWorkoutCountsAllItsTime() {
        long active = SessionClock.activeMillis(START,
                Arrays.asList(START + 5 * MINUTE, START + 8 * MINUTE, START + 12 * MINUTE), START + 15 * MINUTE);
        assertEquals(15 * MINUTE, active);
    }

    @Test
    public void forgottenWorkoutStopsCountingAfterTheAllowedPause() {
        // One set after 5 minutes, then the phone lay in the bag for 14 hours.
        long active = SessionClock.activeMillis(START,
                Collections.singletonList(START + 5 * MINUTE), START + 14 * 60 * MINUTE);
        assertEquals(5 * MINUTE + SessionClock.MAX_GAP_MILLIS, active);
    }

    @Test
    public void workoutWithoutSetsIsCappedToo() {
        assertEquals(SessionClock.MAX_GAP_MILLIS,
                SessionClock.activeMillis(START, Collections.<Long>emptyList(), START + 600 * MINUTE));
    }

    @Test
    public void orderOfTheSetsDoesNotMatter() {
        long sorted = SessionClock.activeMillis(START, Arrays.asList(START + MINUTE, START + 50 * MINUTE),
                START + 60 * MINUTE);
        long shuffled = SessionClock.activeMillis(START, Arrays.asList(START + 50 * MINUTE, START + MINUTE),
                START + 60 * MINUTE);
        assertEquals(sorted, shuffled);
    }

    @Test
    public void brokenMomentsAreIgnored() {
        long active = SessionClock.activeMillis(START, Arrays.asList(START - MINUTE, START + 99 * MINUTE, null),
                START + 10 * MINUTE);
        assertEquals(10 * MINUTE, active);
    }

    @Test
    public void endBeforeStartGivesZero() {
        assertEquals(0, SessionClock.activeMillis(START, Collections.<Long>emptyList(), START - 1));
    }

    @Test
    public void clockIsIdleOnlyAfterTheAllowedPause() {
        assertFalse(SessionClock.isIdle(START, Collections.singletonList(START + MINUTE), START + 10 * MINUTE));
        assertTrue(SessionClock.isIdle(START, Collections.singletonList(START + MINUTE), START + 30 * MINUTE));
    }
}
