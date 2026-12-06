package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Long runs: does the weight really go up for someone who follows the plan? */
public class ProgressionSimulationTest {

    private static final int SESSIONS = 24;

    private final Gym gym = TestData.fullGym();
    private final ProgressionEngine engine = new ProgressionEngine();
    private final Exercise bench = ExerciseCatalog.byId("bench_press");

    private PlanFollower follow(PlanFollower.Effort effort) {
        UserProfile profile = new UserProfile();
        profile.setTrainingDays(Arrays.asList(1, 3, 5));
        DayPlan first = new PlanGenerator().generate(profile, gym).get(0);
        PlanFollower user = new PlanFollower(profile, gym);
        for (int i = 0; i < SESSIONS; i++) {
            user.train(first, effort);
        }
        return user;
    }

    private void assertEveryWeightGrows(PlanFollower user) {
        Workout last = user.history.get(user.history.size() - 1);
        for (String id : last.exerciseIds()) {
            if (ExerciseCatalog.byId(id).isWeighted()) {
                assertTrue(id + " stayed at " + last.topWeight(id), last.topWeight(id) > PlanFollower.START_WEIGHT);
            }
        }
    }

    private int count(PlanFollower user, Prescription.Reason reason) {
        int count = 0;
        for (Workout workout : user.history) {
            count += Collections.frequency(workout.getReasons().values(), reason.name());
        }
        return count;
    }

    @Test
    public void weightGrowsWhenEffortIsNeverRecorded() {
        PlanFollower user = follow(PlanFollower.Effort.NOT_RECORDED);
        assertEveryWeightGrows(user);
        assertEquals("a user who meets every target never needs a deload", 0,
                count(user, Prescription.Reason.DELOAD));
    }

    @Test
    public void weightGrowsWithTwoRepsInReserve() {
        PlanFollower user = follow(PlanFollower.Effort.TWO_IN_RESERVE);
        assertEveryWeightGrows(user);
        assertEquals(0, count(user, Prescription.Reason.DELOAD));
    }

    @Test
    public void weightDoesNotGrowWhenEverySetGoesToFailure() {
        PlanFollower user = follow(PlanFollower.Effort.TO_FAILURE);
        assertEquals(0, count(user, Prescription.Reason.INCREASE_WEIGHT));
    }

    private Prescription next(SetEntry... sets) {
        Workout workout = TestData.workout(100, "bench_press", 80, 10, 0, 0);
        workout.getSets().addAll(Arrays.asList(sets));
        return engine.prescribe(bench, Collections.singletonList(workout), gym, 3, null);
    }

    private SetEntry bench(PlanFollower.Effort effort) {
        return PlanFollower.set("bench_press", 80, 10, effort, 1);
    }

    @Test
    public void onlyRecordedEffortIsJudgedInMixedSets() {
        // One honest "2 left" and two sets without an answer: the silent sets are not zeros.
        assertEquals(Prescription.Reason.INCREASE_WEIGHT, next(bench(PlanFollower.Effort.TWO_IN_RESERVE),
                bench(PlanFollower.Effort.NOT_RECORDED), bench(PlanFollower.Effort.NOT_RECORDED)).getReason());
        // The one answer was "nothing left".
        assertEquals(Prescription.Reason.HOLD, next(bench(PlanFollower.Effort.TO_FAILURE),
                bench(PlanFollower.Effort.NOT_RECORDED), bench(PlanFollower.Effort.NOT_RECORDED)).getReason());
    }

    @Test
    public void setsOfTheOldAppKeepTheirMeaning() {
        // Before the flag existed the number was always entered by the user, so 0 means "to failure".
        SetEntry old = bench(PlanFollower.Effort.OLD_APP);
        assertEquals(null, old.getEffortRecorded());
        assertEquals(Prescription.Reason.HOLD, next(old).getReason());
        old.setRir(1);
        assertEquals(Prescription.Reason.INCREASE_WEIGHT, next(old).getReason());
    }

    @Test
    public void answeringOnlySometimesIsNotAPlateau() {
        // Real progress, one rep per session. The early sets were rated, the later ones were not.
        Workout[] sessions = new Workout[5];
        for (int i = 0; i < 5; i++) {
            sessions[i] = TestData.workout(100 + i * 2, "bench_press", 80, 6 + i, 0, 0);
            PlanFollower.Effort effort = i < 2 ? PlanFollower.Effort.TWO_IN_RESERVE : PlanFollower.Effort.NOT_RECORDED;
            SetEntry set = PlanFollower.set("bench_press", 80, 6 + i, effort, 1);
            if (set.effortKnown()) {
                set.setRir(4);
            }
            sessions[i].getSets().add(set);
        }
        List<Workout> history = Arrays.asList(sessions);
        assertEquals(false, engine.isStuck("bench_press", history));
        assertEquals(Prescription.Reason.INCREASE_WEIGHT,
                engine.prescribe(bench, history, gym, 3, null).getReason());
    }
}
