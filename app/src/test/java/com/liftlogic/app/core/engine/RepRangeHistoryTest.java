package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The heavy day and the volume day of one exercise must not disturb each other. */
public class RepRangeHistoryTest {

    private static final String BENCH_ID = "bench_press";

    private final Gym gym = TestData.fullGym();
    private final ProgressionEngine engine = new ProgressionEngine();
    private final Exercise bench = ExerciseCatalog.byId(BENCH_ID);

    private static PlannedExercise line(int min, int max) {
        PlannedExercise line = new PlannedExercise(BENCH_ID, 3);
        line.setRepsMin(min);
        line.setRepsMax(max);
        return line;
    }

    private Prescription next(PlannedExercise line, List<Workout> history) {
        return engine.prescribe(bench, line, false, history, gym, null);
    }

    /** A workout from before the app saved targets: only the sets are known. */
    private static List<Workout> plain(double weight, int reps) {
        List<Workout> history = new ArrayList<>();
        history.add(TestData.workout(100, BENCH_ID, weight, reps, 2, 3));
        return history;
    }

    @Test
    public void volumeDayAfterAHeavyDayKeepsItsOwnWeight() {
        List<Workout> history = plain(75, 9);
        history.add(TestData.workout(102, BENCH_ID, 100, 4, 2, 3));
        Prescription volume = next(line(8, 10), history);
        assertEquals(75, volume.getWeight(), 0);
        assertEquals(10, volume.getReps());
        Prescription heavy = next(line(3, 5), history);
        assertEquals(100, heavy.getWeight(), 0);
        assertEquals(5, heavy.getReps());
    }

    @Test
    public void bothDaysGrowOverEightWeeks() {
        PlanFollower user = new PlanFollower(new UserProfile(), gym);
        user.history.add(TestData.workout(100, BENCH_ID, 100, 4, 2, 3));
        user.history.add(TestData.workout(102, BENCH_ID, 75, 9, 2, 3));
        DayPlan heavyDay = new DayPlan("Heavy", Collections.singletonList(line(3, 5)));
        DayPlan volumeDay = new DayPlan("Volume", Collections.singletonList(line(8, 10)));
        double heavy = 100;
        double volume = 75;
        for (int week = 0; week < 8; week++) {
            double nextHeavy = user.train(heavyDay, PlanFollower.Effort.NOT_RECORDED).topWeight(BENCH_ID);
            double nextVolume = user.train(volumeDay, PlanFollower.Effort.NOT_RECORDED).topWeight(BENCH_ID);
            assertTrue("heavy day " + nextHeavy, nextHeavy >= heavy && nextHeavy <= heavy + 2.5);
            assertTrue("volume day " + nextVolume, nextVolume >= volume && nextVolume <= volume + 2.5);
            heavy = nextHeavy;
            volume = nextVolume;
        }
        assertTrue("heavy day stayed at " + heavy, heavy > 100);
        assertTrue("volume day stayed at " + volume, volume > 75);
    }

    @Test
    public void aNewRangeStartsWithACautiousEstimate() {
        Prescription volume = next(line(8, 10), plain(100, 4));
        assertEquals(Prescription.Reason.ESTIMATED_START, volume.getReason());
        assertEquals(8, volume.getReps());
        // 90 x 8 was the old, too heavy answer. Epley alone would allow about 88 kg.
        assertTrue("got " + volume.getWeight(), volume.getWeight() >= 65 && volume.getWeight() <= 80);

        Prescription heavy = next(line(3, 5), plain(75, 9));
        assertEquals(Prescription.Reason.ESTIMATED_START, heavy.getReason());
        assertTrue("got " + heavy.getWeight(), heavy.getWeight() > 75 && heavy.getWeight() <= 87.5);
    }

    @Test
    public void afterTheEstimateTheNewRangeHasItsOwnHistory() {
        PlanFollower user = new PlanFollower(new UserProfile(), gym);
        user.history.add(TestData.workout(100, BENCH_ID, 100, 4, 2, 3));
        DayPlan day = new DayPlan("Volume", Collections.singletonList(line(8, 10)));
        double start = user.train(day, PlanFollower.Effort.NOT_RECORDED).topWeight(BENCH_ID);
        Prescription second = next(line(8, 10), user.history);
        assertEquals(Prescription.Reason.ADD_REPS, second.getReason());
        assertEquals(start, second.getWeight(), 0);
        assertEquals(9, second.getReps());
    }

    @Test
    public void aSmallChangeOfTheRangeKeepsTheHistory() {
        Prescription next = next(line(8, 12), plain(75, 9));
        assertEquals(Prescription.Reason.ADD_REPS, next.getReason());
        assertEquals(75, next.getWeight(), 0);
    }

    @Test
    public void missingTheTargetIsNotAnotherRange() {
        // The plan asked for 8 to 10 reps and only 5 went up: the weight was too heavy.
        Workout failed = TestData.workout(100, BENCH_ID, 90, 5, 0, 3);
        Prescription asked = next(line(8, 10), Collections.<Workout>emptyList());
        SessionTargets.freeze(failed, new Prescription(BENCH_ID, 90, 8, 3, Prescription.Reason.ADD_REPS)
                .withPlan(10, -1, 0).withRange(asked.getRangeMin(), asked.getRangeMax()), 90);
        Prescription next = next(line(8, 10), Collections.singletonList(failed));
        assertEquals(Prescription.Reason.TOO_HEAVY, next.getReason());
        assertEquals(80, next.getWeight(), 0);
    }

    @Test
    public void aHeavySingleInsteadOfThePlanIsNotTheNewWorkingWeight() {
        List<Workout> history = plain(80, 8);
        Workout single = TestData.workout(102, BENCH_ID, 120, 1, 0, 1);
        SessionTargets.freeze(single, new Prescription(BENCH_ID, 80, 9, 3, Prescription.Reason.ADD_REPS)
                .withRange(6, 10), 90);
        history.add(single);
        assertEquals(80, next(line(6, 10), history).getWeight(), 0);
    }

    @Test
    public void aFlatHeavyDayDoesNotUnloadTheVolumeDay() {
        List<Workout> history = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            history.add(TestData.workout(100 + i * 4, BENCH_ID, 100, 4, 0, 3));
            history.add(TestData.workout(102 + i * 4, BENCH_ID, 70 + i * 2.5, 9, 2, 3));
        }
        assertEquals(Prescription.Reason.DELOAD, next(line(3, 5), history).getReason());
        assertNotEquals(Prescription.Reason.DELOAD, next(line(8, 10), history).getReason());
    }

    @Test
    public void noHistoryIsStillAFirstTime() {
        Prescription first = next(line(8, 10), Collections.<Workout>emptyList());
        assertEquals(Prescription.Reason.FIRST_TIME, first.getReason());
        assertEquals(0, first.getWeight(), 0);
    }

    @Test
    public void oldTargetsWithoutARangeAreStillUnderstood() {
        // The older app saved the target reps and the top of the range, but not its lower end.
        Workout old = TestData.workout(100, BENCH_ID, 75, 9, 2, 3);
        PlannedExercise saved = new PlannedExercise(BENCH_ID, 3);
        saved.setWeight(75);
        saved.setRepsMin(9);
        saved.setRepsMax(10);
        old.getPrescriptions().put(BENCH_ID, saved);
        assertEquals(75, next(line(6, 10), Collections.singletonList(old)).getWeight(), 0);
        assertEquals(Prescription.Reason.ESTIMATED_START,
                next(line(3, 5), Collections.singletonList(old)).getReason());
    }
}
