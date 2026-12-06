package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.PlateStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 400 made-up people train for 24 weeks with the new calculation. It checks that the weights fit a person,
 * not that a person gets stronger: how fast they grow is given from outside.
 */
public class StrengthSimulationTest {

    static PlannedExercise line(int low, int high, int sets) {
        PlannedExercise line = new PlannedExercise("bench_press", sets);
        line.setRepsMin(low);
        line.setRepsMax(high);
        line.setRir(2);
        return line;
    }

    static Gym gym(double smallestPlate) {
        Gym gym = Gym.conventional(null, false);
        List<PlateStack> plates = new ArrayList<>();
        for (PlateStack plate : gym.getPlates()) {
            if (plate.getWeight() >= smallestPlate) {
                plates.add(plate);
            }
        }
        gym.setPlates(plates);
        return gym;
    }
}
