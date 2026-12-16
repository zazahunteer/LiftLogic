package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A workout for less time: it keeps its own targets, and the plan does not notice it. */
public class ShortWorkoutTest {
    private static final int REST = 120;
    private static final Gym GYM = Gym.conventional(null, false);

    private static UserProfile person() {
        UserProfile profile = new UserProfile();
        profile.setTrainingDays(Arrays.asList(1, 3, 5));
        PlanAnswers.setMinutes(profile, 90);
        profile.setPlan(new PlanGenerator().generate(profile, GYM));
        return profile;
    }

    /** The same steps as at the start of a workout. */
    private static Workout start(UserProfile profile, int minutes, TrainingAdvice advice) {
        ShortSession less = ShortSession.of(profile.getPlan().get(0), profile, REST, minutes);
        Workout workout = new Workout();
        workout.setId("w1");
        workout.setPlanIndex(0);
        workout.setPlanRevision(profile.getPlanRevision());
        workout.setShortMinutes(less.minutes);
        for (SessionBuilder.Item item : new SessionBuilder().build(less.day, GYM, profile,
                Collections.emptyList(), advice)) {
            workout.getExerciseOrder().add(item.exercise.getId());
            SessionTargets.freeze(workout, item.target, item.planned, less.day, profile, REST);
            SessionTargets.remember(workout, item.target);
        }
        return workout;
    }

    private static Workout reopened(Workout workout) {
        return new Gson().fromJson(new Gson().toJson(workout), Workout.class);
    }

    private static int sets(Workout workout) {
        int sets = 0;
        for (String id : workout.getExerciseOrder()) {
            sets += SessionTargets.restore(workout, id, REST).getSets();
        }
        return sets;
    }

    private static int sets(DayPlan day) {
        int sets = 0;
        for (PlannedExercise line : day.getExercises()) {
            sets += line.getSets();
        }
        return sets;
    }

    @Test
    public void theTargetsStayShortAfterARestartAndThePlanIsTheSame() {
        for (UserProfile.PlanMode mode : UserProfile.PlanMode.values()) {
            UserProfile profile = person();
            profile.setPlanMode(mode.name());
            String before = new Gson().toJson(profile);
            Workout workout = start(profile, 30, null);
            assertEquals("the plan and its revision", before, new Gson().toJson(profile));
            DayPlan less = ShortSession.of(profile.getPlan().get(0), profile, REST, 30).day;
            assertTrue(sets(less) < sets(profile.getPlan().get(0)));
            Workout again = reopened(workout);
            assertEquals(mode.name(), sets(less), sets(again));
            assertEquals(workout.getShortMinutes(), again.getShortMinutes());
            for (String id : again.getExerciseOrder()) {
                Prescription target = SessionTargets.restore(again, id, REST);
                assertEquals(SessionTargets.restore(workout, id, REST).getReason(), target.getReason());
                assertEquals(mode == UserProfile.PlanMode.CUSTOM_LOCKED,
                        target.getReason() == Prescription.Reason.AS_WRITTEN);
            }
        }
    }

    @Test
    public void theChoiceGivesTheDayThatWasShown() {
        UserProfile profile = person();
        for (DayPlan day : profile.getPlan()) {
            for (ShortSession choice : ShortSession.choices(day, profile, REST)) {
                ShortSession again = ShortSession.of(day, profile, REST, choice.wanted);
                assertEquals(new Gson().toJson(choice.day), new Gson().toJson(again.day));
            }
        }
    }

    @Test
    public void anEasyWeekTakesASetMoreButNeverTheLastOne() {
        UserProfile profile = person();
        Workout usual = start(profile, 20, null);
        profile.setBlock(new BlockPlan(4, 100));
        TrainingAdvice advice = TrainingBlock.of(profile, 121).advice();
        assertNotNull("the fourth week is the easy one", advice);
        Workout easy = start(profile, 20, advice);
        for (String id : usual.getExerciseOrder()) {
            int sets = SessionTargets.restore(easy, id, REST).getSets();
            assertTrue(sets >= 1 && sets <= SessionTargets.restore(usual, id, REST).getSets());
        }
    }

    @Test
    public void aSupersetKeepsItsGroupInTheWorkout() {
        UserProfile profile = new UserProfile();
        DayPlan day = new DayPlan();
        for (String id : new String[]{"bench_press", "db_curl", "triceps_pushdown"}) {
            day.getExercises().add(new PlannedExercise(id, 4));
        }
        Supersets.link(day.getExercises(), 1);
        profile.setPlan(new ArrayList<>(Collections.singletonList(day)));
        Workout workout = start(profile, 28, null);
        assertTrue(workout.getExerciseOrder().size() > 1);
        for (String id : workout.getExerciseOrder()) {
            PlannedExercise line = ShortSession.of(day, profile, REST, 28).day.getExercises()
                    .get(workout.getExerciseOrder().indexOf(id));
            assertEquals(line.getSupersetGroup(), workout.getPrescriptions().get(id).getSupersetGroup());
        }
    }

    @Test
    public void itSaysWhatWasLeftOut() {
        UserProfile profile = person();
        Workout workout = start(profile, 20, null);
        List<String> missing = ShortSession.leftOut(workout, profile);
        assertEquals(ShortSession.of(profile.getPlan().get(0), profile, REST, 20).leftOut, missing);
        workout.getExerciseOrder().add(missing.get(0));
        assertEquals("added by hand", missing.subList(1, missing.size()), ShortSession.leftOut(workout, profile));
        String replaced = missing.get(1);
        workout.getSubstitutions().put("db_curl", replaced);
        assertTrue("there with another name", !ShortSession.leftOut(workout, profile).contains(replaced));
        profile.setPlanRevision(profile.getPlanRevision() + 1);
        assertTrue("the plan is another one", ShortSession.leftOut(workout, profile).isEmpty());
    }

    @Test
    public void theMarkSurvivesTheMergeWithAnOldCopy() {
        Workout workout = start(person(), 30, null);
        Workout old = reopened(workout);
        old.setShortMinutes(0);
        assertNotEquals(0, workout.getShortMinutes());
        assertEquals(workout.getShortMinutes(), WorkoutMerge.merge(old, workout).getShortMinutes());
        assertEquals(workout.getShortMinutes(), WorkoutMerge.merge(workout, old).getShortMinutes());
        assertEquals("a workout of an older version", 0,
                new Gson().fromJson("{\"id\":\"w\"}", Workout.class).getShortMinutes());
    }

    @Test
    public void aShortWorkoutDoneToTheEndIsAFullOne() {
        UserProfile profile = person();
        Workout workout = start(profile, 20, null);
        workout.setEpochDay(3);
        workout.setFinished(true);
        for (String id : workout.getExerciseOrder()) {
            for (int i = 0; i < SessionTargets.restore(workout, id, REST).getSets(); i++) {
                workout.getSets().add(new SetEntry(id, 40, 8, 2, i + 1));
            }
        }
        // One of three planned workouts.
        assertEquals(33, PlanFulfilment.of(Collections.singletonList(workout), profile, 0).percent);
    }

    @Test
    public void aShortWorkoutDoesNotLookWeakerThanAWholeOne() {
        Workout whole = done("whole", 1, 4);
        Workout less = done("less", 2, 2);
        less.setShortMinutes(28);
        WorkoutSummary.Change change = WorkoutSummary.of(less, Arrays.asList(whole, less), person(), GYM).changes.get(0);
        assertEquals(0, change.reps);
        less.setShortMinutes(0);
        change = WorkoutSummary.of(less, Arrays.asList(whole, less), person(), GYM).changes.get(0);
        assertEquals("sets that were not done count in a usual workout", -16, change.reps);
    }

    private static Workout done(String id, long day, int sets) {
        Workout workout = new Workout();
        workout.setId(id);
        workout.setDateMillis(day * 86_400_000L);
        workout.setEpochDay(day);
        workout.setPlanIndex(0);
        workout.setFinished(true);
        for (int i = 0; i < sets; i++) {
            workout.getSets().add(new SetEntry("bench_press", 80, 8, 2, day * 86_400_000L + i));
        }
        return workout;
    }
}
