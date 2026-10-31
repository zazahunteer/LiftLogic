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

    /** Age in full years, or 0 when the year of birth is unknown. */
    public static int ageIn(UserProfile profile, int currentYear) {
        return profile.getBirthYear() <= 0 ? 0 : Math.max(0, currentYear - profile.getBirthYear());
    }

    /**
     * The user changed a day by hand, so the plan is theirs now. It still progresses: only an
     * explicit choice of the user locks a plan.
     */
    public static void planEdited(UserProfile profile) {
        if (profile.planModeValue() == UserProfile.PlanMode.GENERATED) {
            profile.setPlanMode(UserProfile.PlanMode.CUSTOM_ADVISED.name());
        }
    }
}
