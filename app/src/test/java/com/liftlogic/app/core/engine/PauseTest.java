package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A pause changes what is expected and never what was done. Every place that counts training days is asked here. */
public class PauseTest {
    /** A Monday. */
    private static final long MONDAY = LocalDate.parse("2027-04-19").toEpochDay();
    private static final int WEEK = 7;

    private static UserProfile person(int... days) {
        UserProfile profile = new UserProfile();
        List<Integer> week = new ArrayList<>();
        for (int day : days) {
            week.add(day);
        }
        profile.setTrainingDays(week.isEmpty() ? new ArrayList<>(Arrays.asList(1, 3, 5)) : week);
        profile.setPlan(new PlanGenerator().generate(profile, Gym.conventional(null, false)));
        profile.setTrainingDays(week);
        return profile;
    }

    private static void pause(UserProfile profile, long from, long to) {
        profile.setPauses(PauseCalendar.with(profile.getPauses(), from, to));
    }

    private static Workout done(long day, String exercise, int sets) {
        Workout workout = new Workout();
        workout.setId("w" + day + exercise);
        workout.setEpochDay(day);
        workout.setDateMillis(LocalDate.ofEpochDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());
        workout.setPlanIndex(0);
        workout.setFinished(true);
        for (int i = 0; i < sets; i++) {
            workout.getSets().add(new SetEntry(exercise, 60, 8, 2, workout.getDateMillis() + i));
        }
        return workout;
    }

    @Test
    public void aGroupComparesOnlyTheDaysThatWereNotPaused() {
        UserProfile profile = person(1, 3, 5);
        List<Workout> one = Collections.singletonList(done(MONDAY, "squat", 3));
        assertEquals(3, PlanFulfilment.of(one, profile, MONDAY).planned);
        assertEquals(33, PlanFulfilment.of(one, profile, MONDAY).percent);
        pause(profile, MONDAY + 1, MONDAY + 20);
        assertEquals("only the Monday was asked for", 1, PlanFulfilment.of(one, profile, MONDAY).planned);
        assertEquals(100, PlanFulfilment.of(one, profile, MONDAY).percent);
        PlanFulfilment paused = PlanFulfilment.of(Collections.emptyList(), profile, MONDAY + WEEK);
        assertEquals("nothing is planned, so it is no 0 percent", 0, paused.planned);
        assertEquals("the week after is a whole one", 3,
                PlanFulfilment.of(one, profile, MONDAY + 3 * WEEK).planned);
    }

    @Test
    public void withoutAScheduleTheFreeDaysCount() {
        UserProfile profile = person();
        int size = profile.getPlan().size();
        assertEquals(size, PlanFulfilment.of(Collections.emptyList(), profile, MONDAY).planned);
        pause(profile, MONDAY, MONDAY + 6);
        assertEquals(0, PlanFulfilment.of(Collections.emptyList(), profile, MONDAY).planned);
    }

    @Test
    public void aTripDoesNotMakeTheSetsOfAWeekLookFew() {
        UserProfile profile = person(1, 3, 5);
        List<Workout> workouts = new ArrayList<>();
        for (int week = 0; week < 2; week++) {
            for (int day : new int[]{0, 2, 4}) {
                workouts.add(done(MONDAY + week * WEEK + day, "bench_press", 4));
            }
        }
        long to = MONDAY + 4 * WEEK - 1;
        PeriodReview without = PeriodReview.of(workouts, profile, MONDAY, to);
        assertEquals(12, without.planned);
        assertEquals(PeriodReview.Kind.TRAIN_AS_PLANNED, without.suggestion.kind);
        assertEquals(6, chest(without), 1e-9);
        pause(profile, MONDAY + 2 * WEEK, to);
        PeriodReview trip = PeriodReview.of(workouts, profile, MONDAY, to);
        assertEquals(6, trip.planned);
        assertEquals(12, chest(trip), 1e-9);
        assertNotEquals(PeriodReview.Kind.TRAIN_AS_PLANNED, trip.suggestion.kind);
    }

    private static double chest(PeriodReview review) {
        for (PeriodReview.Volume volume : review.volumes) {
            if (volume.muscle == MuscleGroup.CHEST) {
                return volume.sets;
            }
        }
        return -1;
    }

    @Test
    public void aBlockGoesOnWithTheSameWeekAndShowsItsRealDates() {
        UserProfile profile = person(1, 3, 5);
        profile.setBlock(new BlockPlan(4, MONDAY));
        assertEquals(4, TrainingBlock.of(profile, MONDAY + 3 * WEEK).week);
        pause(profile, MONDAY + WEEK, MONDAY + 3 * WEEK - 1);
        TrainingBlock block = TrainingBlock.of(profile, MONDAY + 3 * WEEK);
        assertEquals("two weeks were a pause", 2, block.week);
        assertEquals(MONDAY, block.from);
        assertEquals(MONDAY + 3 * WEEK, block.firstDayOf(2));
        assertEquals(MONDAY + 4 * WEEK - 1, block.lastDayOf(2));
        assertEquals("the start is not written again", MONDAY, profile.getBlock().getStartEpochDay());
        profile.setBlock(TrainingBlock.endingWith(MONDAY + 3 * WEEK, 4, profile));
        assertTrue("this week was made the easy one", TrainingBlock.of(profile, MONDAY + 3 * WEEK).isEasyWeek());
    }

    @Test
    public void aBlockWithoutPausesIsTheOldOne() {
        UserProfile profile = person(1, 3, 5);
        for (int weeks = TrainingBlock.MIN_WEEKS; weeks <= TrainingBlock.MAX_WEEKS; weeks++) {
            profile.setBlock(new BlockPlan(weeks, MONDAY));
            for (long day = MONDAY; day < MONDAY + 200; day++) {
                TrainingBlock block = TrainingBlock.of(profile, day);
                long inside = (day - MONDAY) % (weeks * (long) WEEK);
                assertEquals(day - inside, block.from);
                assertEquals(inside / WEEK + 1, block.week);
                assertEquals(block.from + (block.week - 1) * (long) WEEK, block.firstDayOf(block.week));
            }
        }
    }

    @Test
    public void theWidgetKnowsThePauseAndTheDayBehindIt() {
        UserProfile profile = person(1, 3, 5);
        pause(profile, MONDAY + 1, MONDAY + 45);
        NextWorkout next = new Gson().fromJson(new Gson().toJson(
                NextWorkout.of(profile, Collections.emptyList(), ZoneId.of("UTC"))), NextWorkout.class);
        assertEquals(NextWorkout.Kind.READY, next.on(LocalDate.ofEpochDay(MONDAY)));
        LocalDate inside = LocalDate.ofEpochDay(MONDAY + 10);
        assertEquals(NextWorkout.Kind.PAUSE, next.on(inside));
        assertEquals(MONDAY + 45, next.pausedUntil(inside));
        assertEquals("a Friday, more than a week away", LocalDate.ofEpochDay(MONDAY + 46), next.dateAfter(inside));
        assertEquals(LocalDate.ofEpochDay(MONDAY + 46), next.dateAfter(LocalDate.ofEpochDay(MONDAY)));
    }

    @Test
    public void aWidgetSavedByAnOlderVersionHasNoPause() {
        NextWorkout old = new Gson().fromJson("{\"trainingDays\":[1,3,5],\"nextIndex\":0}", NextWorkout.class);
        assertEquals(NextWorkout.Kind.READY, old.on(LocalDate.ofEpochDay(MONDAY)));
        assertEquals(NextWorkout.Kind.REST_DAY, old.on(LocalDate.ofEpochDay(MONDAY + 1)));
        assertEquals(LocalDate.ofEpochDay(MONDAY + 2), old.dateAfter(LocalDate.ofEpochDay(MONDAY)));
    }

    @Test
    public void nobodyIsRemindedOfAMuscleDuringAPauseOrBecauseOfIt() {
        UserProfile profile = person(1, 3, 5);
        profile.setPriorityMuscles(Collections.singletonList(MuscleGroup.CHEST.name()));
        List<Workout> workouts = Arrays.asList(done(MONDAY, "bench_press", 3), done(MONDAY + 9, "squat", 3));
        LocalDateTime noon = LocalDate.ofEpochDay(MONDAY + 10).atTime(12, 0);
        assertNotNull(ReportPlanner.plan(workouts, profile, noon, 0));
        pause(profile, MONDAY + 2, MONDAY + 6);
        assertNull("5 of the 10 days were a pause", ReportPlanner.plan(workouts, profile, noon, 0));
        profile.setPauses(PauseCalendar.with(null, MONDAY + 10, MONDAY + 12));
        assertNull("silent in the pause", ReportPlanner.plan(workouts, profile, noon, 0));
    }

    @Test
    public void theFirstWorkoutAfterTwoWeeksIsNamed() {
        ZoneId utc = ZoneId.of("UTC");
        List<Workout> workouts = Collections.singletonList(done(MONDAY, "squat", 3));
        assertEquals(0, Comeback.daysAway(workouts, MONDAY + 13, utc));
        assertEquals(14, Comeback.daysAway(workouts, MONDAY + 14, utc));
        assertEquals("nobody comes back from nothing", 0, Comeback.daysAway(Collections.emptyList(), MONDAY, utc));
    }

    @Test
    public void aPauseOverNewYearAndTheChangeOfTheClock() {
        long from = LocalDate.parse("2026-12-20").toEpochDay();
        PauseCalendar winter = PauseCalendar.of(PauseCalendar.with(null, from, LocalDate.parse("2027-01-05").toEpochDay()));
        assertEquals(17, winter.pausedDays(from - 5, from + 40));
        assertEquals(LocalDate.parse("2027-01-06").toEpochDay(), winter.nextTraining(Arrays.asList(1, 3, 5), from));
        long clock = LocalDate.parse("2027-03-26").toEpochDay();
        PauseCalendar spring = PauseCalendar.of(PauseCalendar.with(null, clock, clock));
        assertEquals("one day", 1, spring.pausedDays(clock - 3, clock + 3));
    }

    @Test
    public void anOldProfileHasNoPauseAndAnOldAppDoesNotEraseOne() {
        UserProfile old = new Gson().fromJson("{\"name\":\"Dana\",\"trainingDays\":[1]}", UserProfile.class);
        assertTrue(old.getPauses().isEmpty());
        UserProfile profile = person(1, 3, 5);
        pause(profile, MONDAY, MONDAY + 3);
        FieldChanges changes = new FieldChanges();
        changes.remember("profile", profile);
        profile.setName("New");
        // An older version sends the changed fields only, and the pause is none of them.
        assertEquals(Collections.singletonList("name"), changes.since("profile", profile, new UserProfile()));
    }
}
