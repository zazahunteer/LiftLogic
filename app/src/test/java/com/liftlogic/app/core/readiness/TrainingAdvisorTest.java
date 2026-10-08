package com.liftlogic.app.core.readiness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.readiness.ReadinessSnapshot.Reason;
import com.liftlogic.app.core.readiness.TrainingAdvisor.Level;

import org.junit.Test;

/**
 * Tests of the step from a readiness snapshot to a suggestion for the workout.
 */
public class TrainingAdvisorTest {

    private final TrainingAdvisor advisor = new TrainingAdvisor();

    private static ReadinessSnapshot snapshot(double score, Reason... reasons) {
        ReadinessSnapshot snapshot = new ReadinessSnapshot();
        snapshot.rawScore = score;
        snapshot.showScore = true;
        for (Reason reason : reasons) {
            snapshot.reasons.add(reason);
        }
        return snapshot;
    }

    @Test
    public void usualReadinessMeansTrainAsPlanned() {
        assertEquals(Level.AS_PLANNED, advisor.suggest(snapshot(85)));
    }

    @Test
    public void symptomsComeBeforeAnyNumber() {
        assertEquals(Level.SEEK_HELP, advisor.suggest(snapshot(95, Reason.ACUTE_SYMPTOMS)));
        assertEquals(Level.SKIP_HEAVY, advisor.suggest(snapshot(95, Reason.ILLNESS)));
    }

    @Test
    public void painIsNeverAnsweredWithTrainAsPlanned() {
        for (int score = 0; score <= 100; score += 5) {
            assertEquals(Level.AVOID_PAIN, advisor.suggest(snapshot(score, Reason.PAIN)));
        }
        // Also before there is a score at all.
        ReadinessSnapshot noScore = ReadinessSnapshot.empty();
        noScore.reasons.add(Reason.PAIN);
        assertEquals(Level.AVOID_PAIN, advisor.suggest(noScore));
    }

    @Test
    public void theMostSeriousReasonWins() {
        assertEquals(Level.SEEK_HELP, advisor.suggest(
                snapshot(95, Reason.PAIN, Reason.ILLNESS, Reason.ACUTE_SYMPTOMS)));
        assertEquals(Level.SKIP_HEAVY, advisor.suggest(snapshot(95, Reason.PAIN, Reason.ILLNESS)));
        assertEquals(Level.AVOID_PAIN, advisor.suggest(snapshot(30, Reason.PAIN, Reason.HIGH_FATIGUE)));
    }

    @Test
    public void painDoesNotSilentlyChangeTheWholeWorkout() {
        assertNull(advisor.adviceFor(Level.AVOID_PAIN));
        // A tired day is still offered a lighter session next to the pain advice.
        assertEquals(Level.REDUCE_VOLUME, advisor.suggestByScore(snapshot(65, Reason.PAIN, Reason.HIGH_FATIGUE)));
    }

    @Test
    public void withoutAScoreTheAppAsksForACheckIn() {
        ReadinessSnapshot snapshot = ReadinessSnapshot.empty();
        assertEquals(Level.NEED_CHECK_IN, advisor.suggest(snapshot));
    }

    @Test
    public void aCombinedWarningWithAGoodScoreOnlyAsksToWarmUp() {
        assertEquals(Level.WARM_UP_AND_SEE, advisor.suggest(snapshot(80, Reason.COMBINED_WARNING)));
    }

    @Test
    public void aBorderlineScoreNeedsReportedFatigueToCutVolume() {
        assertEquals(Level.WARM_UP_AND_SEE, advisor.suggest(snapshot(65, Reason.SLEEP_BELOW_TARGET)));
        assertEquals(Level.REDUCE_VOLUME, advisor.suggest(snapshot(65, Reason.HIGH_FATIGUE)));
    }

    @Test
    public void aLowScoreWithTwoBadSignalsMeansALightSession() {
        assertEquals(Level.REDUCE_VOLUME, advisor.suggest(snapshot(40, Reason.SLEEP_DEBT)));
        assertEquals(Level.LIGHT_OR_MOVE,
                advisor.suggest(snapshot(40, Reason.SLEEP_DEBT, Reason.RHR_ABOVE_NORM)));
    }

    @Test
    public void theCategoryFollowsTheShownNumber() {
        // 74.5 is shown as 75, so it must count as "normal" too.
        assertEquals(Level.AS_PLANNED, advisor.suggest(snapshot(74.5)));
        assertEquals(Level.WARM_UP_AND_SEE, advisor.suggest(snapshot(74.4)));
    }

    @Test
    public void onlySomeLevelsChangeTheWorkout() {
        assertNull(advisor.adviceFor(Level.AS_PLANNED));
        assertNull(advisor.adviceFor(Level.WARM_UP_AND_SEE));
        assertNull(advisor.adviceFor(Level.NEED_CHECK_IN));
        assertNull(advisor.adviceFor(Level.SEEK_HELP));

        TrainingAdvice reduce = advisor.adviceFor(Level.REDUCE_VOLUME);
        assertFalse(reduce.isProgressionAllowed());
        assertTrue(reduce.isAccessoriesOnly());
        assertEquals(2, reduce.adjustSets(3));

        TrainingAdvice light = advisor.adviceFor(Level.LIGHT_OR_MOVE);
        assertFalse(light.isAccessoriesOnly());
        assertEquals(1, light.adjustSets(1));
    }
}
