package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.UserProfile;

/** What follows from the fields of a profile. It is worked out when it is needed and never saved. */
public final class ProfileRules {

    private ProfileRules() {
    }

    /** True when this lift is trained for strength while the rest follows the main goal. */
    public static boolean strengthLift(UserProfile profile, String id) {
        return profile.getBlock() != null && profile.getBlock().isFor(id) || profile.getLiftGoals() != null
                && UserProfile.Goal.STRENGTH.name().equals(profile.getLiftGoals().get(id));
    }
}
