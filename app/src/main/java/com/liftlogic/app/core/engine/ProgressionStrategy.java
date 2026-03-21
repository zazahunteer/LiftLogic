package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;

import java.util.List;

/**
 * A rule that turns the sets of the last workout into the target for the next one.
 * Different kinds of exercises progress in different ways, so there are several rules.
 */
public interface ProgressionStrategy {

    /**
     * @param exercise    the exercise to plan
     * @param lastSets    the sets of this exercise in the last workout, never empty
     * @param gym         the gym of the next workout
     * @param plannedSets how many sets the plan asks for
     */
    Prescription next(Exercise exercise, List<SetEntry> lastSets, Gym gym, int plannedSets);
}
