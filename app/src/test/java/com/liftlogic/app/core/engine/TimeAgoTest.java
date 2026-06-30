package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TimeAgoTest {

    private static void check(long days, TimeAgo.Unit unit, int count) {
        TimeAgo ago = TimeAgo.of(days);
        assertEquals(days + " days", unit, ago.unit);
        assertEquals(days + " days", count, ago.count);
    }

    @Test
    public void theUnitGrowsWithTheTime() {
        check(1, TimeAgo.Unit.DAYS, 1);
        check(13, TimeAgo.Unit.DAYS, 13);
        check(14, TimeAgo.Unit.WEEKS, 2);
        check(83, TimeAgo.Unit.WEEKS, 12);
        check(91, TimeAgo.Unit.WEEKS, 13);
        check(92, TimeAgo.Unit.MONTHS, 3);
        check(365, TimeAgo.Unit.MONTHS, 12);
        check(729, TimeAgo.Unit.MONTHS, 24);
        check(730, TimeAgo.Unit.YEARS, 2);
        check(1100, TimeAgo.Unit.YEARS, 3);
    }
}
