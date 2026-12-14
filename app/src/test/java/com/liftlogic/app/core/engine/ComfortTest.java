package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.TrainingPause;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The short workout, the pause and the picture of the muscles, on plans that the app itself has built. */
public class ComfortTest {
    private static final int REST = 120;
    private static final List<Integer> MON_WED_FRI = Arrays.asList(1, 3, 5);

    private static long day(String date) {
        return LocalDate.parse(date).toEpochDay();
    }

    private static List<TrainingPause> pause(String from, String to) {
        return PauseCalendar.with(null, day(from), day(to));
    }

    private static UserProfile person(int days, int minutes, UserProfile.Goal goal, UserProfile.Experience level, boolean bench) {
        UserProfile profile = new UserProfile();
        List<Integer> week = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            week.add(i + 1);
        }
        profile.setTrainingDays(week);
        profile.setGoal(goal.name());
        profile.setExperience(level.name());
        PlanAnswers.setMinutes(profile, minutes);
        if (bench) {
            profile.getLiftGoals().put("bench_press", "STRENGTH");
        }
        profile.setPlan(new PlanGenerator().generate(profile, Gym.conventional(null, false)));
        return profile;
    }

    private static List<UserProfile> people() {
        List<UserProfile> all = new ArrayList<>();
        for (int days = 2; days <= 6; days++) {
            for (int minutes : new int[]{45, 60, 90, 120}) {
                for (UserProfile.Goal goal : UserProfile.Goal.values()) {
                    for (UserProfile.Experience level : UserProfile.Experience.values()) {
                        all.add(person(days, minutes, goal, level, false));
                        all.add(person(days, minutes, goal, level, true));
                    }
                }
            }
        }
        return all;
    }

    @Test
    public void aShortDayKeepsTheMainLiftFitsTheTimeAndLeavesThePlanAlone() {
        int seen = 0;
        int fits = 0;
        for (UserProfile profile : people()) {
            for (DayPlan day : profile.getPlan()) {
                String before = new Gson().toJson(day);
                PlannedExercise main = ShortSession.mainLine(day.getExercises(), profile);
                for (int wanted : ShortSession.CHOICES) {
                    ShortSession one = ShortSession.of(day, profile, REST, wanted);
                    int place = Supersets.indexOf(one.day.getExercises(), main.getExerciseId());
                    assertTrue("the main lift stays", place >= 0);
                    int sets = one.day.getExercises().get(place).getSets();
                    assertTrue(sets >= Math.min(main.getSets(), ShortSession.FEWEST_MAIN_SETS));
                    boolean smallest = one.day.getExercises().size() == 1 && sets <= ShortSession.FEWEST_MAIN_SETS;
                    assertTrue(one.minutes + " of " + wanted, one.minutes <= wanted || smallest);
                    assertInOrder(day, one);
                    seen++;
                    fits += one.minutes <= wanted ? 1 : 0;
                }
                assertEquals("the plan is not touched", before, new Gson().toJson(day));
            }
        }
        System.out.println("short days " + seen + ", in time " + fits);
    }

    private static void assertInOrder(DayPlan day, ShortSession one) {
        int last = -1;
        for (PlannedExercise line : one.day.getExercises()) {
            int place = Supersets.indexOf(day.getExercises(), line.getExerciseId());
            assertTrue("the order of the plan stays", place > last);
            last = place;
            int sets = day.getExercises().get(place).getSets();
            assertTrue(line.getSets() <= sets && line.getSets() >= Math.min(sets, ShortSession.FEWEST_SETS));
        }
        assertEquals(day.getExercises().size(), one.day.getExercises().size() + one.leftOut.size());
    }

    @Test
    public void aLongerChoiceHoldsEverythingOfAShorterOne() {
        for (UserProfile profile : people()) {
            for (DayPlan day : profile.getPlan()) {
                List<ShortSession> choices = ShortSession.choices(day, profile, REST);
                for (int i = 1; i < choices.size(); i++) {
                    assertTrue(choices.get(i).minutes > choices.get(i - 1).minutes);
                    for (PlannedExercise line : choices.get(i - 1).day.getExercises()) {
                        List<PlannedExercise> longer = choices.get(i).day.getExercises();
                        int place = Supersets.indexOf(longer, line.getExerciseId());
                        assertTrue(place >= 0 && longer.get(place).getSets() >= line.getSets());
                    }
                }
            }
        }
    }

    @Test
    public void aSupersetWithOneExerciseLeftIsNoSuperset() {
        UserProfile profile = new UserProfile();
        DayPlan day = new DayPlan();
        for (String id : new String[]{"bench_press", "db_curl", "triceps_pushdown", "lateral_raise"}) {
            day.getExercises().add(new PlannedExercise(id, 3));
        }
        Supersets.link(day.getExercises(), 1);
        for (int wanted = 5; wanted <= 60; wanted += 5) {
            List<PlannedExercise> lines = ShortSession.of(day, profile, REST, wanted).day.getExercises();
            for (int i = 0; i < lines.size(); i++) {
                assertTrue(lines.get(i).getSupersetGroup() == 0 || Supersets.round(lines, i).size() > 1);
            }
        }
    }

    @Test
    public void anEmptyDayHasNoChoices() {
        assertTrue(ShortSession.choices(new DayPlan(), new UserProfile(), REST).isEmpty());
    }

    @Test
    public void aPauseTakesItsDaysOutOfWhatIsExpected() {
        PauseCalendar calendar = PauseCalendar.of(pause("2027-04-20", "2027-04-30"));
        assertEquals("Mon 19 only", 1, calendar.expected(MON_WED_FRI, day("2027-04-19"), day("2027-04-25")));
        assertEquals("nothing", 0, calendar.expected(MON_WED_FRI, day("2027-04-26"), day("2027-05-02")));
        assertEquals(3, calendar.expected(MON_WED_FRI, day("2027-05-03"), day("2027-05-09")));
        assertEquals(11, calendar.pausedDays(day("2027-04-01"), day("2027-05-31")));
        assertTrue(calendar.isPaused(day("2027-04-20")) && calendar.isPaused(day("2027-04-30")));
        assertFalse(calendar.isPaused(day("2027-05-01")));
    }

    @Test
    public void theNextWorkoutIsFoundBehindALongPause() {
        PauseCalendar calendar = PauseCalendar.of(pause("2027-04-20", "2027-04-30"));
        assertEquals(day("2027-05-03"), calendar.nextTraining(MON_WED_FRI, day("2027-04-20")));
        assertEquals(day("2027-04-19"), calendar.nextTraining(MON_WED_FRI, day("2027-04-19")));
        assertEquals(-1, calendar.nextTraining(Collections.emptyList(), day("2027-04-20")));
    }

    @Test
    public void pausesThatTouchBecomeOneAndEndEarly() {
        List<TrainingPause> two = PauseCalendar.with(pause("2027-04-20", "2027-04-25"), day("2027-04-26"), day("2027-04-30"));
        assertEquals(1, two.size());
        assertEquals(day("2027-04-30"), two.get(0).getToEpochDay());
        List<TrainingPause> ended = PauseCalendar.endedOn(two, day("2027-04-28"));
        assertEquals(day("2027-04-27"), ended.get(0).getToEpochDay());
        assertTrue("ended on its first day it never was", PauseCalendar.endedOn(two, day("2027-04-20")).isEmpty());
        assertNull(PauseCalendar.of(null).on(day("2027-04-20")));
        assertNull("a broken one", PauseCalendar.of(Collections.singletonList(new TrainingPause(20, 10))).on(15));
    }

    @Test
    public void aBlockWaitsForPausedWeeks() {
        long start = day("2027-04-05");
        long[] without = PauseCalendar.of(null).blockWeeks(start, 4, day("2027-04-20"));
        assertArrayEquals(new long[]{start, start + 7, start + 14, start + 21}, without);
        PauseCalendar calendar = PauseCalendar.of(pause("2027-04-20", "2027-04-30"));
        long[] block = calendar.blockWeeks(start, 4, day("2027-05-04"));
        assertArrayEquals(new long[]{start, start + 7, day("2027-05-03"), day("2027-05-10")}, block);
        assertEquals("week 3 comes after the trip", 3, PauseCalendar.weekOf(block, day("2027-05-04")));
        assertEquals("and in the trip it is next", 3, PauseCalendar.weekOf(block, day("2027-04-27")));
        long[] next = calendar.blockWeeks(start, 4, day("2027-05-17"));
        assertEquals(day("2027-05-17"), next[0]);
        PauseCalendar few = PauseCalendar.of(pause("2027-04-20", "2027-04-22"));
        assertArrayEquals("three days move nothing", without, few.blockWeeks(start, 4, day("2027-04-20")));
    }

    @Test
    public void thePictureSaysTheSameAsTheBars() {
        UserProfile profile = new UserProfile();
        VolumeCalculator.Target target = VolumeCalculator.targetFor(MuscleGroup.CHEST, profile);
        Map<MuscleGroup, Double> sets = new EnumMap<>(MuscleGroup.class);
        double[] done = {0, .5, target.min * .5, target.min - .5, target.min, target.max, target.max + .5};
        MuscleMap.Level[] wanted = {MuscleMap.Level.NONE, MuscleMap.Level.LITTLE, MuscleMap.Level.BELOW, MuscleMap.Level.BELOW,
                MuscleMap.Level.ENOUGH, MuscleMap.Level.ENOUGH, MuscleMap.Level.MUCH};
        for (int i = 0; i < done.length; i++) {
            sets.put(MuscleGroup.CHEST, done[i]);
            assertEquals(done[i] + " sets", wanted[i], MuscleMap.week(sets, profile).get(MuscleGroup.CHEST));
        }
        assertEquals(MuscleGroup.values().length, MuscleMap.compared(new EnumMap<>(MuscleGroup.class)).size());
    }
}
