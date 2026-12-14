package com.liftlogic.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.engine.PlanGenerator;
import com.liftlogic.app.core.engine.ProgressionEngine;
import com.liftlogic.app.core.engine.VoiceSetParser;
import com.liftlogic.app.core.engine.VolumeCalculator;
import com.liftlogic.app.core.engine.WeeklyStats;
import com.liftlogic.app.core.engine.WorkoutCompletion;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.CheckIn;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.core.readiness.LoadSession;
import com.liftlogic.app.core.readiness.ReadinessConfig;
import com.liftlogic.app.core.readiness.ReadinessEngine;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.core.readiness.TrainingAdvice;
import com.liftlogic.app.core.readiness.TrainingAdvisor;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Status of the roadmap (LIFTLOGIC_IDEAL_PROMPT.md), part 1: behaviour.
 * Every test is one item. Red means "not done yet", green means "done".
 * The names start with the number of the item, so the list reads like a checklist.
 */
public class RoadmapLogicTest {

    private static final long DAY = 86_400_000L;
    private static final String BENCH = "bench_press";

    private final Gym gym = Gym.conventional(null, false);
    private final ProgressionEngine engine = new ProgressionEngine();

    /** A finished workout. rir = null means that the app never asked, as in a generated plan. */
    private static Workout done(int day, double weight, int reps, int sets, Integer rir, Prescription.Reason reason) {
        Workout workout = new Workout();
        workout.setId("w" + day);
        workout.setEpochDay(20_000 + day);
        workout.setDateMillis((20_000L + day) * DAY);
        workout.setFinished(true);
        for (int i = 0; i < sets; i++) {
            SetEntry set = new SetEntry(BENCH, weight, reps, rir == null ? 0 : rir, workout.getDateMillis() + i);
            set.setEffortRecorded(rir != null);
            workout.getSets().add(set);
        }
        if (reason != null) {
            workout.getReasons().put(BENCH, reason.name());
        }
        return workout;
    }

    private static PlannedExercise line(int min, int max) {
        PlannedExercise line = new PlannedExercise(BENCH, 3);
        line.setRepsMin(min);
        line.setRepsMax(max);
        return line;
    }

    /** The user does exactly what the app asks. Gives the last suggested weight. */
    private double follow(int workouts, Integer rir) {
        Exercise bench = ExerciseCatalog.byId(BENCH);
        List<Workout> history = new ArrayList<>();
        history.add(done(0, 80, 6, 3, rir, null));
        double best = 80;
        for (int i = 1; i < workouts; i++) {
            Prescription next = engine.prescribe(bench, new PlannedExercise(BENCH, 3), false, history, gym, null);
            best = Math.max(best, next.getWeight());
            history.add(done(i * 4, next.getWeight(), next.getReps(), next.getSets(), rir, next.getReason()));
        }
        return best;
    }

    @Test
    public void s1_1_weightGrowsWhenTheAppNeverAskedForRir() {
        double best = follow(24, null);
        assertTrue("24 workouts done as asked, best weight is still " + best + " kg", best > 80);
    }

    @Test
    public void s1_1_weightGrowsWithRecordedRir() {
        assertTrue(follow(24, 2) > 80);
    }

    @Test
    public void s1_1_weightWaitsWhenEverySetWasToFailure() {
        Prescription next = engine.prescribe(ExerciseCatalog.byId(BENCH), line(6, 10), false,
                Arrays.asList(done(0, 80, 10, 3, 0, null)), gym, null);
        assertEquals(80, next.getWeight(), 0.001);
    }

    @Test
    public void s1_2_aVolumeDayDoesNotCopyTheHeavyDay() {
        List<Workout> history = Arrays.asList(done(0, 75, 9, 3, 2, null), done(4, 100, 4, 3, 2, null));
        Prescription next = engine.prescribe(ExerciseCatalog.byId(BENCH), line(8, 10), false, history, gym, null);
        assertTrue("did 75 kg x 9 on the last volume day, the app now asks for " + next.getWeight() + " x "
                + next.getReps(), next.getWeight() >= 70 && next.getWeight() <= 80);
    }

    @Test
    public void s1_2_aHeavyDayDoesNotCopyTheVolumeDay() {
        List<Workout> history = Arrays.asList(done(0, 100, 4, 3, 2, null), done(4, 75, 9, 3, 2, null));
        Prescription next = engine.prescribe(ExerciseCatalog.byId(BENCH), line(3, 5), false, history, gym, null);
        assertTrue("did 100 kg x 4 on the last heavy day, the app now asks for " + next.getWeight() + " x "
                + next.getReps(), next.getWeight() >= 97.5 && next.getWeight() <= 105);
    }

    @Test
    public void s1_3_newPainChangesTheAdvice() {
        ReadinessSnapshot snapshot = new ReadinessSnapshot();
        snapshot.rawScore = 90.0;
        snapshot.showScore = true;
        snapshot.reasons.add(ReadinessSnapshot.Reason.PAIN);
        assertNotEquals(TrainingAdvisor.Level.AS_PLANNED, new TrainingAdvisor().suggest(snapshot));
    }

    /** Check-in, typed sleep and a known effort of every workout, but no watch. */
    private static ReadinessSnapshot withoutWatch(Double effort) {
        long today = 20_000;
        ReadinessEngine.Input in = new ReadinessEngine.Input();
        in.todayEpochDay = today;
        in.todayStartMillis = today * DAY;
        in.asOfMillis = in.todayStartMillis + 9 * 3_600_000L;
        in.sleepTargetMinutes = 480;
        CheckIn checkIn = new CheckIn();
        checkIn.setTimeMillis(in.asOfMillis - 1000);
        checkIn.setEnergy(4);
        checkIn.setFatigue(2);
        checkIn.setStress(2);
        in.checkIn = checkIn;
        for (int i = 0; i < 4; i++) {
            DayMetrics day = new DayMetrics(today - i);
            day.sleepMinutes = 480.0;
            day.sleepSourceQuality = ReadinessConfig.SOURCE_MANUAL;
            in.days.add(day);
        }
        in.logStartEpochDay = today - 60;
        for (int i = 1; i < 60; i += 2) {
            in.sessions.add(new LoadSession(in.asOfMillis - i * DAY, 60, effort));
        }
        return new ReadinessEngine().compute(in);
    }

    @Test
    public void s1_4_theFormulaGivesAScoreWithoutAWatchOnceEffortIsKnown() {
        ReadinessSnapshot snapshot = withoutWatch(7.0);
        assertTrue("coverage " + snapshot.coverage, snapshot.showScore);
    }

    @Test
    public void s2_01_theGoalChangesThePlan() {
        List<String> plans = new ArrayList<>();
        for (UserProfile.Goal goal : UserProfile.Goal.values()) {
            UserProfile profile = new UserProfile();
            profile.setTrainingDays(Arrays.asList(1, 3, 5));
            profile.setGoal(goal.name());
            StringBuilder text = new StringBuilder();
            for (DayPlan day : new PlanGenerator().generate(profile, gym)) {
                for (PlannedExercise item : day.getExercises()) {
                    text.append(item.getExerciseId()).append(item.getSets()).append(item.getRepsMin())
                            .append(item.getRepsMax()).append(item.getRestSeconds()).append(';');
                }
            }
            plans.add(text.toString());
        }
        assertTrue("all " + plans.size() + " goals give the same plan", plans.stream().distinct().count() > 1);
    }

    @Test
    public void s2_02_aNormalPlanReachesTheAppsOwnTargets() {
        UserProfile profile = new UserProfile();
        profile.setTrainingDays(Arrays.asList(1, 3, 5));
        List<String> below = new ArrayList<>();
        List<DayPlan> plan = new PlanGenerator().generate(profile, gym);
        for (MuscleGroup muscle : MuscleGroup.values()) {
            double sets = 0;
            for (DayPlan day : plan) {
                for (PlannedExercise item : day.getExercises()) {
                    sets += item.getSets() * ExerciseCatalog.byId(item.getExerciseId()).muscleShare(muscle);
                }
            }
            if (VolumeCalculator.status(sets, VolumeCalculator.targetFor(muscle, profile))
                    == VolumeCalculator.Status.BELOW) {
                below.add(muscle.name());
            }
        }
        assertTrue("3 days, default length: below target " + below, below.size() <= 3);
    }

    @Test
    public void s2_06_aForgottenWorkoutIsNotFourteenHours() {
        Workout workout = new Workout();
        workout.setDateMillis(0);
        workout.getSets().add(new SetEntry(BENCH, 80, 8, 2, 3_600_000L));
        WorkoutCompletion.complete(workout, 14 * 3_600_000L);
        assertTrue("saved duration " + workout.getDurationSeconds() / 3600 + " h",
                workout.getDurationSeconds() <= 2 * 3600);
    }

    @Test
    public void s2_08_zeroKilosIsNotABaseForGrowth() {
        Prescription next = engine.prescribe(ExerciseCatalog.byId(BENCH), new PlannedExercise(BENCH, 3), false,
                Arrays.asList(done(0, 0, 10, 3, 2, null)), gym, null);
        assertNotEquals("0 kg on the bar became " + next.getWeight() + " kg",
                Prescription.Reason.INCREASE_WEIGHT, next.getReason());
    }

    @Test
    public void s2_09_voiceUnderstandsRepsBeforeWeight() {
        VoiceSetParser.Result result = VoiceSetParser.parse("8 reps at 80 kilos");
        assertEquals(80, result.weight, 0.001);
        assertEquals(8, result.reps);
    }

    @Test
    public void s2_10_noEndlessRepsWhenEverySetIsInConflict() {
        Workout workout = done(0, 80, 8, 3, 2, null);
        for (SetEntry set : workout.getSets()) {
            set.setSyncConflict(true);
        }
        Prescription next = engine.prescribe(ExerciseCatalog.byId(BENCH), new PlannedExercise(BENCH, 3), false,
                Arrays.asList(workout), gym,
                new TrainingAdvice(TrainingAdvice.Decision.TRAIN_LIGHT, false, 1, -1, false));
        assertTrue("asks for " + next.getReps() + " reps", next.getReps() <= 100);
    }

    @Test
    public void s2_11_anUnfinishedWorkoutIsNotInTheWeek() {
        Workout open = done(0, 80, 8, 3, 2, null);
        open.setFinished(false);
        assertEquals(0, WeeklyStats.build(Arrays.asList(open), new UserProfile(), 20_000).getWorkouts());
    }
}
