package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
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

    /** What happened, so the screen can say it truthfully. */
    public enum Outcome { REPLACED_IN_PLACE, ADDED_AFTER_LOGGED, NOT_FOUND, ALREADY_PRESENT }

    public static final class Result {
        public final Outcome outcome;
        /** Sets that stay on the original exercise. */
        public final int keptOnOriginal;
        /** Sets planned for the new exercise. */
        public final int setsForNew;
        /** True when a planned load was cleared because loads don't transfer. */
        public final boolean loadCleared;

        Result(Outcome outcome, int keptOnOriginal, int setsForNew, boolean loadCleared) {
            this.outcome = outcome;
            this.keptOnOriginal = keptOnOriginal;
            this.setsForNew = setsForNew;
            this.loadCleared = loadCleared;
        }

        public boolean changed() {
            return outcome == Outcome.REPLACED_IN_PLACE || outcome == Outcome.ADDED_AFTER_LOGGED;
        }
    }

    private SlotReplacement() {
    }

    /** True when the session replaced this exercise and it has logged sets, so it is closed. */
    public static boolean isClosed(Workout workout, String exerciseId) {
        return workout.getSubstitutions().containsValue(exerciseId)
                && !workout.allSetsOf(exerciseId).isEmpty();
    }

    /**
     * Replaces in the session. The caller saves the workout afterwards.
     *
     * @param slot the prescription the original had in this session, or null when unknown
     */
    public static Result inWorkout(Workout workout, String oldId, Exercise replacement, PlannedExercise slot) {
        String newId = replacement.getId();
        int index = workout.getExerciseOrder().indexOf(oldId);
        if (index < 0) {
            return new Result(Outcome.NOT_FOUND, 0, 0, false);
        }
        if (workout.getExerciseOrder().contains(newId)) {
            return new Result(Outcome.ALREADY_PRESENT, 0, 0, false);
        }
        int planned = slot != null ? Math.max(1, slot.getSets()) : 3;
        int logged = workout.plannedSetsDone(oldId);
        boolean anyLogged = !workout.allSetsOf(oldId).isEmpty();
        int remaining = Math.max(1, planned - logged);

        PlannedExercise prescription = lineFor(oldId, replacement, slot, anyLogged ? remaining : planned);
        boolean loadCleared = slot != null && slot.getWeight() > 0;
        if (anyLogged) {
            workout.getExerciseOrder().add(index + 1, newId);
        } else {
            workout.getExerciseOrder().set(index, newId);
            workout.getPrescriptions().remove(oldId);
            workout.getReasons().remove(oldId);
        }
        workout.getPrescriptions().put(newId, prescription);
        workout.getReasons().put(newId, Prescription.Reason.AS_WRITTEN.name());
        workout.getSubstitutions().put(newId, oldId);
        return new Result(anyLogged ? Outcome.ADDED_AFTER_LOGGED : Outcome.REPLACED_IN_PLACE,
                logged, prescription.getSets(), loadCleared);
    }

    /** What the new exercise is asked to do in this slot. The load stays open. */
    static PlannedExercise lineFor(String oldId, Exercise replacement, PlannedExercise slot, int sets) {
        PlannedExercise line = new PlannedExercise(replacement.getId(), sets);
        line.setRepsMin(replacement.getMinReps());
        line.setRepsMax(replacement.getMaxReps());
        if (slot != null) {
            // Keep a range only where it is valid for the replacement; otherwise use its own.
            // repsMin of a session line is the target of the day; the range itself is kept next to it.
            boolean keep = sameKind(oldId, replacement);
            int asked = slot.getRangeMin() > 0 ? slot.getRangeMin() : slot.getRepsMin();
            int min = keep && asked > 0 ? asked : replacement.getMinReps();
            int max = keep && slot.getRepsMax() >= min ? slot.getRepsMax() : replacement.getMaxReps();
            line.setRepsMin(min);
            line.setRepsMax(Math.max(min, max));
            line.setRir(slot.getRir());
            line.setRestOverrideSeconds(slot.getRestOverrideSeconds());
            line.setSupersetGroup(slot.getSupersetGroup());
        }
        line.setRangeMin(line.getRepsMin());
        line.setRangeMax(line.getRepsMax());
        return line;
    }

    /**
     * Takes a replacement back. Allowed only while the new exercise has no logged set, so an
     * undo never loses later work.
     *
     * @param original the original's prescription from before the replacement, or null
     * @return true when it was undone
     */
    public static boolean undoInWorkout(Workout workout, String newId, PlannedExercise original) {
        String oldId = workout.getSubstitutions().get(newId);
        if (oldId == null || !workout.allSetsOf(newId).isEmpty()) {
            return false;
        }
        int index = workout.getExerciseOrder().indexOf(newId);
        if (index < 0) {
            return false;
        }
        if (workout.getExerciseOrder().contains(oldId)) {
            workout.getExerciseOrder().remove(index);
        } else {
            workout.getExerciseOrder().set(index, oldId);
            if (original != null) {
                workout.getPrescriptions().put(oldId, original);
            }
        }
        workout.getPrescriptions().remove(newId);
        workout.getReasons().remove(newId);
        workout.getSubstitutions().remove(newId);
        return true;
    }

    /** Heavy sets of a press make no sense for a fly, and barbell reps say nothing about a push-up. */
    private static boolean sameKind(String oldId, Exercise replacement) {
        Exercise old = ExerciseCatalog.byId(oldId);
        return old == null || old.isCompound() == replacement.isCompound()
                && old.isWeighted() == replacement.isWeighted();
    }

    /** Replaces one line of the program. The caller saves the profile. */
    public static Result inPlan(DayPlan day, int line, Exercise replacement) {
        if (line < 0 || line >= day.getExercises().size()) {
            return new Result(Outcome.NOT_FOUND, 0, 0, false);
        }
        for (PlannedExercise present : day.getExercises()) {
            if (present.getExerciseId().equals(replacement.getId())) {
                return new Result(Outcome.ALREADY_PRESENT, 0, 0, false);
            }
        }
        PlannedExercise planned = day.getExercises().get(line);
        boolean loadCleared = planned.getWeight() > 0;
        if (planned.ownRange() && !sameKind(planned.getExerciseId(), replacement)) {
            planned.setRepsMin(replacement.getMinReps());
            planned.setRepsMax(replacement.getMaxReps());
        }
        planned.setExerciseId(replacement.getId());
        planned.setWeight(0);
        // A line without its own range keeps using the catalog range, now the replacement's.
        return new Result(Outcome.REPLACED_IN_PLACE, 0, planned.getSets(), loadCleared);
    }
}
