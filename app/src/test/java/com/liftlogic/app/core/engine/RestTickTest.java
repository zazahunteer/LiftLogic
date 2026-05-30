package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import org.junit.Test;

/** The ticks of the rest countdown: they follow the clock, so lateness never adds up. */
public class RestTickTest {

    private static RestClock clock(long millis) {
        RestClock clock = new RestClock();
        clock.start("w1", "s1", "bench_press", millis, 5_000, 100_000, 1);
        return clock;
    }

    @Test
    public void theLastTickIsExactlyAtZeroAlsoWhenEveryTickIsLate() {
        for (long rest : new long[]{30_000, 90_000, 180_000}) {
            RestClock clock = clock(rest);
            long now = 5_000;
            while (clock.left(now, 0, 1) > 0) {
                long wait = RestClock.untilNextSecond(clock.left(now, 0, 1));
                assertTrue(wait > 0 && wait <= 1000);
                boolean last = clock.left(now, 0, 1) <= 1000;
                now += wait + (last ? 0 : 7); // a busy phone runs each tick a little late
            }
            assertEquals(5_000 + rest, now);
        }
    }

    @Test
    public void latenessIsCountedFromTheRealEnd() {
        RestClock clock = clock(30_000);
        assertEquals(0, clock.lateBy(34_000, 1));
        assertEquals(1_500, clock.lateBy(36_500, 1));
    }

    @Test
    public void aClockSavedBeforeTheNextTextStillWorks() {
        RestClock old = new Gson().fromJson("{\"sessionId\":\"w1\",\"setId\":\"s1\",\"remaining\":30000,"
                + "\"total\":30000,\"anchorElapsed\":5000,\"boot\":1}", RestClock.class);
        assertNull(old.nextText);
        assertEquals(20_000, old.left(15_000, 0, 1));
    }

    @Test
    public void aNewRestForgetsTheTextOfTheOldOne() {
        RestClock clock = clock(30_000);
        clock.nextText = "Next: Squat";
        clock.start("w1", "s2", "squat", 60_000, 50_000, 0, 1);
        assertNull(clock.nextText);
    }
}
