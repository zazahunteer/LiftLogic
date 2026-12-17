package com.liftlogic.app.core.engine;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SupersetsTest {
    private final Workout workout = new Workout();
    private final List<PlannedExercise> lines = new ArrayList<>();

    @Before
    public void threeExercises() {
        add("bench_press", 3, 180);
        add("barbell_row", 3, 120);
        add("db_curl", 2, 60);
    }

    private void add(String id, int sets, int rest) {
        PlannedExercise line = new PlannedExercise(id, sets);
        line.setRestOverrideSeconds(rest);
        lines.add(line);
        workout.getExerciseOrder().add(id);
        workout.getPrescriptions().put(id, line);
    }

    private void log(String id, String type) {
        SetEntry set = new SetEntry(id, 40, 8, 2, workout.getSets().size() + 1);
        set.setType(type);
        workout.getSets().add(set);
    }

    /** Logs the set that is due, and says what follows: the exercise and the rest. */
    private String step() {
        String id = Supersets.current(workout);
        log(id, SetEntry.TYPE_WORK);
        int own = workout.getPrescriptions().get(id).getRestOverrideSeconds();
        return id + " " + Supersets.restAfter(workout, id, own) + " " + Supersets.after(workout, id);
    }

    @Test
    public void withoutAGroupEverythingIsAsBefore() {
        assertEquals("bench_press 180 bench_press", step());
        assertEquals("bench_press 180 bench_press", step());
        assertEquals("bench_press 180 barbell_row", step());
        assertEquals("barbell_row 120 barbell_row", step());
    }

    @Test
    public void aSupersetTakesTurnsAndRestsAfterTheRound() {
        Supersets.link(lines, 0);
        assertEquals("bench_press 0 barbell_row", step());
        assertEquals("the longest rest of the two", "barbell_row 180 bench_press", step());
        assertEquals("bench_press 0 barbell_row", step());
        assertEquals("barbell_row 180 bench_press", step());
        assertEquals("bench_press 0 barbell_row", step());
        assertEquals("barbell_row 180 db_curl", step());
        assertEquals("the curl stands alone", "db_curl 60 db_curl", step());
    }

    @Test
    public void inACircuitAnExerciseWithFewerSetsDropsOut() {
        Supersets.link(lines, 0);
        Supersets.link(lines, 1);
        assertEquals(3, Supersets.round(lines, 1).size());
        for (int round = 0; round < 2; round++) {
            assertEquals("bench_press 0 barbell_row", step());
            assertEquals("barbell_row 0 db_curl", step());
            assertEquals("db_curl 180 bench_press", step());
        }
        assertEquals("bench_press 0 barbell_row", step());
        assertEquals("barbell_row 180 null", step());
    }

    @Test
    public void warmUpAndDropSetsDoNotEndTheTurn() {
        Supersets.link(lines, 0);
        log("bench_press", SetEntry.TYPE_WARMUP);
        assertEquals("bench_press", Supersets.current(workout));
        log("bench_press", SetEntry.TYPE_WORK);
        log("bench_press", SetEntry.TYPE_DROP);
        assertTrue(Supersets.goesOn(workout, "bench_press"));
        assertEquals("barbell_row", Supersets.current(workout));
    }

    @Test
    public void theRestChosenForTodayIsNotMadeLonger() {
        Supersets.link(lines, 0);
        workout.getRestOverrides().put("barbell_row", 45);
        step();
        log("barbell_row", SetEntry.TYPE_WORK);
        assertEquals(45, Supersets.restAfter(workout, "barbell_row", 45));
    }

    @Test
    public void aReplacedExerciseLeavesTheTurnToItsReplacement() {
        Supersets.link(lines, 0);
        step();
        SlotReplacement.inWorkout(workout, "bench_press", ExerciseCatalog.byId("db_bench_press"), lines.get(0));
        assertEquals("barbell_row", Supersets.current(workout));
        List<PlannedExercise> now = Supersets.linesOf(workout);
        assertEquals(3, now.size());
        assertEquals("db_bench_press", Supersets.round(now, 1).get(0).getExerciseId());
        assertEquals(2, Supersets.round(now, 0).size());
    }

    @Test
    public void aLateAnswerOfTheServerDoesNotUndoASuperset() {
        workout.setId("session");
        Workout before = copy(workout);
        Supersets.link(workout, "bench_press");
        Workout linked = copy(workout);
        assertEquals(2, roundIn(WorkoutMerge.merge(copy(linked), copy(before))));
        assertEquals("the other phone takes the change over", 2, roundIn(WorkoutMerge.merge(copy(before), copy(linked))));
        Supersets.unlink(workout, "bench_press");
        assertEquals(1, roundIn(WorkoutMerge.merge(copy(workout), copy(linked))));
        assertEquals(1, roundIn(WorkoutMerge.merge(copy(linked), copy(workout))));
    }

    private static Workout copy(Workout workout) {
        return new Gson().fromJson(new Gson().toJson(workout), Workout.class);
    }

    private static int roundIn(Workout workout) {
        return Supersets.round(Supersets.linesOf(workout), 0).size();
    }

    @Test
    public void aLineCanLeaveARound() {
        Supersets.link(lines, 0);
        assertFalse("they are together already", Supersets.canLink(lines, 0));
        assertTrue(Supersets.canLink(lines, 1));
        assertFalse(Supersets.canLink(lines, 2));
        Supersets.unlink(lines, 0);
        assertEquals("a round of one is no round", 0, lines.get(1).getSupersetGroup());
    }

    @Test
    public void twoRoundsStayApartWhenTheLineBetweenThemIsRemoved() {
        add("db_row", 3, 90);
        add("face_pull", 3, 60);
        Supersets.link(lines, 0);
        Supersets.link(lines, 3);
        lines.remove(2);
        assertEquals(2, Supersets.round(lines, 0).size());
        assertEquals(2, Supersets.round(lines, 2).size());
    }

    @Test
    public void aPlanFromBeforeTheSupersetsHasNone() {
        DayPlan day = new Gson().fromJson("{\"title\":\"A\",\"exercises\":[{\"exerciseId\":\"squat\",\"sets\":3},"
                + "{\"exerciseId\":\"leg_curl\",\"sets\":3}]}", DayPlan.class);
        assertEquals(1, Supersets.round(day.getExercises(), 0).size());
        Workout old = new Workout();
        assertNull(Supersets.current(old));
        old.getExerciseOrder().add("squat");
        assertEquals("a workout without saved targets", "squat", Supersets.current(old));
    }

    @Test
    public void aSupersetMakesTheDayShorter() {
        DayPlan day = new DayPlan("A", new ArrayList<>(lines));
        int apart = SessionTime.minutes(day, new UserProfile(), 90);
        Supersets.link(day.getExercises(), 0);
        assertTrue(SessionTime.minutes(day, new UserProfile(), 90) < apart);
        assertEquals(0, SessionTime.rest(lines.get(0), day, null, 90));
        assertEquals(180, SessionTime.rest(lines.get(1), day, null, 90));
        assertEquals(Arrays.asList("db_curl"), Arrays.asList(Supersets.round(lines, 2).get(0).getExerciseId()));
    }
}
