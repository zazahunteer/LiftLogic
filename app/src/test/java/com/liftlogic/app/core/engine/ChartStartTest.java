package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

public class ChartStartTest {
    private static final long TODAY = 20_000;

    private static Workout workout(long day, String exercise, String type) {
        SetEntry set = new SetEntry(exercise, 60, 8, 2, day * 86_400_000L);
        set.setType(type);
        Workout workout = new Workout();
        workout.setId(exercise + day);
        workout.setDateMillis(day * 86_400_000L);
        workout.setFinished(true);
        workout.getSets().add(set);
        return workout;
    }
}
