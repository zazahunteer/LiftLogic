package com.liftlogic.app.core.export;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class SetsTableTest {

    private static final ZoneId HOME = ZoneId.of("Asia/Jerusalem");

    private static Workout workout(int day, SetEntry... sets) {
        Workout workout = new Workout();
        workout.setDateMillis(ZonedDateTime.of(2026, 12, day, 18, 5, 0, 0, HOME).toInstant().toEpochMilli());
        workout.setZoneId(HOME.getId());
        workout.setPlanTitle("Push");
        workout.getSets().addAll(Arrays.asList(sets));
        return workout;
    }

    private static SetEntry set(String exercise, double weight, int reps, int rir) {
        return new SetEntry(exercise, weight, reps, rir, 1);
    }

    private static List<String> lines(Workout... workouts) {
        String table = SetsTable.write(Arrays.asList(workouts), id -> "squat".equals(id) ? "Barbell Squat" : null, HOME);
        assertTrue(table.startsWith(SetsTable.EXCEL_MARK + SetsTable.HEADER + "\r\n"));
        return Arrays.asList(table.substring(table.indexOf("\r\n") + 2).split("\r\n"));
    }

    @Test
    public void oneLineForASetOldestWorkoutFirst() {
        SetEntry second = set("squat", 102.5, 5, 1);
        second.setType(SetEntry.TYPE_WARMUP);
        List<String> lines = lines(workout(12, set("squat", 100, 5, 2), set("row", 60, 8, 2), second),
                workout(3, set("squat", 90, 6, 3)));
        assertEquals(4, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("2026-12-03,18:05,Push,,squat,Barbell Squat,1,"));
        assertTrue(lines.get(0), lines.get(0).endsWith(",90,6,3,"));
        assertTrue("the second set of the same exercise", lines.get(3).contains("Barbell Squat,2,"));
        assertTrue(lines.get(3), lines.get(3).endsWith("102.5,5,1,"));
        assertTrue("an unknown exercise keeps its id", lines.get(2).contains(",row,row,1,"));
    }

    @Test
    public void commasQuotesAndLinesStayInOneCell() {
        SetEntry set = set("squat", 100, 5, 2);
        set.setNote("felt \"heavy\", left\nknee");
        String table = SetsTable.write(Collections.singletonList(workout(3, set)), id -> id, HOME);
        assertTrue(table, table.endsWith(",\"felt \"\"heavy\"\", left\nknee\"\r\n"));
    }

    @Test
    public void aNameIsNeverRunAsAFormula() {
        SetEntry set = set("squat", 100, 5, 2);
        set.setNote("=HYPERLINK(\"http://x\")");
        assertTrue(lines(workout(3, set)).get(0).contains("\"'=HYPERLINK("));
    }

    @Test
    public void unknownEffortIsEmptyAndNotZero() {
        SetEntry set = set("squat", 100, 5, 0);
        set.setEffortRecorded(false);
        assertTrue(lines(workout(3, set)).get(0).endsWith(",100,5,,"));
    }

    @Test
    public void theLanguageOfThePhoneDoesNotChangeTheNumbers() {
        Locale before = Locale.getDefault();
        try {
            for (String tag : new String[]{"ru", "he", "ar-EG", "de"}) {
                Locale.setDefault(Locale.forLanguageTag(tag));
                String line = lines(workout(3, set("squat", 1002.5, 5, 2))).get(0);
                assertTrue(tag + " " + line, line.startsWith("2026-12-03,18:05,") && line.endsWith(",1002.5,5,2,"));
            }
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    public void aWorkoutFromAnotherZoneKeepsItsOwnDay() {
        Workout abroad = workout(3, set("squat", 100, 5, 2));
        abroad.setZoneId("Pacific/Auckland");
        assertTrue(lines(abroad).get(0).startsWith("2026-12-04,05:05,"));
        abroad.setZoneId("not a zone");
        assertTrue(lines(abroad).get(0).startsWith("2026-12-03,18:05,"));
    }
}
