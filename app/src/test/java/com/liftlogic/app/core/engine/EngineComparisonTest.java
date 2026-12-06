package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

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
}
