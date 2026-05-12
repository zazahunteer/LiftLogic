package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;

/** One rule for what a week is and which workouts are in it. */
public class WeekTest {

    /** A Wednesday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    @Test
    public void theWeekOfAGroupIsTheSameForEveryone() {
        assertEquals(LocalDate.of(2026, 12, 21).toEpochDay(), Week.groupStart(TODAY));
        assertEquals("Sunday is still the same week", LocalDate.of(2026, 12, 21).toEpochDay(),
                Week.groupStart(LocalDate.of(2026, 12, 27)));
        assertEquals("Monday starts the next one", LocalDate.of(2026, 12, 28).toEpochDay(),
                Week.groupStart(LocalDate.of(2026, 12, 28)));
    }
}
