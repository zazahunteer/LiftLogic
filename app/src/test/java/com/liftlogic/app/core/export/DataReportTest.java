package com.liftlogic.app.core.export;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assume.assumeNotNull;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class DataReportTest {

    private static List<Workout> history() {
        Workout first = TestData.workout(20_000, "bench_press", 82.5, 5, 2, 3);
        Workout second = TestData.workout(20_003, "squat", 100.1, 3, 1, 2);
        SetEntry warmUp = new SetEntry("squat", 60, 5, 0, 1);
        warmUp.setType(SetEntry.TYPE_WARMUP);
        second.getSets().add(warmUp);
        second.setFinished(false);
        return new ArrayList<>(Arrays.asList(first, second));
    }

    @Test
    public void theReportCountsEverySavedSet() {
        DataReport report = DataReport.of(history());
        assertEquals(2, report.workouts);
        assertEquals(1, report.finishedWorkouts);
        assertEquals(6, report.sets);
        assertEquals("2138.1", report.totalWeight); // 1237.5 + 600.6 + 300
        assertEquals("2024-10-04", report.firstDay);
        assertEquals("2024-10-07", report.lastDay);
        assertEquals(100.1, report.heaviest.get("squat"), 0);
        assertEquals(3, (int) report.setsByExercise.get("bench_press"));
    }

    @Test
    public void theOrderDoesNotMatterAndOneRepDoes() {
        List<Workout> other = history();
        Collections.reverse(other);
        assertEquals(DataReport.of(history()).toString(), DataReport.of(other).toString());
        other.get(0).getSets().get(0).setReps(4);
        assertNotEquals(DataReport.of(history()).toString(), DataReport.of(other).toString());
    }

    @Test
    public void anEmptyAccountHasAReportToo() {
        DataReport report = DataReport.of(new ArrayList<>());
        assertEquals("0", report.totalWeight);
        assertNull(report.firstDay);
    }

    /** Runs only when the owner names a file. */
    @Test
    public void reportOfTheExportedFile() throws Exception {
        assumeNotNull(ExportedHistory.file());
        System.out.println(DataReport.of(ExportedHistory.workouts(ExportedHistory.file())));
    }
}
