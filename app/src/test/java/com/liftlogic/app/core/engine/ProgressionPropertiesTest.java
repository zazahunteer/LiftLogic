package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.OneRepMax;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Rules that hold for every history, also a broken one. The histories are random, but the
 * seed is fixed: a failure names its number and happens again on every run.
 */
public class ProgressionPropertiesTest {

    private static final int HISTORIES = 1000;
    private static final int ATHLETES = 200;
    private static final int SESSIONS = 60;
    private static final Gym GYM = TestData.fullGym();
    private static final Prescription.Reason[] REASONS = Prescription.Reason.values();

    private final ProgressionEngine engine = new ProgressionEngine();

    /** An advice for a tired day: no progress, less weight, fewer sets. */
    static TrainingAdvice advice(double multiplier, int setsChange) {
        return new TrainingAdvice(TrainingAdvice.Decision.TRAIN_LIGHT, false, multiplier, setsChange);
    }

    private static TrainingAdvice randomAdvice(Random random) {
        return random.nextBoolean() ? null : new TrainingAdvice(TrainingAdvice.Decision.TRAIN_LIGHT,
                random.nextBoolean(), 0.5 + 0.5 * random.nextDouble(), -random.nextInt(4), random.nextBoolean());
    }

    /** Anything a user, an import or a sync can leave behind. */
    private static List<Workout> randomHistory(Random random, Exercise exercise) {
        List<Workout> history = new ArrayList<>();
        int sessions = random.nextInt(16);
        double usual = 5 + random.nextInt(60) * 2.5;
        for (int i = 0; i < sessions; i++) {
            Workout workout = TestData.workout(100 + random.nextInt(40), exercise.getId(), 0, 0, 0, 0);
            workout.setId("w" + i);
            for (int s = random.nextInt(7); s > 0; s--) {
                double weight = !exercise.isWeighted() || random.nextInt(10) == 0 ? 0
                        : random.nextInt(20) == 0 ? 2000 : usual + (random.nextInt(9) - 4) * 2.5;
                int reps = random.nextInt(20) == 0 ? random.nextInt(1001) : random.nextInt(20);
                SetEntry set = new SetEntry(exercise.getId(), Math.max(0, weight), reps, random.nextInt(11), s);
                set.setEffortRecorded(random.nextInt(3) == 0 ? Boolean.FALSE : random.nextBoolean() ? true : null);
                set.setSyncConflict(random.nextInt(5) == 0);
                set.setType(new String[]{null, SetEntry.TYPE_WORK, SetEntry.TYPE_WARMUP, SetEntry.TYPE_DROP,
                        SetEntry.TYPE_FAILURE}[random.nextInt(5)]);
                workout.getSets().add(set);
            }
            if (random.nextBoolean()) {
                workout.getReasons().put(exercise.getId(), REASONS[random.nextInt(REASONS.length)].name());
            }
            history.add(workout);
        }
        return history;
    }

    @Test
    public void everyTargetIsPossible() {
        List<Exercise> all = ExerciseCatalog.all();
        for (int seed = 0; seed < HISTORIES; seed++) {
            Random random = new Random(seed);
            Exercise exercise = all.get(random.nextInt(all.size()));
            List<Workout> history = randomHistory(random, exercise);
            TrainingAdvice advice = randomAdvice(random);
            Prescription next = engine.prescribe(exercise, history, GYM, 1 + random.nextInt(5), advice);
            String name = "history " + seed + ", " + exercise.getId() + ", " + next.getReason() + " "
                    + next.getWeight() + " kg x " + next.getReps();

            assertTrue(name, next.getWeight() >= 0 && next.getWeight() < Double.MAX_VALUE);
            // Three pull-ups grow to four, also when the range starts at five.
            int fewest = exercise.isWeighted() ? exercise.getMinReps() : 1;
            assertTrue(name, next.getReps() >= fewest && next.getReps() <= exercise.getMaxReps());
            assertTrue(name, next.getSets() >= 1);

            double heaviest = 0;
            double strongest = 0;
            for (Workout workout : history) {
                for (SetEntry set : workout.progressSets(exercise.getId())) {
                    heaviest = Math.max(heaviest, set.getWeight());
                    strongest = Math.max(strongest, set.estimatedMax());
                }
            }
            // A guess for new reps may be heavier than anything lifted, but never above the best estimate.
            double limit = next.getReason() == Prescription.Reason.ESTIMATED_START
                    || next.getReason() == Prescription.Reason.LIGHT_DAY ? Math.max(strongest, heaviest)
                    : heaviest == 0 ? 0 : heaviest + exercise.weightStep(GYM);
            assertTrue(name + ", heaviest " + heaviest, next.getWeight() <= limit + 0.001);
        }
    }

    @Test
    public void theSameDataGivesTheSameAnswer() {
        List<Exercise> all = ExerciseCatalog.all();
        for (int seed = 0; seed < HISTORIES; seed++) {
            Random random = new Random(seed);
            Exercise exercise = all.get(random.nextInt(all.size()));
            List<Workout> history = randomHistory(random, exercise);
            TrainingAdvice advice = randomAdvice(random);
            Prescription first = engine.prescribe(exercise, history, GYM, 3, advice);
            List<Workout> otherOrder = new ArrayList<>(history);
            Collections.shuffle(otherOrder, random);
            Prescription second = engine.prescribe(exercise, otherOrder, GYM, 3, advice);
            String name = "history " + seed;
            assertEquals(name, first.getWeight(), second.getWeight(), 0);
            assertEquals(name, first.getReps(), second.getReps());
            assertEquals(name, first.getSets(), second.getSets());
            assertEquals(name, first.getReason(), second.getReason());
        }
    }

    /** People who do what the app says, as far as their strength allows. */
    @Test
    public void someoneWhoFollowsThePlanIsNotStuckInDeloads() {
        List<Exercise> weighted = new ArrayList<>();
        for (Exercise exercise : ExerciseCatalog.all()) {
            if (exercise.isWeighted()) {
                weighted.add(exercise);
            }
        }
        for (int seed = 0; seed < ATHLETES; seed++) {
            Random random = new Random(seed);
            Exercise exercise = weighted.get(random.nextInt(weighted.size()));
            double max = 60 + random.nextInt(120);
            double growth = random.nextInt(3) * 0.002;
            boolean rated = random.nextBoolean();
            double start = exercise.roundDown(OneRepMax.weightFor(max, exercise.getMaxReps()), GYM);
            List<Workout> history = new ArrayList<>();
            history.add(TestData.workout(1, exercise.getId(), start, exercise.getMinReps(), 2, 3));
            int sinceDeload = SESSIONS;
            double before = start;
            for (int i = 1; i < SESSIONS; i++) {
                max *= 1 + growth;
                TrainingAdvice advice = random.nextInt(6) == 0 ? advice(0.9, -1) : null;
                Prescription target = engine.prescribe(exercise, history, GYM, 3, advice);
                String name = "athlete " + seed + ", " + exercise.getId() + ", session " + i + ", "
                        + target.getReason() + " " + target.getWeight() + " kg";
                assertTrue(name + " after " + before, target.getWeight() <= before + exercise.weightStep(GYM) + 0.001
                        || target.getReason() != Prescription.Reason.INCREASE_WEIGHT);
                if (target.getReason() == Prescription.Reason.DELOAD) {
                    assertTrue(name + " comes " + sinceDeload + " sessions after a deload", sinceDeload >= 3);
                    sinceDeload = 0;
                } else {
                    sinceDeload++;
                }
                history.add(done(target, exercise, max, rated, i + 1));
                if (target.getReason() != Prescription.Reason.LIGHT_DAY
                        && target.getReason() != Prescription.Reason.DELOAD) {
                    before = target.getWeight(); // light sessions are cut on purpose, the step counts from the full weight
                }
            }
            Prescription end = engine.prescribe(exercise, history, GYM, 3, null);
            assertTrue("athlete " + seed + ", " + exercise.getId() + " ends at " + end.getWeight() + " from " + start,
                    end.getWeight() >= start * 0.85 - exercise.weightStep(GYM));
        }
    }

    private static Workout done(Prescription target, Exercise exercise, double max, boolean rated, int day) {
        int possible = target.getWeight() <= 0 ? 20
                : (int) Math.max(1, Math.floor(30 * (max / target.getWeight() - 1)));
        int reps = Math.min(target.getReps(), possible);
        Workout workout = TestData.workout(day, exercise.getId(), target.getWeight(), reps,
                Math.min(10, possible - reps), target.getSets());
        for (SetEntry set : workout.getSets()) {
            set.setEffortRecorded(rated);
        }
        SessionTargets.remember(workout, target);
        SessionTargets.freeze(workout, target, 90);
        return workout;
    }
}
