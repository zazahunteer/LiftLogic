package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Workout;

/**
 * The one policy for replacing an exercise in a slot, for this workout or for the program.
 *
 * <b>This workout.</b> Logged sets are never moved or renamed: they keep the id of the
 * exercise that was really done. If the slot has no logged sets, the new exercise takes the
 * slot's place. If it has some, the original stays in the session, closed at the sets it
 * already has, and the new exercise is inserted right after it for the remaining planned
 * sets (at least one). The rep range, effort and rest of the slot are kept; the load is
 * not converted, because different variants don't share loads.
 *
 * <b>This program.</b> The plan line keeps its sets, reps, effort and rest. A planned load
 * is cleared, for the same reason. Workouts already done and the session in progress are
 * not changed.
 */
public final class SlotReplacement {
    private SlotReplacement() {
    }

    /** True when the session replaced this exercise and it has logged sets, so it is closed. */
    public static boolean isClosed(Workout workout, String exerciseId) {
        return workout.getSubstitutions().containsValue(exerciseId)
                && !workout.allSetsOf(exerciseId).isEmpty();
    }
}
