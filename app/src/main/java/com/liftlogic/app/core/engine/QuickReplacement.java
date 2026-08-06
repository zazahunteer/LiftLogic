package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.LoadConvention;
import com.liftlogic.app.core.model.OneRepMax;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * The machine is busy: a few exercises for the same movement on other equipment, each with a first weight.
 * The user's own history decides the weight. Without one it is a careful guess, lower on purpose, and only
 * between free weights: the numbers of a machine, a band or a landmine say nothing about each other.
 */
public final class QuickReplacement {
    /** The same kind of load: about two thirds of what the replaced exercise would allow. */
    private static final double SAME_LOAD = 0.7;
    /** One dumbbell of a pair, as a share of the bar. */
    private static final double BAR_TO_DUMBBELL = 0.3;
    private static final double DUMBBELL_TO_BAR = 1.4;
    /** One dumbbell or kettlebell held in both hands, as a share of the bar. */
    private static final double BAR_TO_SINGLE = 0.25;
    /** One side works alone. */
    private static final double ONE_SIDE = 0.5;
    /** Reps left in the first set. */
    private static final int RESERVE = 3;
    private static final int USUAL_RIR = 2;

    /** One offered exercise and its target for today. */
    public static final class Option {
        public final Exercise exercise;
        public final Prescription target;

        private Option(Exercise exercise, Prescription target) {
            this.exercise = exercise;
            this.target = target;
        }
    }

    private final List<Workout> history;
    private final Gym gym;
    private final boolean locked;
    private final TrainingAdvice advice;
    private final ProgressionEngine engine = new ProgressionEngine();

    /**
     * @param history finished workouts in any order
     * @param locked  true for the user's own locked program: the last own weight is offered as it was
     * @param advice  what makes today lighter, or null
     */
    public QuickReplacement(List<Workout> history, Gym gym, boolean locked, TrainingAdvice advice) {
        this.history = history;
        this.gym = gym;
        this.locked = locked;
        this.advice = advice;
    }

    /**
     * The best replacements of the same movement. Other equipment comes first, because this one is busy.
     *
     * @param blocked ids that must not be offered: excluded, painful or already in the workout
     */
    public List<Option> options(Workout workout, Exercise current, Collection<String> blocked, int limit) {
        List<ExerciseFit.Candidate> ranked = new ArrayList<>(ExerciseFit.rankFor(current, blocked, null));
        ranked.removeIf(candidate -> candidate.label == ExerciseFit.Label.DIFFERENT_PATTERN);
        ranked.sort(Comparator.comparing(candidate ->
                candidate.exercise.getEquipment() == current.getEquipment()));
        PlannedExercise slot = workout.getPrescriptions().get(current.getId());
        List<Option> options = new ArrayList<>();
        for (ExerciseFit.Candidate candidate : ranked.subList(0, Math.min(limit, ranked.size()))) {
            int sets = slot == null ? PlanGenerator.SETS_PER_EXERCISE : slot.getSets();
            PlannedExercise line = SlotReplacement.lineFor(current.getId(), candidate.exercise, slot, sets);
            options.add(new Option(candidate.exercise, target(current, slot, candidate.exercise, line)));
        }
        return options;
    }

    /** Replaces the exercise in the workout and writes the first weight into its target. The caller saves. */
    public SlotReplacement.Result apply(Workout workout, Exercise current, Exercise replacement) {
        PlannedExercise slot = workout.getPrescriptions().get(current.getId());
        SlotReplacement.Result result = SlotReplacement.inWorkout(workout, current.getId(), replacement, slot);
        if (result.changed()) {
            PlannedExercise line = workout.getPrescriptions().get(replacement.getId());
            Prescription target = target(current, slot, replacement, line);
            line.setWeight(target.getWeight());
            line.setRepsMin(target.getReps());
            workout.getReasons().put(replacement.getId(), target.getReason().name());
        }
        return result;
    }

    private Prescription target(Exercise current, PlannedExercise slot, Exercise replacement, PlannedExercise line) {
        Prescription own = engine.prescribe(replacement, line, locked, history, gym, advice);
        if (own.getWeight() > 0 || !replacement.isWeighted() || slot == null) {
            return own;
        }
        double weight = carefulWeight(current, slot, replacement, line.getRepsMin());
        return weight <= 0 ? own : new Prescription(replacement.getId(), weight, line.getRepsMin(), own.getSets(),
                Prescription.Reason.SIMILAR_START).withRange(own.getRangeMin(), own.getRangeMax())
                .withPlan(own.getRepsMax(), own.getRir(), own.getRestSeconds());
    }

    /** From the target of today, so a lighter day stays lighter. 0 when nothing honest can be said. */
    private double carefulWeight(Exercise current, PlannedExercise slot, Exercise replacement, int reps) {
        ExerciseInfo from = ExerciseLibrary.of(current.getId());
        ExerciseInfo to = ExerciseLibrary.of(replacement.getId());
        if (from == null || to == null || from.pattern != to.pattern
                || current.isCompound() != replacement.isCompound()) {
            return 0;
        }
        double share = share(from.load, to.load) * (to.unilateral && !from.unilateral ? ONE_SIDE : 1);
        int reserve = slot.getRir() < 0 ? USUAL_RIR : slot.getRir();
        double max = OneRepMax.epley(slot.getWeight(), slot.getRepsMin() + reserve);
        return share <= 0 || max <= 0 ? 0
                : ProgressionEngine.lighter(replacement, OneRepMax.weightFor(max, reps + RESERVE), share, gym);
    }

    private static double share(LoadConvention from, LoadConvention to) {
        if (from == LoadConvention.BAR_TOTAL && to == LoadConvention.PER_DUMBBELL) {
            return BAR_TO_DUMBBELL;
        }
        if (from == LoadConvention.PER_DUMBBELL && to == LoadConvention.BAR_TOTAL) {
            return DUMBBELL_TO_BAR;
        }
        if (from == LoadConvention.BAR_TOTAL && to == LoadConvention.SINGLE_IMPLEMENT) {
            return BAR_TO_SINGLE;
        }
        boolean freeWeight = to == LoadConvention.BAR_TOTAL || to == LoadConvention.PER_DUMBBELL
                || to == LoadConvention.SINGLE_IMPLEMENT;
        return from == to && freeWeight ? SAME_LOAD : 0;
    }

    /** The equipment is busy for now: the exercise goes to the end of the workout and out of its superset. */
    public static void doLater(Workout workout, String exerciseId) {
        if (!workout.getExerciseOrder().remove(exerciseId)) {
            return;
        }
        workout.getExerciseOrder().add(exerciseId);
        PlannedExercise line = workout.getPrescriptions().get(exerciseId);
        if (line != null && line.getSupersetGroup() > 0 && !SlotReplacement.isClosed(workout, exerciseId)) {
            Supersets.unlink(workout, exerciseId);
        }
    }
}
