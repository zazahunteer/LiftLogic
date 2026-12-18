package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.export.ExportedHistory;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** Prints what the old and the new calculation ask for, next to what was done. */
public class EngineComparisonTest {
    private static final long FIRST_DAY = 20_780;

    /** The bench journal of the owner. The dates are not in it: one workout a week is assumed. */
    static List<Workout> journal() {
        Object[][] sets = {{127.5, 3, 1}, {127.5, 3, null}, {130.0, 3, null}, {135.0, 1, null}, {130.0, 4, null}};
        List<Workout> result = new ArrayList<>();
        for (int i = 0; i < sets.length; i++) {
            Workout workout = new Workout();
            workout.setId("journal" + i);
            workout.setDateMillis((FIRST_DAY + 7L * i) * 86_400_000L);
            workout.setFinished(true);
            Integer left = (Integer) sets[i][2];
            SetEntry set = new SetEntry("bench_press", (double) sets[i][0], (int) sets[i][1], left == null ? 0 : left, 0);
            set.setEffortRecorded(left != null);
            workout.getSets().add(set);
            PlannedExercise heavyDay = new PlannedExercise("bench_press", 1);
            heavyDay.setRangeMin(3);
            heavyDay.setRangeMax(5);
            workout.getPrescriptions().put("bench_press", heavyDay);
            result.add(workout);
        }
        return result;
    }

    @Test
    public void theJournalSideBySide() {
        List<String> rows = new EngineComparison(ExerciseCatalog.byId("bench_press"), Gym.conventional(null, false),
                ZoneOffset.UTC, UserProfile.Experience.INTERMEDIATE).rows(journal());
        rows.forEach(System.out::println);
        assertEquals(5, rows.size());
        assertTrue(rows.get(4), rows.get(4).endsWith("| 147 +-7"));
    }

    /** Only with the file of the owner: LIFTLOGIC_EXPORT names it. Without it there is nothing to compare. */
    @Test
    public void theRealHistorySideBySide() throws Exception {
        if (ExportedHistory.file() == null) {
            return;
        }
        List<Workout> history = ExportedHistory.workouts(ExportedHistory.file());
        for (String id : new String[]{"bench_press", "back_squat", "deadlift", "overhead_press"}) {
            Exercise exercise = ExerciseCatalog.byId(id);
            if (exercise != null) {
                System.out.println("== " + exercise.getName());
                new EngineComparison(exercise, Gym.conventional(null, false), ZoneId.systemDefault(),
                        UserProfile.Experience.INTERMEDIATE).rows(history).forEach(System.out::println);
            }
        }
    }
}
