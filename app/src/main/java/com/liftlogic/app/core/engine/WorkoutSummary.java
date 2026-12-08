package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** What a finished workout gave: its records, the change since the last same one, and what grows next time. */
public final class WorkoutSummary {
    /** Without a day of the plan, two workouts are the same kind when at least this share of exercises repeats. */
    private static final double SAME_SHARE = 0.5;

    /** One exercise against the last same workout. */
    public static final class Change {
        public final Exercise exercise;
        /** Kilograms on the heaviest working set, 0 when the weight is the same. */
        public final double weight;
        /** Reps of all sets with the heaviest weight. It says something only when the weight is the same. */
        public final int reps;

        private Change(Exercise exercise, double weight, int reps) {
            this.exercise = exercise;
            this.weight = weight;
            this.reps = reps;
        }
    }

    /** The target of the next workout for one exercise. */
    public static final class Next {
        public final Exercise exercise;
        public final Prescription target;
        public final TargetBasis basis;

        private Next(Exercise exercise, Prescription target, TargetBasis basis) {
            this.exercise = exercise;
            this.target = target;
            this.basis = basis;
        }

        public boolean grows() {
            return target.getReason() == Prescription.Reason.INCREASE_WEIGHT
                    || target.getReason() == Prescription.Reason.ADD_REPS;
        }
    }

    /** The best new set of every exercise with a record. */
    public final List<SetEntry> records = new ArrayList<>();
    /** The last workout of the same kind before this one, or null. */
    public final Workout previous;
    public final List<Change> changes = new ArrayList<>();
    /** Empty when a newer workout of this kind exists, or when the user's own plan never changes by itself. */
    public final List<Next> next = new ArrayList<>();

    private WorkoutSummary(Workout previous) {
        this.previous = previous;
    }

    /** @param finished every finished workout of the person, with this one */
    public static WorkoutSummary of(Workout done, List<Workout> finished, UserProfile profile, Gym gym) {
        WorkoutSummary summary = new WorkoutSummary(previous(done, finished));
        summary.findRecords(done, finished);
        if (summary.previous != null) {
            summary.compare(done);
        }
        if (!profile.planLocked() && isNewestOfItsKind(done, finished)) {
            summary.lookAhead(done, finished, profile, gym);
        }
        return summary;
    }

    static boolean sameKind(Workout first, Workout second) {
        if (first.getPlanIndex() >= 0 && second.getPlanIndex() >= 0) {
            return first.getPlanIndex() == second.getPlanIndex()
                    && Objects.equals(first.getPlanTitle(), second.getPlanTitle());
        }
        Set<String> common = new HashSet<>(first.exerciseIds());
        Set<String> all = new HashSet<>(common);
        all.addAll(second.exerciseIds());
        common.retainAll(second.exerciseIds());
        return !all.isEmpty() && common.size() >= all.size() * SAME_SHARE;
    }

    private static Workout previous(Workout done, List<Workout> finished) {
        Workout latest = null;
        for (Workout other : finished) {
            if (isOther(done, other) && other.getDateMillis() < done.getDateMillis() && sameKind(done, other)
                    && (latest == null || other.getDateMillis() > latest.getDateMillis())) {
                latest = other;
            }
        }
        return latest;
    }

    private static boolean isNewestOfItsKind(Workout done, List<Workout> finished) {
        for (Workout other : finished) {
            if (isOther(done, other) && other.getDateMillis() > done.getDateMillis() && sameKind(done, other)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isOther(Workout done, Workout other) {
        return other.isFinished() && !Objects.equals(done.getId(), other.getId());
    }

    private void compare(Workout done) {
        for (String id : done.exerciseIds()) {
            Exercise exercise = ExerciseCatalog.byId(id);
            if (exercise != null && !done.progressSets(id).isEmpty() && !previous.progressSets(id).isEmpty()) {
                double weight = done.progressWeight(id) - previous.progressWeight(id);
                int sets = setsToCompare(done, previous, id);
                changes.add(new Change(exercise, weight, topReps(done, id, sets) - topReps(previous, id, sets)));
            }
        }
    }

    /** A shorter workout asks for fewer sets. The sets that both have are compared, else it would look weaker. */
    private static int setsToCompare(Workout done, Workout previous, String id) {
        boolean isShort = done.getShortMinutes() > 0 || previous.getShortMinutes() > 0;
        return isShort ? Math.min(done.progressSets(id).size(), previous.progressSets(id).size()) : Integer.MAX_VALUE;
    }

    private static int topReps(Workout workout, String id, int sets) {
        int reps = 0;
        for (SetEntry set : workout.progressSets(id).stream().limit(sets).collect(Collectors.toList())) {
            reps += set.getWeight() == workout.progressWeight(id) ? set.getReps() : 0;
        }
        return reps;
    }

    private void findRecords(Workout done, List<Workout> finished) {
        List<Workout> before = new ArrayList<>(finished);
        before.removeIf(other -> other.getDateMillis() > done.getDateMillis());
        Set<String> ids = RecordTracker.recordsOf(done, before);
        for (String exercise : done.exerciseIds()) {
            SetEntry best = null;
            for (SetEntry set : done.setsOf(exercise)) {
                if (set.getId() != null && ids.contains(set.getId())) {
                    // Every record of the workout beat the one before it, so the last one is the best.
                    best = set;
                }
            }
            if (best != null) {
                records.add(best);
            }
        }
    }

    private void lookAhead(Workout done, List<Workout> finished, UserProfile profile, Gym gym) {
        ProgressionEngine engine = new ProgressionEngine();
        TrainingBlock block = TrainingBlock.of(profile, nextTurn(done, profile));
        for (String id : done.exerciseIds()) {
            Exercise exercise = ExerciseCatalog.byId(id);
            PlannedExercise planned = plannedLine(done, profile, id);
            if (exercise == null || planned == null) {
                continue;
            }
            Prescription target = engine.prescribe(exercise, planned, false, finished, gym,
                    block == null ? null : block.advice());
            next.add(new Next(exercise, target, TargetBasis.of(exercise, target, finished)));
        }
        // A heavier weight is the news, then more reps. The order of the workout stays inside each group.
        next.sort(Comparator.comparingInt(item -> item.target.getReason() == Prescription.Reason.INCREASE_WEIGHT ? 0
                : item.grows() ? 1 : 2));
    }

    /** About when this day of the plan comes again, not in a pause. It may fall into the easy week of a block. */
    private static long nextTurn(Workout done, UserProfile profile) {
        int perWeek = Math.max(1, profile.getTrainingDays().size());
        long turn = done.getEpochDay() + Math.max(1, Math.round(7.0 * profile.getPlan().size() / perWeek));
        return PauseCalendar.of(profile.getPauses()).nextFree(turn);
    }

    /** The line of the plan as it is now, or null: an exercise outside the plan has no next time. */
    private static PlannedExercise plannedLine(Workout done, UserProfile profile, String exerciseId) {
        List<DayPlan> plan = profile.getPlan();
        int index = done.getPlanIndex();
        if (plan == null || index < 0 || index >= plan.size()) {
            return null;
        }
        for (PlannedExercise planned : plan.get(index).getExercises()) {
            if (exerciseId.equals(planned.getExerciseId())) {
                return planned;
            }
        }
        return null;
    }
}
