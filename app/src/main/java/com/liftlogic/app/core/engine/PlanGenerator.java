package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.strength.StrengthConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds the weekly plan from the answers of the user.
 *
 * 1. {@link TrainingSplit} says what kind of day every training day is.
 * 2. Every day gets the big movements of its kind.
 * 3. The free places go to the muscles that are furthest from their weekly target.
 * 4. The time that is left goes to extra sets, again where they help most.
 *
 * No step makes a day longer than the time of the user. {@link PlanRules} turns the goal and
 * the experience into reps, sets, rest and the choice of exercises.
 */
public class PlanGenerator {
    /** For an exercise that joins without a plan line. */
    public static final int SETS_PER_EXERCISE = 3;
    public static final int MIN_EXERCISES = 3;
    public static final int MAX_EXERCISES = 8;
    public static final int MIN_MINUTES = 15;

    /** A set that brings less than this is not worth the time. */
    private static final double WORTH_A_SET = 0.1;

    /** Gives the focus lifts a heavy, a volume and a light day and limits the sets of a muscle in one day. */
    private final boolean focusDays;
    private UserProfile profile;
    private PlanRules rules;
    private List<Exercise> possible;
    private Map<MuscleGroup, VolumeCalculator.Target> targets;
    private Map<MuscleGroup, Double> done;
    private Set<String> used;
    private List<PlanDay> days;
    private int perSession;
    private int limitSeconds;

    public PlanGenerator() {
        this(StrengthConfig.LIVE);
    }

    PlanGenerator(boolean focusDays) {
        this.focusDays = focusDays;
    }

    /**
     * @return one {@link DayPlan} per training day. The list is empty when
     *         the gym has no exercise that the user allows.
     */
    public List<DayPlan> generate(UserProfile profile, Gym gym) {
        prepare(profile, gym);
        if (possible.isEmpty()) {
            return new ArrayList<>();
        }
        placeWantedLifts();
        placeHelpers();
        placeBase();
        fillPlaces();
        addSets();
        return write();
    }

    private void prepare(UserProfile profile, Gym gym) {
        this.profile = profile;
        rules = new PlanRules(profile);
        perSession = Math.max(MIN_EXERCISES, Math.min(MAX_EXERCISES, profile.getExercisesPerSession()));
        limitSeconds = Math.max(MIN_MINUTES, profile.getSessionMinutes()) * 60;
        used = new HashSet<>();
        targets = new EnumMap<>(MuscleGroup.class);
        done = new EnumMap<>(MuscleGroup.class);
        for (MuscleGroup muscle : MuscleGroup.values()) {
            targets.put(muscle, VolumeCalculator.targetFor(muscle, profile));
            done.put(muscle, 0.0);
        }
        possible = new ArrayList<>();
        for (Exercise exercise : ExerciseCatalog.all()) {
            if (ExerciseCatalog.isBuiltIn(exercise.getId()) && !ExerciseCatalog.PAUSED_BENCH.equals(exercise.getId())
                    && gym.has(exercise.getEquipment())
                    && !profile.isExcluded(exercise.getId())) {
                possible.add(exercise);
            }
        }
        days = PlanDay.week(focusDays ? TrainingSplit.kinds(profile) : TrainingSplit.kinds(profile.getTrainingDays()),
                profile.getTrainingDays());
    }

    private void placeWantedLifts() {
        for (Exercise exercise : possible) {
            if (!ProfileRules.strengthLift(profile, exercise.getId())) {
                continue;
            }
            if (focusDays) {
                placeFocusLift(exercise);
                continue;
            }
            PlanDay best = null;
            for (PlanDay day : days) {
                boolean allowed = TrainingSplit.muscles(day.kind).contains(exercise.getPrimary());
                if (allowed && day.count(PlanLine.patternOf(exercise)) == 0
                        && (best == null || day.lines.size() < best.lines.size())) {
                    best = day;
                }
            }
            if (best != null) {
                place(best, exercise, true);
            }
        }
    }

    private void placeFocusLift(Exercise lift) {
        List<PlanDay> fits = new ArrayList<>();
        for (PlanDay day : days) {
            if (TrainingSplit.muscles(day.kind).contains(lift.getPrimary()) && day.count(PlanLine.patternOf(lift)) == 0) {
                fits.add(day);
            }
        }
        for (Map.Entry<PlannedExercise.Role, PlanDay> item : FocusDays.choose(fits).entrySet()) {
            boolean light = item.getKey() == PlannedExercise.Role.LIGHT_PRACTICE;
            if (!light || wantsLightDay(lift, item.getValue())) {
                boolean paused = light && ExerciseCatalog.BENCH.equals(lift.getId())
                        && !profile.isExcluded(ExerciseCatalog.PAUSED_BENCH);
                Exercise shown = paused ? ExerciseCatalog.byId(ExerciseCatalog.PAUSED_BENCH) : lift;
                place(item.getValue(), new PlanLine(shown, rules, item.getKey()));
            }
        }
    }

    private void placeHelpers() {
        for (MuscleGroup muscle : BenchHelpers.muscles(profile)) {
            PlanDay day = BenchHelpers.day(days, muscle);
            Exercise exercise = BenchHelpers.exercise(possible, muscle);
            if (day != null && exercise != null) {
                place(day, exercise, false);
            }
        }
    }

    /** A bench goal says how often. Without one the light day needs a day where the rest of the body has places. */
    private boolean wantsLightDay(Exercise lift, PlanDay day) {
        BlockPlan block = profile.getBlock();
        return block != null && block.isFor(lift.getId()) ? block.getTimesAWeek() > 2 : day.lines.size() < perSession / 2;
    }

    /** A focus lift already has its days. */
    private boolean hasItsDays(Exercise exercise) {
        return focusDays && ProfileRules.strengthLift(profile, exercise.getId());
    }

    private void placeBase() {
        for (PlanDay day : days) {
            for (Set<MovementPattern> patterns : TrainingSplit.base(day.kind, day.turn)) {
                if (day.lines.size() >= placesForBase(day)) {
                    break;
                }
                boolean there = false;
                for (MovementPattern pattern : patterns) {
                    there |= day.count(pattern) > 0;
                }
                Exercise best = null;
                int bestCost = 0;
                for (int i = 0; i < possible.size() && !there; i++) {
                    Exercise exercise = possible.get(i);
                    if (!patterns.contains(PlanLine.patternOf(exercise)) || day.has(exercise) || hasItsDays(exercise)
                            || !TrainingSplit.muscles(day.kind).contains(exercise.getPrimary())) {
                        continue;
                    }
                    int cost = rules.cost(exercise, i, used.contains(exercise.getId()), true);
                    if (best == null || cost < bestCost) {
                        best = exercise;
                        bestCost = cost;
                    }
                }
                if (best != null) {
                    place(day, best, true);
                }
            }
        }
    }

    /** One place stays free for a muscle the user wants to grow, if the big movements miss it. */
    private int placesForBase(PlanDay day) {
        for (MuscleGroup muscle : TrainingSplit.muscles(day.kind)) {
            boolean ownExercise = muscle.isSmall() || muscle == MuscleGroup.BICEPS || muscle == MuscleGroup.TRICEPS
                    || muscle == MuscleGroup.GLUTES;
            if (ownExercise && profile.isPriority(muscle)) {
                return perSession - 1;
            }
        }
        return perSession;
    }

    private void fillPlaces() {
        while (true) {
            PlanDay bestDay = null;
            Exercise best = null;
            double bestValue = 0;
            for (PlanDay day : days) {
                if (day.lines.size() >= perSession) {
                    continue;
                }
                for (MuscleGroup muscle : TrainingSplit.muscles(day.kind)) {
                    Exercise exercise = cheapest(day, muscle);
                    if (exercise == null) {
                        continue;
                    }
                    PlanLine line = new PlanLine(exercise, rules, false);
                    double value = gain(exercise, line.sets) / line.seconds();
                    if (value > bestValue && day.seconds + line.seconds() <= limitSeconds
                            && hasRoom(day, exercise, line.sets)) {
                        bestDay = day;
                        best = exercise;
                        bestValue = value;
                    }
                }
            }
            if (best == null) {
                return; // every place is taken, the time is over, or nothing useful is left
            }
            place(bestDay, best, false);
        }
    }

    private Exercise cheapest(PlanDay day, MuscleGroup muscle) {
        boolean full = day.kind == DayPlan.Kind.FULL;
        if (day.count(muscle) >= (full ? 2 : 3)) {
            return null;
        }
        Exercise best = null;
        int bestCost = 0;
        for (int i = 0; i < possible.size(); i++) {
            Exercise exercise = possible.get(i);
            if (exercise.getPrimary() != muscle || day.has(exercise) || hasItsDays(exercise)
                    || day.count(PlanLine.patternOf(exercise)) >= (full ? 1 : 2)) {
                continue;
            }
            int cost = rules.cost(exercise, i, used.contains(exercise.getId()), false);
            if (best == null || cost < bestCost) {
                best = exercise;
                bestCost = cost;
            }
        }
        return best;
    }

    private void addSets() {
        while (true) {
            PlanDay bestDay = null;
            PlanLine best = null;
            double bestValue = 0;
            for (PlanDay day : days) {
                for (PlanLine line : day.lines) {
                    double gain = gain(line.exercise, 1);
                    double value = gain / line.secondsOfOneMore();
                    if (gain > WORTH_A_SET && value > bestValue && line.role == null
                            && line.sets < rules.maxSets(line.exercise) && hasRoom(day, line.exercise, 1)
                            && day.seconds + line.secondsOfOneMore() <= limitSeconds) {
                        bestDay = day;
                        best = line;
                        bestValue = value;
                    }
                }
            }
            if (best == null) {
                return;
            }
            best.sets++;
            bestDay.seconds += best.secondsOfOneMore();
            count(best.exercise, 1);
        }
    }

    private double gain(Exercise exercise, int sets) {
        double gain = 0;
        for (MuscleGroup muscle : MuscleGroup.values()) {
            double share = exercise.muscleShare(muscle) * sets;
            if (share > 0) {
                double now = done.get(muscle);
                double weight = profile.isPriority(muscle) ? 1.5 : 1;
                gain += weight * (value(muscle, now + share) - value(muscle, now));
            }
        }
        return gain;
    }

    /** The first sets of a muscle bring the most, sets above its range take more than they give. */
    private double value(MuscleGroup muscle, double sets) {
        VolumeCalculator.Target target = targets.get(muscle);
        double low = Math.min(sets, target.min);
        double value = 1.5 * low - low * low / (2 * target.min);
        value += 0.35 * Math.max(0, Math.min(sets, target.middle()) - target.min);
        value += 0.05 * Math.max(0, Math.min(sets, target.max) - target.middle());
        return value - 0.5 * Math.max(0, sets - target.max);
    }

    private void place(PlanDay day, Exercise exercise, boolean base) {
        place(day, new PlanLine(exercise, rules, base));
    }

    private boolean hasRoom(PlanDay day, Exercise exercise, int sets) {
        return !focusDays || day.hasRoom(exercise, sets);
    }

    private void place(PlanDay day, PlanLine line) {
        Exercise exercise = line.exercise;
        while (line.sets > 1 && !hasRoom(day, exercise, line.sets)) {
            line.sets--;
        }
        if (!hasRoom(day, exercise, line.sets)) {
            return;
        }
        if (day.seconds + line.seconds() > limitSeconds) {
            if (!day.lines.isEmpty()) {
                return;
            }
            line.sets = 1; // a very short day still trains something
        }
        day.add(line);
        used.add(exercise.getId());
        count(exercise, line.sets);
    }

    private void count(Exercise exercise, int sets) {
        for (MuscleGroup muscle : MuscleGroup.values()) {
            done.put(muscle, done.get(muscle) + sets * exercise.muscleShare(muscle));
        }
    }

    private List<DayPlan> write() {
        List<DayPlan> plan = new ArrayList<>();
        for (PlanDay day : days) {
            if (day.lines.isEmpty()) {
                continue;
            }
            // The big movements first, small muscles last. The sort keeps the order inside a group.
            Collections.sort(day.lines, (first, second) -> Integer.compare(place(first), place(second)));
            List<PlannedExercise> exercises = new ArrayList<>();
            for (PlanLine line : day.lines) {
                PlannedExercise planned = new PlannedExercise(line.exercise.getId(), line.sets);
                planned.setRepsMin(line.reps[0]);
                planned.setRepsMax(line.reps[1]);
                planned.setRestSeconds(rules.ownRest() ? 0 : line.rest);
                if (focusDays) {
                    planned.setRir(PlanRules.reserve(line));
                    planned.setRole(line.role == null ? null : line.role.name());
                }
                exercises.add(planned);
            }
            DayPlan written = new DayPlan(title(day), exercises);
            written.setKind(day.kind.name());
            written.setMinutesLow(SessionTime.inMinutes(day.seconds));
            written.setMinutesHigh(SessionTime.inMinutes(day.seconds));
            plan.add(written);
        }
        return plan;
    }

    private static int place(PlanLine line) {
        if (line.base) {
            return 0;
        }
        return line.exercise.isCompound() ? 1 : line.exercise.getPrimary().isSmall() ? 3 : 2;
    }

    /** "Upper body A" and "Upper body B", or only "Push" when the week has one such day. */
    private String title(PlanDay day) {
        int same = 0;
        for (PlanDay other : days) {
            same += other.kind == day.kind ? 1 : 0;
        }
        return same == 1 ? day.kind.getLabel() : day.kind.getLabel() + " " + (char) ('A' + day.turn);
    }
}
