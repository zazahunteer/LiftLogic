package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** A start reads the newest workouts only, and still notices what changed further back. */
public class RecentRefreshTest {
    private static final long DAY = 86_400_000L;
    private static final long NOW = 1_800_000_000_000L;

    @Test
    public void everythingIsReadTheFirstTimeAndOnceAWeek() {
        assertTrue(RecentRefresh.needsAll(0, NOW));
        assertFalse(RecentRefresh.needsAll(NOW - DAY, NOW));
        assertFalse(RecentRefresh.needsAll(NOW - 6 * DAY, NOW));
        assertTrue(RecentRefresh.needsAll(NOW - 7 * DAY, NOW));
        assertTrue("the clock was set back", RecentRefresh.needsAll(NOW + DAY, NOW));
    }

    @Test
    public void olderWorkoutsOfThePhoneFollowTheFreshOnes() {
        List<Workout> known = days(1, 60);
        List<Workout> fresh = days(0, 30);
        assertEquals(ids(days(0, 60)), ids(RecentRefresh.join(fresh, known, 30)));
    }

    @Test
    public void aRecentWorkoutDeletedOnAnotherPhoneIsGone() {
        List<Workout> fresh = days(0, 32);
        fresh.remove(5);
        fresh.remove(5);
        List<String> joined = ids(RecentRefresh.join(fresh, days(0, 60), 30));
        assertFalse(joined.contains("d5"));
        assertFalse(joined.contains("d6"));
        assertEquals(58, joined.size());
    }

    @Test
    public void aShortAnswerIsTheWholeHistory() {
        assertEquals(ids(days(0, 7)), ids(RecentRefresh.join(days(0, 7), days(0, 60), 30)));
        assertTrue(RecentRefresh.join(new ArrayList<>(), days(0, 5), 30).isEmpty());
    }

    @Test
    public void workoutsOfTheSameMomentAsTheLastFreshOneAreKept() {
        List<Workout> fresh = days(0, 30);
        List<Workout> known = days(0, 30);
        Workout twin = workout("twin", 29);
        known.add(twin);
        assertTrue(ids(RecentRefresh.join(fresh, known, 30)).contains("twin"));
    }

    @Test
    public void pagesAreJoinedAndTheSharedEdgeIsNotDoubled() {
        List<Workout> history = days(0, 30);
        // The next page starts with the moment of the last known workout, so nothing of that moment is missed.
        List<Workout> page = days(29, 45);
        page.add(1, workout("twin", 29));
        assertEquals(16, RecentRefresh.addPage(history, page));
        assertEquals(46, history.size());
        assertEquals("twin", history.get(30).getId());
        assertEquals("d44", history.get(45).getId());
    }

    @Test
    public void aPageWithNothingNewEndsTheReading() {
        List<Workout> history = days(0, 30);
        assertEquals(0, RecentRefresh.addPage(history, days(29, 30)));
        assertEquals(0, RecentRefresh.addPage(history, new ArrayList<>()));
        assertEquals(30, history.size());
    }

    @Test
    public void aPhoneCopyIsWholeOnlyWhenTheServerOnceAgreed() {
        assertTrue("less than one page: there is no older part", RecentRefresh.isWhole(120, 300, 0));
        assertFalse("nobody has counted yet", RecentRefresh.isWhole(300, 300, 0));
        assertTrue(RecentRefresh.isWhole(640, 300, 640));
        assertTrue("trained without internet since then", RecentRefresh.isWhole(642, 300, 640));
        assertFalse("the phone has thrown a part away", RecentRefresh.isWhole(410, 300, 640));
    }

    @Test
    public void aDifferentNumberMeansSomethingChangedFurtherBack() {
        assertTrue(RecentRefresh.agrees(60, 0, 60));
        assertFalse("one was added on another phone", RecentRefresh.agrees(60, 0, 61));
        assertFalse("one was deleted on another phone", RecentRefresh.agrees(60, 0, 59));
        // Two workouts of this phone wait to be sent. The cloud may or may not have them already.
        assertTrue(RecentRefresh.agrees(58, 2, 58));
        assertTrue(RecentRefresh.agrees(58, 2, 60));
        assertFalse(RecentRefresh.agrees(58, 2, 61));
        assertFalse(RecentRefresh.agrees(58, 2, 57));
    }

    private static List<Workout> days(int from, int to) {
        List<Workout> list = new ArrayList<>();
        for (int i = from; i < to; i++) {
            list.add(workout("d" + i, i));
        }
        return list;
    }

    private static Workout workout(String id, int daysAgo) {
        Workout workout = new Workout();
        workout.setId(id);
        workout.setDateMillis(NOW - daysAgo * DAY);
        workout.setSets(new ArrayList<>(Collections.emptyList()));
        return workout;
    }

    private static List<String> ids(List<Workout> workouts) {
        return workouts.stream().map(Workout::getId).collect(Collectors.toList());
    }
}
