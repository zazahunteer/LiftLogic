package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.strength.MuscleStrength;
import com.liftlogic.app.core.strength.MuscleVerdict;
import com.liftlogic.app.core.strength.MuscleVerdict.Action;
import com.liftlogic.app.core.strength.MuscleVerdict.Recovery;
import com.liftlogic.app.core.strength.Standstill;
import com.liftlogic.app.core.strength.StrengthConfig;
import com.liftlogic.app.core.strength.StrengthContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The review of a period that looks at the result first: what got stronger is left alone, what stands still
 * gets one change. Only where the strength says nothing does {@link PeriodReview} count sets.
 */
public final class ResultReview {

    /** What is known about the person besides the workouts. Everything may be missing. */
    public static final class Person {
        final Recovery recovery;
        final Double weightChange;
        final Double shortSleep;

        /**
         * @param weightChange change of the body weight a week as a share, or null
         * @param shortSleep   hours below the usual night on average, or null
         */
        public Person(Recovery recovery, Double weightChange, Double shortSleep) {
            this.recovery = recovery;
            this.weightChange = weightChange;
            this.shortSleep = shortSleep;
        }
    }

    public final PeriodReview period;
    /** The one muscle to change something for, or null. */
    public final MuscleVerdict muscle;
    /** The one exercise that stands still, or null. */
    public final Exercise exercise;
    /** What could be the reason and what to try, only with {@link #exercise}. */
    public final Standstill standstill;

    private ResultReview(PeriodReview period, MuscleVerdict muscle, Exercise exercise, Standstill standstill) {
        this.period = period;
        this.muscle = muscle;
        this.exercise = exercise;
        this.standstill = standstill;
    }

    /**
     * Exactly one of these is the suggestion: {@link #muscle}, then {@link #exercise}, then the one of
     * {@link #period}.
     */
    public static ResultReview of(List<Workout> finished, UserProfile profile, long from, long to,
                                  StrengthContext strength, Person person) {
        PeriodReview period = PeriodReview.of(finished, profile, from, to, strength);
        PeriodReview.Kind kind = period.suggestion.kind;
        if (kind == PeriodReview.Kind.EASY_WEEK || kind == PeriodReview.Kind.TRY_THE_NEW_PLAN
                || kind == PeriodReview.Kind.TRAIN_AS_PLANNED) {
            return new ResultReview(period, null, null, null);
        }
        MuscleVerdict verdict = mostImportant(finished, profile, period, strength, person);
        if (verdict != null) {
            return new ResultReview(period, verdict, null, null);
        }
        if (kind != PeriodReview.Kind.STANDS_STILL) {
            return new ResultReview(period, null, null, null);
        }
        Exercise lift = period.suggestion.exercise;
        double done = period.planned == 0 ? 1 : period.workouts.size() / (double) period.planned;
        return new ResultReview(period, null, lift, Standstill.of(done, person.shortSleep, person.weightChange,
                person.recovery == Recovery.POOR, hasRoom(profile, period, lift)));
    }

    private static MuscleVerdict mostImportant(List<Workout> finished, UserProfile profile, PeriodReview period,
                                               StrengthContext strength, Person person) {
        List<MuscleVerdict> found = new ArrayList<>();
        for (PeriodReview.Volume item : period.volumes) {
            MuscleVerdict verdict = MuscleVerdict.of(item.muscle,
                    MuscleStrength.of(item.muscle, finished, strength).trend, item.sets, person.recovery,
                    person.weightChange);
            boolean possible = verdict.action == Action.EAT_MORE || verdict.change != 0 && PlanAdjuster.canChange(
                    profile.getPlan(), item.muscle, Integer.signum(verdict.change), PlanDay.MOST_SETS_A_MUSCLE);
            if (possible) {
                found.add(verdict);
            }
        }
        // Food before rest, rest before more work, and the muscles the user cares about first.
        return found.stream().min(Comparator.comparing((MuscleVerdict item) -> -item.action.ordinal())
                .thenComparing(item -> !profile.isPriority(item.muscle))).orElse(null);
    }

    private static boolean hasRoom(UserProfile profile, PeriodReview period, Exercise lift) {
        for (PeriodReview.Volume item : period.volumes) {
            if (item.muscle == lift.getPrimary()) {
                return item.sets < StrengthConfig.MANY_SETS && PlanAdjuster.canChange(profile.getPlan(), item.muscle,
                        1, PlanDay.MOST_SETS_A_MUSCLE);
            }
        }
        return false;
    }
}
