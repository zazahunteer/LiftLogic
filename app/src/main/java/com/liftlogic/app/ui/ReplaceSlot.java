package com.liftlogic.app.ui;

import android.app.Activity;
import android.content.Intent;

import com.google.gson.Gson;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.SlotReplacement;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The place of one exercise that gets another one: in the workout that is going on, or in a day of the plan. */
final class ReplaceSlot {
    private final Gson json = new Gson();
    private final ReplaceExerciseActivity screen;
    private final Exercise current;
    private final boolean forPlan;
    private final int dayIndex;
    private final int lineIndex;

    ReplaceSlot(ReplaceExerciseActivity screen, Exercise current, boolean forPlan, int dayIndex, int lineIndex) {
        this.screen = screen;
        this.current = current;
        this.forPlan = forPlan;
        this.dayIndex = dayIndex;
        this.lineIndex = lineIndex;
    }

    /** Where it is, for the heading, or null. */
    String describe() {
        if (!forPlan) {
            Workout workout = AppData.get().activeWorkout();
            if (workout == null) {
                return null;
            }
            int position = workout.getExerciseOrder().indexOf(current.getId());
            return screen.getString(R.string.gx_slot_workout, position + 1, workout.getExerciseOrder().size());
        }
        List<DayPlan> plan = AppData.get().getProfile().getPlan();
        if (dayIndex < 0 || dayIndex >= plan.size()) {
            return null;
        }
        DayPlan day = plan.get(dayIndex);
        return screen.getString(R.string.gx_slot_plan, Formats.dayName(screen, dayIndex, day.getTitle()),
                lineIndex + 1, day.getExercises().size());
    }

    /** Ids that can't be chosen: excluded exercises and those already in the slot's day or session. */
    Set<String> blocked() {
        UserProfile profile = AppData.get().getProfile();
        Set<String> blocked = new HashSet<>(profile.getExcludedExercises());
        if (!forPlan) {
            Workout workout = AppData.get().activeWorkout();
            if (workout != null) {
                blocked.addAll(workout.getExerciseOrder());
            }
        } else if (dayIndex >= 0 && dayIndex < profile.getPlan().size()) {
            for (PlannedExercise line : profile.getPlan().get(dayIndex).getExercises()) {
                blocked.add(line.getExerciseId());
            }
        }
        blocked.remove(current.getId());
        return blocked;
    }

    Exercise current() {
        return current;
    }

    boolean isForPlan() {
        return forPlan;
    }

    /** Whether the workout comes from the plan of now, so the plan can be changed along with it. */
    boolean isInPlan() {
        return planLineOfActive() != null;
    }

    /** The plan line of the exercise in the active workout's day, or null when the workout is not from the current plan. */
    private int[] planLineOfActive() {
        Workout workout = AppData.get().activeWorkout();
        UserProfile profile = AppData.get().getProfile();
        if (workout == null || workout.getPlanIndex() < 0 || workout.getPlanIndex() >= profile.getPlan().size()
                || workout.getPlanRevision() != profile.getPlanRevision()) {
            return null;
        }
        List<PlannedExercise> lines = profile.getPlan().get(workout.getPlanIndex()).getExercises();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).getExerciseId().equals(current.getId())) {
                return new int[]{workout.getPlanIndex(), i};
            }
        }
        return null;
    }

    String planDayName() {
        int[] line = planLineOfActive();
        return line == null ? "" : Formats.dayName(screen, line[0],
                AppData.get().getProfile().getPlan().get(line[0]).getTitle());
    }

    /** @return null when it is done, or the reason why not: the plan may have changed meanwhile */
    String replaceInPlan(Exercise candidate) {
        AppData data = AppData.get();
        List<DayPlan> plan = data.getProfile().getPlan();
        List<PlannedExercise> lines = dayIndex < 0 || dayIndex >= plan.size() ? new ArrayList<>()
                : plan.get(dayIndex).getExercises();
        if (lineIndex < 0 || lineIndex >= lines.size() || !current.getId().equals(lines.get(lineIndex).getExerciseId())) {
            return screen.getString(R.string.gx_slot_changed);
        }
        List<DayPlan> before = data.plans().copy();
        if (!SlotReplacement.inPlan(plan.get(dayIndex), lineIndex, candidate).changed()) {
            return screen.getString(R.string.gx_already_in_day, ExerciseWords.name(screen, candidate));
        }
        data.plans().saveEdit(before);
        PlannedExercise original = before.get(dayIndex).getExercises().get(lineIndex);
        screen.setResult(Activity.RESULT_OK, new Intent()
                .putExtra(ReplaceExerciseActivity.EXTRA_LINE, lineIndex)
                .putExtra(ReplaceExerciseActivity.RESULT_NEW, candidate.getId())
                .putExtra(ReplaceExerciseActivity.RESULT_ORIGINAL, json.toJson(original)));
        return null;
    }

    /** @return null when it is done, or the reason why not */
    String replaceInWorkout(Exercise candidate, boolean planToo) {
        AppData data = AppData.get();
        Workout workout = data.activeWorkout();
        if (workout == null || !workout.getExerciseOrder().contains(current.getId())) {
            return screen.getString(R.string.gx_slot_changed);
        }
        PlannedExercise original = workout.getPrescriptions().get(current.getId());
        String originalJson = original == null ? null : json.toJson(original);
        int[] line = planToo ? planLineOfActive() : null;
        SlotReplacement.Result result = SessionSetup.replacements(workout).apply(workout, current, candidate);
        if (!result.changed()) {
            return screen.getString(result.outcome == SlotReplacement.Outcome.ALREADY_PRESENT
                    ? R.string.gx_already_in_session : R.string.gx_slot_changed, ExerciseWords.name(screen, candidate));
        }
        data.saveWorkout(workout);
        screen.setResult(Activity.RESULT_OK, new Intent()
                .putExtra(ReplaceExerciseActivity.RESULT_NEW, candidate.getId())
                .putExtra(ReplaceExerciseActivity.RESULT_OLD, current.getId())
                .putExtra(ReplaceExerciseActivity.RESULT_ORIGINAL, originalJson)
                .putExtra(ReplaceExerciseActivity.RESULT_PROGRAM, planToo(line, candidate)));
        return null;
    }

    private boolean planToo(int[] line, Exercise candidate) {
        if (line == null) {
            return false;
        }
        List<DayPlan> before = AppData.get().plans().copy();
        DayPlan day = AppData.get().getProfile().getPlan().get(line[0]);
        boolean changed = SlotReplacement.inPlan(day, line[1], candidate).changed();
        if (changed) {
            AppData.get().plans().saveEdit(before);
        }
        return changed;
    }
}
