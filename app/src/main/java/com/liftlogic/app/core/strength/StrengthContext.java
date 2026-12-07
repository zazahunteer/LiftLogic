package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.model.UserProfile;

/** What the strength model has to know besides the workouts: which day it is and who trains. */
public final class StrengthContext {
    /** Growth a week as a share, before the history of this person says something else. */
    public static double usualGrowth(UserProfile.Experience experience) {
        return experience == UserProfile.Experience.ADVANCED ? StrengthConfig.GROWTH_ADVANCED
                : experience == UserProfile.Experience.INTERMEDIATE ? StrengthConfig.GROWTH_INTERMEDIATE
                : StrengthConfig.GROWTH_BEGINNER;
    }
}
