package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.engine.ProgressData;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

/** What the strength model has to know besides the workouts: which day it is and who trains. */
public final class StrengthContext {
    private final long today;
    private final ZoneId zone;
    private final double usualGrowth;
    /** The form of a day from the watch and the answers, by day. A missing day was a usual one. */
    private final Map<Long, Double> forms;
    /** The running bench goal, or null. */
    private final BenchBlock block;

    private StrengthContext(long today, ZoneId zone, double usualGrowth, Map<Long, Double> forms, BenchBlock block) {
        this.today = today;
        this.zone = zone;
        this.usualGrowth = usualGrowth;
        this.forms = forms;
        this.block = block;
    }

    public static StrengthContext of(long today, ZoneId zone, UserProfile.Experience experience) {
        return new StrengthContext(today, zone, usualGrowth(experience), new HashMap<>(), null);
    }

    /** @param forms multipliers of {@link DayForm} by epoch day */
    public StrengthContext withForms(Map<Long, Double> forms) {
        return new StrengthContext(today, zone, usualGrowth, new HashMap<>(forms), block);
    }

    public StrengthContext withBlock(BenchBlock block) {
        return new StrengthContext(today, zone, usualGrowth, forms, block);
    }

    public BenchBlock block() {
        return block;
    }

    /** Growth a week as a share, before the history of this person says something else. */
    public static double usualGrowth(UserProfile.Experience experience) {
        return experience == UserProfile.Experience.ADVANCED ? StrengthConfig.GROWTH_ADVANCED
                : experience == UserProfile.Experience.INTERMEDIATE ? StrengthConfig.GROWTH_INTERMEDIATE
                : StrengthConfig.GROWTH_BEGINNER;
    }

    long today() {
        return today;
    }

    long dayOf(Workout workout) {
        return ProgressData.day(workout, zone);
    }

    double usualGrowth() {
        return usualGrowth;
    }

    double formOn(long day) {
        Double form = forms.get(day);
        return form == null ? 1 : form;
    }
}
