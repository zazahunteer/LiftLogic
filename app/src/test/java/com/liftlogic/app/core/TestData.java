package com.liftlogic.app.core;

import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.List;

/**
 * Small helpers that build gyms and workouts for the tests.
 */
public final class TestData {

    public static final long DAY_MILLIS = 24L * 60 * 60 * 1000;

    private TestData() {
    }

    /** A gym with the default plates and the given equipment. */
    public static Gym gym(Equipment... items) {
        Gym gym = Gym.createDefault("Test gym");
        List<String> names = new ArrayList<>();
        for (Equipment item : items) {
            names.add(item.name());
        }
        gym.setEquipment(names);
        return gym;
    }

    public static Gym fullGym() {
        return gym(Equipment.values());
    }

    /** A workout on the given day with the same set repeated several times. */
    public static Workout workout(long epochDay, String exerciseId, double weight, int reps, int rir, int sets) {
        Workout workout = new Workout();
        workout.setId("w" + epochDay + exerciseId);
        workout.setEpochDay(epochDay);
        workout.setDateMillis(epochDay * DAY_MILLIS);
        workout.setFinished(true);
        for (int i = 0; i < sets; i++) {
            workout.getSets().add(new SetEntry(exerciseId, weight, reps, rir, workout.getDateMillis() + i));
        }
        return workout;
    }
}
