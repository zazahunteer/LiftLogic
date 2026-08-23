package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What is different between two plans, exercise by exercise over the whole week. */
public final class PlanDiff {

    public enum Kind { ADDED, REMOVED, CHANGED }

    /** The weekly sets of one exercise and the reps of its first line. */
    private static final class Week {
        int sets;
        int repsMin;
        int repsMax;
    }

    public static final class Change {
        public final Kind kind;
        public final String exerciseId;
        /** Weekly sets. 0 on the side where the exercise is missing. */
        public final int setsBefore;
        public final int setsAfter;
        /** For example "6–10". Empty on the side where the exercise is missing. */
        public final String repsBefore;
        public final String repsAfter;

        private Change(String exerciseId, Week before, Week after) {
            this.kind = before == null ? Kind.ADDED : after == null ? Kind.REMOVED : Kind.CHANGED;
            this.exerciseId = exerciseId;
            this.setsBefore = before == null ? 0 : before.sets;
            this.setsAfter = after == null ? 0 : after.sets;
            this.repsBefore = reps(before);
            this.repsAfter = reps(after);
        }

        private static String reps(Week week) {
            return week == null || week.repsMax <= 0 ? "" : week.repsMin + "\u2013" + week.repsMax;
        }
    }

    private PlanDiff() {
    }

    /** The changes in the order: added, removed, changed. Empty when both plans ask for the same work. */
    public static List<Change> between(List<DayPlan> before, List<DayPlan> after) {
        Map<String, Week> old = week(before);
        Map<String, Week> now = week(after);
        Set<String> ids = new LinkedHashSet<>(now.keySet());
        ids.addAll(old.keySet());
        List<Change> changes = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            for (String id : ids) {
                Change change = new Change(id, old.get(id), now.get(id));
                boolean different = change.setsBefore != change.setsAfter
                        || !change.repsBefore.equals(change.repsAfter);
                if (change.kind == kind && different) {
                    changes.add(change);
                }
            }
        }
        return changes;
    }

    private static Map<String, Week> week(List<DayPlan> plan) {
        Map<String, Week> result = new LinkedHashMap<>();
        for (DayPlan day : plan) {
            for (PlannedExercise line : day.getExercises()) {
                Week week = result.get(line.getExerciseId());
                if (week == null) {
                    week = new Week();
                    Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
                    // A line without its own range means the range of the exercise.
                    week.repsMin = line.ownRange() || exercise == null ? line.getRepsMin() : exercise.getMinReps();
                    week.repsMax = line.ownRange() || exercise == null ? line.getRepsMax() : exercise.getMaxReps();
                    result.put(line.getExerciseId(), week);
                }
                week.sets += line.getSets();
            }
        }
        return result;
    }
}
