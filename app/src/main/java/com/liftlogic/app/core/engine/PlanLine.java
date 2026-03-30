package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.PlannedExercise;

/** One exercise of a day while {@link PlanGenerator} builds the week. */
final class PlanLine {
    final Exercise exercise;
    final MovementPattern pattern;
    final int[] reps;
    final int rest;
    final boolean base;
    /** What the day is for in this lift, or null for every other exercise. */
    final PlannedExercise.Role role;
    int sets;

    PlanLine(Exercise exercise, PlanRules rules, boolean base) {
        this(exercise, base, null, rules.reps(exercise), rules.rest(exercise), rules.minSets(exercise));
    }

    /** A focus lift on its heavy, volume or light day. */
    PlanLine(Exercise exercise, PlanRules rules, PlannedExercise.Role role) {
        this(exercise, true, role, rules.reps(exercise, role), rules.rest(exercise), rules.sets(role));
    }

    private PlanLine(Exercise exercise, boolean base, PlannedExercise.Role role, int[] reps, int rest, int sets) {
        this.exercise = exercise;
        this.pattern = patternOf(exercise);
        this.base = base;
        this.role = role;
        this.reps = reps;
        this.rest = rest;
        this.sets = sets;
    }

    int seconds() {
        return SessionTime.exercise(exercise, sets, reps[0], reps[1], rest);
    }

    int secondsOfOneMore() {
        return SessionTime.set(exercise, reps[0], reps[1]) + rest;
    }

    static MovementPattern patternOf(Exercise exercise) {
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        return info == null ? null : info.pattern;
    }
}
