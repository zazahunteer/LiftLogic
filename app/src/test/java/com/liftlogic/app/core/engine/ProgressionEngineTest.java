package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests of the progression rules. Bench press has a rep range of 6 to 10,
 * the test gym has a 20 kg bar and 1.25 kg plates, so the step is 2.5 kg.
 */
public class ProgressionEngineTest {

    private final ProgressionEngine engine = new ProgressionEngine();
    private final Gym gym = TestData.fullGym();
    private final Exercise bench = ExerciseCatalog.byId("bench_press");
    private final Exercise pushUp = ExerciseCatalog.byId("push_up");

    private List<Workout> history(Workout... workouts) {
        List<Workout> list = new ArrayList<>();
        for (Workout workout : workouts) {
            list.add(workout);
        }
        return list;
    }

    private void check(Prescription target, Prescription.Reason reason, double weight, int reps, int sets) {
        assertEquals(reason, target.getReason());
        assertEquals(weight, target.getWeight(), 0.0001);
        assertEquals(reps, target.getReps());
        assertEquals(sets, target.getSets());
    }

    @Test
    public void firstTimeHasNoWeightYet() {
        check(engine.prescribe(bench, history(), gym, 3, null),
                Prescription.Reason.FIRST_TIME, 0, 6, 3);
    }

    @Test
    public void topOfRangeWithReserveRaisesTheWeight() {
        Workout last = TestData.workout(100, "bench_press", 80, 10, 1, 3);
        check(engine.prescribe(bench, history(last), gym, 3, null),
                Prescription.Reason.INCREASE_WEIGHT, 82.5, 6, 3);
    }

    @Test
    public void topOfRangeToFailureRepeatsTheWeight() {
        Workout last = TestData.workout(100, "bench_press", 80, 10, 0, 3);
        check(engine.prescribe(bench, history(last), gym, 3, null),
                Prescription.Reason.HOLD, 80, 10, 3);
    }

    @Test
    public void insideTheRangeAddsOneRep() {
        Workout last = TestData.workout(100, "bench_press", 80, 8, 2, 3);
        last.getSets().add(new SetEntry("bench_press", 80, 7, 1, last.getDateMillis() + 10));
        check(engine.prescribe(bench, history(last), gym, 3, null),
                Prescription.Reason.ADD_REPS, 80, 8, 3);
    }

    @Test
    public void warmUpSetsAreIgnored() {
        Workout last = TestData.workout(100, "bench_press", 80, 10, 2, 2);
        last.getSets().add(0, new SetEntry("bench_press", 40, 5, 5, last.getDateMillis() - 10));
        check(engine.prescribe(bench, history(last), gym, 3, null),
                Prescription.Reason.INCREASE_WEIGHT, 82.5, 6, 3);
    }

    @Test
    public void farBelowTheRangeLowersTheWeight() {
        // The plan asked for 6 reps and only 3 went up. Without the saved target 3 reps would be
        // a heavy day, which is another rep range and no longer judged here.
        Workout last = TestData.workout(100, "bench_press", 100, 3, 0, 3);
        SessionTargets.freeze(last, new Prescription("bench_press", 100, 6, 3, Prescription.Reason.ADD_REPS)
                .withRange(6, 10), 90);
        check(engine.prescribe(bench, history(last), gym, 3, null),
                Prescription.Reason.TOO_HEAVY, 90, 6, 3);
    }

    @Test
    public void onlyTheNewestSessionCounts() {
        Workout old = TestData.workout(90, "bench_press", 60, 10, 3, 3);
        Workout last = TestData.workout(100, "bench_press", 80, 7, 2, 3);
        check(engine.prescribe(bench, history(last, old), gym, 3, null),
                Prescription.Reason.ADD_REPS, 80, 8, 3);
    }

    @Test
    public void bodyweightExerciseGrowsByReps() {
        Workout last = TestData.workout(100, "push_up", 0, 12, 2, 3);
        check(engine.prescribe(pushUp, history(last), gym, 3, null),
                Prescription.Reason.ADD_REPS, 0, 13, 3);

        Workout maxed = TestData.workout(101, "push_up", 0, 20, 1, 3);
        check(engine.prescribe(pushUp, history(maxed), gym, 3, null),
                Prescription.Reason.MAXED_OUT, 0, 20, 3);
    }

    @Test
    public void fiveFlatSessionsGiveADeloadAndThenTheOldWeightComesBack() {
        List<Workout> history = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            history.add(TestData.workout(100 + i * 3, "bench_press", 80, 8, 2, 3));
        }
        Prescription deload = engine.prescribe(bench, history, gym, 3, null);
        check(deload, Prescription.Reason.DELOAD, 70, 6, 2);

        // The user does the light workout. The app saves the reason with it.
        Workout light = TestData.workout(115, "bench_press", 70, 6, 4, 2);
        light.getReasons().put("bench_press", Prescription.Reason.DELOAD.name());
        history.add(light);
        check(engine.prescribe(bench, history, gym, 3, null),
                Prescription.Reason.AFTER_DELOAD, 80, 6, 3);

        // Back at the old weight: no second deload right away, normal progression.
        history.add(TestData.workout(118, "bench_press", 80, 6, 2, 3));
        check(engine.prescribe(bench, history, gym, 3, null),
                Prescription.Reason.ADD_REPS, 80, 7, 3);
    }

    @Test
    public void fourFlatSessionsAreNotEnoughForADeload() {
        List<Workout> history = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            history.add(TestData.workout(100 + i * 3, "bench_press", 80, 8, 2, 3));
        }
        check(engine.prescribe(bench, history, gym, 3, null),
                Prescription.Reason.ADD_REPS, 80, 9, 3);
    }

    @Test
    public void moderateReadinessRepeatsTheLastWorkout() {
        Workout last = TestData.workout(100, "bench_press", 80, 10, 2, 3);
        TrainingAdvice noProgression = new TrainingAdvice(
                TrainingAdvice.Decision.TRAIN_WITHOUT_PROGRESSION, false, 1, 0);
        check(engine.prescribe(bench, history(last), gym, 3, noProgression),
                Prescription.Reason.HOLD, 80, 10, 3);
    }

    @Test
    public void lowReadinessMakesTheWorkoutLighter() {
        Workout last = TestData.workout(100, "bench_press", 80, 8, 2, 3);
        TrainingAdvice light = new TrainingAdvice(TrainingAdvice.Decision.TRAIN_LIGHT, false, 0.9, -1);
        // 80 * 0.9 = 72, the closest loadable weight below it is 70.
        check(engine.prescribe(bench, history(last), gym, 3, light),
                Prescription.Reason.LIGHT_DAY, 70, 8, 2);

        Workout pushUps = TestData.workout(100, "push_up", 0, 12, 2, 3);
        check(engine.prescribe(pushUp, history(pushUps), gym, 3, light),
                Prescription.Reason.LIGHT_DAY, 0, 12, 2);
    }

    @Test
    public void highReadinessChangesNothing() {
        Workout last = TestData.workout(100, "bench_press", 80, 10, 1, 3);
        TrainingAdvice asPlanned = new TrainingAdvice(TrainingAdvice.Decision.TRAIN_AS_PLANNED, true, 1, 0);
        check(engine.prescribe(bench, history(last), gym, 3, asPlanned),
                Prescription.Reason.INCREASE_WEIGHT, 82.5, 6, 3);
    }

    @Test
    public void dumbbellsUseTheStepOfTheGym() {
        Exercise curl = ExerciseCatalog.byId("db_curl");
        gym.setDumbbellStep(2);
        Workout last = TestData.workout(100, "db_curl", 12, 12, 2, 3);
        check(engine.prescribe(curl, history(last), gym, 3, null),
                Prescription.Reason.INCREASE_WEIGHT, 14, 8, 3);
    }
}
