package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;

public class TrainingCalendarTest {
    private static final LocalTime SIX = LocalTime.of(18, 0);

    @Test
    public void theRuleNamesEveryDayOnceInOrder() {
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE,FR", TrainingCalendar.weeklyRule(Arrays.asList(5, 1, 3, 1)));
        assertEquals("FREQ=WEEKLY;BYDAY=SU", TrainingCalendar.weeklyRule(Collections.singletonList(7)));
    }

    @Test
    public void theFirstEventIsTheNextTrainingDay() {
        // 28 December 2026 is a Monday.
        LocalDateTime monday = LocalDateTime.of(2026, 12, 28, 9, 0);
        assertEquals(LocalDateTime.of(2026, 12, 28, 18, 0),
                TrainingCalendar.firstStart(Arrays.asList(1, 3), SIX, monday));
        assertEquals(LocalDateTime.of(2026, 12, 30, 18, 0),
                TrainingCalendar.firstStart(Arrays.asList(1, 3), SIX, monday.withHour(19)));
        assertEquals(LocalDateTime.of(2027, 1, 4, 18, 0),
                TrainingCalendar.firstStart(Collections.singletonList(1), SIX, monday.withHour(18)));
    }
}
