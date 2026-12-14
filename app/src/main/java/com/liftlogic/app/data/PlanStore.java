package com.liftlogic.app.data;

import com.google.firebase.firestore.Source;
import com.google.gson.Gson;
import com.liftlogic.app.core.engine.PlanChange;
import com.liftlogic.app.core.engine.PlanGenerator;
import com.liftlogic.app.core.engine.ProfileRules;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.TrainingPause;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Goal, program mode and every change of the plan. The plan it replaces is kept as an older revision. */
public final class PlanStore {
    private final AppData data;

    PlanStore(AppData data) {
        this.data = data;
    }

    public enum Choice {GOAL, MODE}

    /** Changes what is expected of the user and nothing that was done. The group compares with the smaller plan too. */
    public void setPauses(List<TrainingPause> pauses) {
        data.getProfile().setPauses(pauses);
        data.saveProfile();
        data.publishGroupStats();
        data.notifyChanged();
    }

    /** On rejection restore Firestore's local projection, including any later queued edit. */
    public void saveChoice(Choice choice, String value, Runnable rejected) {
        UserProfile edited = data.getProfile();
        UserRepository repository = data.users();
        boolean goal = choice == Choice.GOAL;
        String previous = goal ? edited.getGoal() : edited.getPlanMode();
        if (goal) {
            edited.setGoal(value);
        } else {
            edited.setPlanMode(value);
        }
        data.changed();
        repository.saveProgramChoice(edited, goal ? "goal" : "planMode", value, () ->
                repository.loadProfile(Source.CACHE, new DataCallback<UserProfile>() {
                    private void restore(UserProfile cached) {
                        if (data.getProfile() != edited || data.users() != repository) {
                            return;
                        }
                        if (goal && value.equals(edited.getGoal())) {
                            edited.setGoal(cached == null ? previous : cached.getGoal());
                        } else if (!goal && value.equals(edited.getPlanMode())) {
                            edited.setPlanMode(cached == null ? previous : cached.getPlanMode());
                        }
                        rejected.run();
                    }

                    @Override
                    public void onSuccess(UserProfile cached) {
                        restore(cached);
                    }

                    @Override
                    public void onError(Exception error) {
                        restore(null);
                    }
                }));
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
        if (profile.hasPlan()) {
            keepRevision(new ArrayList<>(profile.getPlan()));
        }
        profile.setPlan(newPlan);
        profile.setPlanRevision(profile.getPlanRevision() + 1);
        profile.setPlanMode(mode.name());
        profile.setPlanSource(source);
        profile.setPlanStartEpochDay(LocalDate.now().toEpochDay());
        profile.setNextPlanIndex(0);
        data.saveProfile();
    }

    private void keepRevision(List<DayPlan> plan) {
        UserProfile profile = data.getProfile();
        PlanRevision old = new PlanRevision();
        old.setRevision(profile.getPlanRevision());
        old.setPlan(plan);
        old.setSource(profile.getPlanSource());
        old.setMode(profile.getPlanMode());
        old.setStartEpochDay(profile.getPlanStartEpochDay());
        old.setReplacedAtMillis(System.currentTimeMillis());
        data.users().savePlanRevision(old);
    }

    /** The plan as it is now, for {@link #saveEdit}. */
    public List<DayPlan> copy() {
        return PlanRevision.copyOf(data.getProfile().getPlan());
    }

    /**
     * Saves a change inside the days of the plan. The plan becomes the user's own, and the one
     * from before the change stays in the history. The place in the cycle does not move.
     * @param before the plan before this change, from {@link #copy}
     */
    public void saveEdit(List<DayPlan> before) {
        UserProfile profile = data.getProfile();
        long today = LocalDate.now().toEpochDay();
        if (!PlanRevision.continuesEdit(profile, today)) {
            keepRevision(before);
            int revision = profile.getPlanRevision();
            profile.setPlanRevision(revision + 1);
            profile.setPlanSource(PlanRevision.SOURCE_EDITED);
            profile.setPlanStartEpochDay(today);
            Workout active = data.activeWorkout();
            if (active != null && active.getPlanIndex() >= 0 && active.getPlanRevision() == revision) {
                // The running workout still belongs to its day: an edit moves no days.
                active.setPlanRevision(revision + 1);
                data.saveWorkout(active);
            }
        }
        ProfileRules.planEdited(profile);
        data.saveProfile();
    }

    /** What adding or taking away sets for one muscle would do. Nothing is changed or saved. */
    public PlanChange propose(MuscleGroup muscle, int sets) {
        return new PlanChange(data.getProfile(), copy(), copy(), muscle, sets);
    }

    /**
     * The user accepted a change. It is saved like an edit by hand.
     *
     * @return false when it cannot be done any more: the plan was changed or locked since it was shown
     */
    public boolean accept(PlanChange change) {
        return change.refusal == PlanChange.Refusal.NONE && swap(change.before(), change.after());
    }

    /** Takes an accepted change back, unless the plan was changed again after it. */
    public boolean undo(PlanChange change) {
        return swap(change.after(), change.before());
    }

    private boolean swap(List<DayPlan> from, List<DayPlan> to) {
        UserProfile profile = data.getProfile();
        Gson gson = new Gson();
        if (profile.planLocked() || !gson.toJson(from).equals(gson.toJson(profile.getPlan()))) {
            return false;
        }
        profile.setPlan(PlanRevision.copyOf(to));
        saveEdit(from);
        data.notifyChanged();
        return true;
    }

    /** Undoes the removal of one exercise. The plan may be a newer object by now, so the day is looked up again. */
    public void putBack(int day, int line, PlannedExercise removed) {
        List<DayPlan> plan = data.getProfile().getPlan();
        if (day < 0 || day >= plan.size()) {
            return;
        }
        List<DayPlan> before = copy();
        List<PlannedExercise> lines = plan.get(day).getExercises();
        lines.add(Math.min(line, lines.size()), removed);
        saveEdit(before);
        data.notifyChanged();
    }

    /** Undoes a replacement. False when the line has another exercise by now, and then nothing changes. */
    public boolean swapBack(int day, int line, String replacementId, PlannedExercise original) {
        List<DayPlan> plan = data.getProfile().getPlan();
        List<PlannedExercise> lines = day < 0 || day >= plan.size() ? new ArrayList<>() : plan.get(day).getExercises();
        if (line < 0 || line >= lines.size() || !lines.get(line).getExerciseId().equals(replacementId)) {
            return false;
        }
        List<DayPlan> before = copy();
        lines.set(line, original);
        saveEdit(before);
        data.notifyChanged();
        return true;
    }

    /** Makes an older plan the current one. It gets a new number, and the plan of now joins the history. */
    public void restore(PlanRevision old) {
        UserProfile.PlanMode mode;
        try {
            mode = UserProfile.PlanMode.valueOf(old.getMode());
        } catch (RuntimeException unknown) {
            mode = UserProfile.PlanMode.CUSTOM_ADVISED;
        }
        apply(PlanRevision.copyOf(old.getPlan()), mode, PlanRevision.SOURCE_RESTORED);
    }

    public void loadRevisions(DataCallback<List<PlanRevision>> callback) {
        data.users().loadPlanRevisions(callback);
    }

    /**
     * "Use as starting load": writes the load into every plan line of that exercise. The
     * existing engine already uses a planned weight when the exercise has no history yet
     * (and as the fixed load of a locked plan). Logged workouts are not touched.
     * @return how many plan lines changed
     */
    public int applyStartingLoad(String exerciseId, double kg) {
        UserProfile profile = data.getProfile();
        if (profile == null) {
            return 0;
        }
        int changed = 0;
        for (DayPlan day : profile.getPlan()) {
            for (PlannedExercise line : day.getExercises()) {
                if (exerciseId.equals(line.getExerciseId())) {
                    line.setWeight(kg);
                    changed++;
                }
            }
        }
        if (changed > 0) {
            data.saveProfile();
        }
        return changed;
    }
}
