package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.strength.MuscleStrength;
import com.liftlogic.app.core.strength.MuscleVerdict.Action;
import com.liftlogic.app.core.strength.MuscleVerdict.Recovery;
import com.liftlogic.app.core.strength.Standstill;
import com.liftlogic.app.core.strength.StrengthContext;
import com.liftlogic.app.core.strength.StrengthTrend;

import org.junit.Test;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The result decides first and the number of sets second. */
public class ResultReviewTest {
    private static final long TODAY = 20_800;
    private static final int WEEKS = 12;
    private static final ResultReview.Person RESTED = new ResultReview.Person(Recovery.GOOD, null, null);
    private final UserProfile profile = new UserProfile();

    /** Bench press two times a week for twelve weeks. */
    private List<Workout> bench(double weeklyGrowth, int sets) {
        profile.setTrainingDays(Arrays.asList(1, 4));
        profile.setExperience(UserProfile.Experience.INTERMEDIATE.name());
        profile.setPlan(Arrays.asList(new DayPlan("A", Arrays.asList(new PlannedExercise("bench_press", sets))),
                new DayPlan("B", Arrays.asList(new PlannedExercise("bench_press", sets)))));
        List<Workout> all = new ArrayList<>();
        for (int i = WEEKS * 2; i > 0; i--) {
            double max = 120 * Math.exp(weeklyGrowth * (WEEKS - i / 2.0));
            Workout workout = new Workout();
            workout.setId("w" + i);
            workout.setFinished(true);
            workout.setEpochDay(TODAY - i * 7 / 2 + 3);
            workout.setDateMillis(workout.getEpochDay() * 86_400_000L);
            for (int set = 0; set < sets; set++) {
                SetEntry entry = new SetEntry("bench_press", max * 0.8, 5, 2, 0);
                entry.setEffortRecorded(true);
                workout.getSets().add(entry);
            }
            all.add(workout);
        }
        return all;
    }

    private static StrengthContext context() {
        return StrengthContext.of(TODAY, ZoneOffset.UTC, UserProfile.Experience.INTERMEDIATE);
    }

    private ResultReview review(List<Workout> all, ResultReview.Person person) {
        return ResultReview.of(all, profile, TODAY - 6, TODAY, context(), person);
    }

    @Test
    public void aMuscleThatGetsStrongerIsLeftAloneWithFewSets() {
        List<Workout> all = bench(0.008, 3);
        PeriodReview old = PeriodReview.of(all, profile, TODAY - 6, TODAY);
        assertEquals("the old review counts sets", PeriodReview.Kind.ADD_SETS, old.suggestion.kind);
        assertEquals(MuscleGroup.CHEST, old.suggestion.volume.muscle);
        ResultReview now = review(all, RESTED);
        assertNull(now.muscle);
        assertTrue(now.period.suggestion.volume == null || now.period.suggestion.volume.muscle != MuscleGroup.CHEST);
        assertEquals(1, now.period.growing.size());
    }

    @Test
    public void aStandingMuscleGetsTwoSetsWhenThePersonIsRested() {
        ResultReview now = review(bench(-0.007, 4), RESTED);
        assertNotNull(now.muscle);
        assertEquals(MuscleGroup.CHEST, now.muscle.muscle);
        assertEquals(Action.ADD_SETS, now.muscle.action);
        assertEquals(2, now.muscle.change);
    }

    @Test
    public void aStandingMuscleGetsAThirdLessWhenThePersonIsTired() {
        ResultReview now = review(bench(-0.007, 5), new ResultReview.Person(Recovery.POOR, null, null));
        assertEquals(Action.REST_WEEK, now.muscle.action);
        assertEquals(-3, now.muscle.change);
    }

    @Test
    public void aFallingMuscleWithFastWeightLossGetsAWordAboutFood() {
        ResultReview now = review(bench(-0.02, 4), new ResultReview.Person(Recovery.GOOD, -0.01, null));
        assertEquals(Action.EAT_MORE, now.muscle.action);
        assertEquals(0, now.muscle.change);
    }

    @Test
    public void missedWorkoutsStillComeFirst() {
        List<Workout> all = bench(-0.007, 4);
        all.remove(all.size() - 1);
        all.remove(all.size() - 1);
        ResultReview now = review(all, RESTED);
        assertEquals(PeriodReview.Kind.TRAIN_AS_PLANNED, now.period.suggestion.kind);
        assertNull(now.muscle);
    }

    @Test
    public void workoutsOfAPauseAreNotMissed() {
        List<Workout> all = bench(-0.007, 4);
        all.remove(all.size() - 1);
        all.remove(all.size() - 1);
        profile.setPauses(PauseCalendar.with(null, TODAY - 6, TODAY));
        assertEquals(0, review(all, RESTED).period.planned);
        assertNotEquals(PeriodReview.Kind.TRAIN_AS_PLANNED, review(all, RESTED).period.suggestion.kind);
    }

    @Test
    public void withoutRoomInThePlanTheLiftItselfGetsAnAnswer() {
        List<Workout> all = bench(-0.007, 4);
        // Ten sets of chest on both days already: there is no place for more.
        for (DayPlan day : profile.getPlan()) {
            day.setExercises(Arrays.asList(new PlannedExercise("bench_press", 5), new PlannedExercise("cable_fly", 5)));
        }
        // The other big muscles get enough, so nothing else is more important than the bench press.
        for (MuscleGroup muscle : MuscleGroup.values()) {
            if (!muscle.isSmall() && muscle != MuscleGroup.CHEST) {
                addSets(all, ExerciseCatalog.forMuscle(muscle).get(0).getId());
            }
        }
        ResultReview now = review(all, new ResultReview.Person(Recovery.GOOD, null, 1.0));
        assertNull(now.muscle);
        assertEquals("bench_press", now.exercise.getId());
        assertEquals(Standstill.Action.OTHER_REPS, now.standstill.action);
        assertTrue(now.standstill.findings.contains(Standstill.Finding.SHORT_SLEEP));
    }

    /** Six sets without weight in every workout, so nothing can be said about the strength in them. */
    private static void addSets(List<Workout> all, String exerciseId) {
        for (Workout workout : all) {
            for (int set = 0; set < 6; set++) {
                workout.getSets().add(new SetEntry(exerciseId, 0, 10, 2, 0));
            }
        }
    }

    @Test
    public void nobodyIsToldThatALiftGrowsWhileItsEstimateGoesDown() {
        MuscleStrength slowlyDown = MuscleStrength.of(MuscleGroup.CHEST, bench(-0.002, 4), context());
        assertTrue(slowlyDown.change(6) < 0);
        assertEquals(StrengthTrend.UNCLEAR, slowlyDown.trend);
    }

    @Test
    public void theStrengthOfAMuscleIsShownAsAPercentage() {
        MuscleStrength up = MuscleStrength.of(MuscleGroup.CHEST, bench(0.008, 3), context());
        assertEquals(StrengthTrend.GROWING, up.trend);
        assertEquals(0.049, up.change(6), 0.015);
        assertNull(MuscleStrength.of(MuscleGroup.BACK, bench(0.008, 3), context()).change(6));
        assertEquals(StrengthTrend.NOT_ENOUGH_DATA,
                MuscleStrength.of(MuscleGroup.BACK, bench(0.008, 3), context()).trend);
    }
}
