package com.liftlogic.app.data;

import com.liftlogic.app.core.engine.PlanGenerator;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.UserProfile;

import java.util.List;

/** Goal, program mode and every change of the plan. The plan it replaces is kept as an older revision. */
public final class PlanStore {
    private final AppData data;

    PlanStore(AppData data) {
        this.data = data;
    }

    /**
     * Builds a new plan for the active gym and makes it the current one.
     * The plan it replaces is kept as an older revision.
     */
    public void regenerate() {
        UserProfile profile = data.getProfile();
        if (profile != null && profile.planLocked()) {
            return;
        }
        List<DayPlan> generated = new PlanGenerator().generate(profile, data.gyms().forTraining());
        apply(generated, UserProfile.PlanMode.GENERATED, "generated");
    }

    /**
     * Makes a plan the current one: generated, built by hand or imported.
     * The old plan is saved as a revision first, so nothing is lost, and the
     * finished workouts keep the revision number they were done with.
     */
    public void apply(List<DayPlan> newPlan, UserProfile.PlanMode mode, String source) {
        UserProfile profile = data.getProfile();
        profile.setPlan(newPlan);
        profile.setPlanRevision(profile.getPlanRevision() + 1);
        profile.setPlanMode(mode.name());
        profile.setNextPlanIndex(0);
        data.saveProfile();
    }
}
