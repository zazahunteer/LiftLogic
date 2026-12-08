package com.liftlogic.app.core.strength;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.engine.SessionTargets;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlateStack;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.RangedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import org.junit.Test;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The rules around the formulas: which set counts, what an answer means, and what is never asked for. */
public class LiftTimelineTest {
    private static final String BENCH = "bench_press";
    private static final long DAY = 20_000;
    private final List<Workout> history = new ArrayList<>();

    private static StrengthContext context(long day) {
        return StrengthContext.of(day, ZoneOffset.UTC, UserProfile.Experience.INTERMEDIATE);
    }

    private static SetEntry set(double kg, int reps, Integer left) {
        SetEntry set = new SetEntry(BENCH, kg, reps, left == null ? 0 : left, 0);
        set.setEffortRecorded(left != null);
        return set;
    }

    private Workout did(long day, SetEntry... sets) {
        Workout workout = new Workout();
        workout.setId("w" + day);
        workout.setDateMillis(day * 86_400_000L);
        workout.setFinished(true);
        Collections.addAll(workout.getSets(), sets);
        history.add(workout);
        return workout;
    }

    private static void asked(Workout workout, double kg, int reps, Prescription.Reason reason) {
        Prescription target = new Prescription(BENCH, kg, reps, 3, reason).withPlan(5, 2, 180).withRange(3, 5);
        SessionTargets.freeze(workout, target, 180);
        SessionTargets.remember(workout, target);
    }

    private LiftTimeline line(long day) {
        return LiftTimeline.of(ExerciseCatalog.byId(BENCH), history, context(day));
    }

    private static Exercise bench(int low, int high) {
        return new RangedExercise(ExerciseCatalog.byId(BENCH), low, high);
    }

    private Prescription next(int low, int high, long day, Gym gym, TrainingAdvice advice) {
        return StrengthPlanner.next(bench(low, high), 3, 2, line(day), gym, advice, context(day));
    }

    private static Gym gym() {
        return Gym.conventional(null, false);
    }

    /** The journal of the owner. "Easy" is no number, so it is no answer: only what was recorded is used. */
    @Test
    public void theJournalOfTheOwnerGivesAMaxOfAbout147() {
        did(DAY, set(127.5, 3, 1));
        did(DAY + 7, set(127.5, 3, null));
        did(DAY + 14, set(130, 3, null));
        did(DAY + 21, set(135, 1, null));
        did(DAY + 28, set(130, 4, null));
        StrengthState now = line(DAY + 28).today();
        System.out.printf("journal: %.1f kg, give or take %.1f, growth %.2f%% a week%n", now.max(),
                now.max() * now.uncertainty(), now.weeklyGrowth() * 100);
        assertTrue("max " + now.max(), now.max() >= 146 && now.max() <= 148);
    }

    @Test
    public void warmUpsDropSetsAndConflictsAreNotJudged() {
        SetEntry warmUp = set(150, 5, 2);
        warmUp.setType(SetEntry.TYPE_WARMUP);
        SetEntry drop = set(140, 8, 0);
        drop.setType(SetEntry.TYPE_DROP);
        SetEntry conflict = set(145, 5, 2);
        conflict.setSyncConflict(true);
        did(DAY, warmUp, set(100, 5, 2), set(110, 5, 2), set(110, 4, 1), drop, conflict);
        LiftTimeline.Point point = line(DAY).last();
        assertEquals(110, point.set.getWeight(), 0);
        assertEquals("the first of the heaviest sets", 5, point.set.getReps());
    }

    @Test
    public void setsOfMoreThanTwelveRepsAreLeftOut() {
        did(DAY, set(60, 20, 1));
        assertTrue(line(DAY).isEmpty());
        assertNull(next(3, 5, DAY + 3, gym(), null));
        did(DAY + 3, set(100, 5, 2));
        assertEquals(1, line(DAY + 3).points().size());
    }

    @Test
    public void zerosNobodyTypedAreNoAnswers() {
        did(DAY, oldSet(0));
        double imported = line(DAY).today().max();
        history.clear();
        did(DAY, oldSet(0));
        did(DAY - 7, oldSet(2));
        double typed = LiftTimeline.of(ExerciseCatalog.byId(BENCH), history, context(DAY)).last().result;
        assertTrue("an unknown zero is not a set to failure", imported > typed + 3);
    }

    private static SetEntry oldSet(int left) {
        SetEntry set = set(100, 5, left);
        set.setEffortRecorded(null);
        return set;
    }

    @Test
    public void aCorrectedSetLeavesNoTrace() {
        did(DAY, set(100, 5, 2));
        double before = line(DAY + 7).today().max();
        Workout wrong = did(DAY + 3, set(200, 5, 2));
        assertTrue(line(DAY + 7).today().max() > before + 5);
        history.remove(wrong);
        assertEquals(before, line(DAY + 7).today().max(), 1e-9);
    }

    @Test
    public void setsWithoutAnswersThatWentAsAskedDoNotLowerTheEstimate() {
        did(DAY, set(120, 5, 2));
        double before = line(DAY).today().max();
        for (int i = 1; i <= 10; i++) {
            asked(did(DAY + i * 3L, set(115, 5, null)), 115, 5, Prescription.Reason.BY_ESTIMATE);
        }
        assertTrue(line(DAY + 30).today().max() >= before - 0.5);
    }

    @Test
    public void nobodyGetsStrongerInALongBreakAndTheFirstDayIsLighter() {
        did(DAY, set(120, 5, 2));
        double before = line(DAY).today().max();
        assertTrue(line(DAY + 200).today().max() < before * 1.02);
        Prescription usual = next(3, 5, DAY + 21, gym(), null);
        Prescription back = next(3, 5, DAY + 22, gym(), null);
        assertEquals(Prescription.Reason.AFTER_BREAK, back.getReason());
        assertEquals(usual.getWeight() * 0.9, back.getWeight(), 3.5);
    }

    @Test
    public void theTargetIsNeverFarAboveWhatWasLiftedLately() {
        did(DAY, set(100, 12, 4));
        did(DAY + 3, set(100, 12, 4));
        Prescription heavy = next(1, 2, DAY + 6, gym(), null);
        assertEquals(105, heavy.getWeight(), 0);
        Gym bigPlates = gym();
        bigPlates.setPlates(Collections.singletonList(new PlateStack(5, 20)));
        assertEquals("one step of the plates is always allowed", 110,
                next(1, 2, DAY + 6, bigPlates, null).getWeight(), 0);
    }

    @Test
    public void everyWeightCanBePutOnTheBar() {
        did(DAY, set(112.5, 5, 2));
        Gym bigPlates = gym();
        bigPlates.setPlates(Collections.singletonList(new PlateStack(2.5, 20)));
        for (int high = 2; high <= 12; high++) {
            Prescription target = next(Math.max(1, high - 2), high, DAY + 4, bigPlates, null);
            assertEquals(0, (target.getWeight() - 20) % 5, 1e-9);
            assertTrue(target.getReps() >= Math.max(1, high - 2) && target.getReps() <= high);
        }
    }

    @Test
    public void onAPainfulPlaceNothingGrows() {
        did(DAY, set(120, 5, 4));
        did(DAY + 4, set(120, 5, 4));
        TrainingAdvice careful = new TrainingAdvice(TrainingAdvice.Decision.TRAIN_LIGHT, false, 1, 0);
        assertTrue(next(3, 5, DAY + 7, gym(), null).getWeight() > 120);
        Prescription held = next(3, 5, DAY + 7, gym(), careful);
        assertEquals(120, held.getWeight(), 0);
        assertEquals(Prescription.Reason.HOLD, held.getReason());
    }

    @Test
    public void threeWorkoutsWithoutAnAnswerAskForOneOpenSet() {
        for (int i = 0; i < 3; i++) {
            assertFalse(line(DAY + 20).answersMissing());
            did(DAY + i * 4L, set(120, 5, null));
        }
        assertEquals(Prescription.Reason.OPEN_SET, next(3, 5, DAY + 12, gym(), null).getReason());
        assertEquals("not for one or two reps", Prescription.Reason.BY_ESTIMATE,
                next(1, 2, DAY + 12, gym(), null).getReason());
        TrainingAdvice pain = new TrainingAdvice(TrainingAdvice.Decision.TRAIN_LIGHT, false, 1, 0);
        assertFalse(Prescription.Reason.OPEN_SET == next(3, 5, DAY + 12, gym(), pain).getReason());
        did(DAY + 12, set(120, 5, 2));
        assertEquals(Prescription.Reason.BY_ESTIMATE, next(3, 5, DAY + 16, gym(), null).getReason());
    }

    @Test
    public void theRestOfTheSetsFollowsAVeryDifferentFirstSet() {
        did(DAY, set(127.5, 4, 2));
        Prescription target = new Prescription(BENCH, 130, 5, 3, Prescription.Reason.BY_ESTIMATE).withPlan(5, 2, 180);
        LiftTimeline line = line(DAY + 7);
        assertEquals("as planned", 0, correction(target, 5, 2, line), 0);
        assertEquals("one rep is no news", 0, correction(target, 5, 1, line), 0);
        assertEquals("no answer and all reps done", 0, correction(target, 5, null, line), 0);
        double lighter = correction(target, 4, 0, line);
        assertTrue("lighter " + lighter, lighter >= 117.5 && lighter <= 122.5);
        assertEquals("much easier: one careful step", 135, correction(target, 5, 5, line), 2.5);
        assertEquals(0, correction(target, 5, 3, line), 0);
    }

    private static double correction(Prescription target, int reps, Integer left, LiftTimeline line) {
        return StrengthPlanner.correction(bench(3, 5), target, reps, left, line, gym(), context(DAY + 7));
    }

    @Test
    public void someoneWeakerThanTheEmptyBarGetsALighterOne() {
        did(DAY, set(12.5, 8, 2));
        Prescription target = next(6, 8, DAY + 3, gym(), null);
        assertTrue("weight " + target.getWeight(), target.getWeight() > 0 && target.getWeight() <= 15);
    }
}
