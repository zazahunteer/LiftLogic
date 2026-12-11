package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.RangedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.strength.DayForm;
import com.liftlogic.app.core.strength.LiftTimeline;
import com.liftlogic.app.core.strength.StrengthContext;
import com.liftlogic.app.core.strength.StrengthTrend;

import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The new calculation as a coach of {@link PeopleSimulation}. It also counts how often it sees a standstill. */
final class StrengthCoach implements PeopleSimulation.Coach {
    /** False for people without a watch. */
    boolean watch = true;
    UserProfile.Experience experience = UserProfile.Experience.INTERMEDIATE;
    int judged;
    int standing;
    int growing;
    /** People who were told at least once that they stand still. */
    int peopleStanding;
    private boolean stoodStill;
    private final Map<Long, Double> forms = new HashMap<>();

    @Override
    public Prescription next(List<Workout> history, PlannedExercise line, Gym gym, long day, double hoursShort) {
        if (history.size() == 1) {
            forms.clear(); // the next person
            peopleStanding += stoodStill ? 1 : 0;
            stoodStill = false;
        }
        if (watch) {
            forms.put(day, DayForm.multiplier(hoursShort, null, null, null, DayForm.SLEEP_PER_HOUR));
        }
        StrengthContext context = StrengthContext.of(day, ZoneOffset.UTC, experience).withForms(forms);
        Exercise bench = RangedExercise.of(PeopleSimulation.BENCH, line);
        LiftTimeline timeline = LiftTimeline.of(bench, history, context);
        StrengthTrend trend = StrengthTrend.of(timeline);
        judged += trend == StrengthTrend.NOT_ENOUGH_DATA ? 0 : 1;
        standing += trend.isStuck() ? 1 : 0;
        stoodStill |= trend.isStuck();
        growing += trend == StrengthTrend.GROWING ? 1 : 0;
        return new ProgressionEngine(context).prescribe(PeopleSimulation.BENCH, line, false, history, gym, null);
    }
}
