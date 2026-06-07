package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import java.util.List;

public final class RestPolicy {
    public static int seconds(PlannedExercise exercise, DayPlan day, UserProfile profile, int legacyDefault) {
        if (exercise != null && exercise.getRestOverrideSeconds() != null) {
            return Math.max(0, exercise.getRestOverrideSeconds());
        }
        if (exercise != null && exercise.getRestSeconds() > 0) {
            return exercise.getRestSeconds();
        }
        if (day != null && day.getDefaultRestSeconds() != null) {
            return Math.max(0, day.getDefaultRestSeconds());
        }
        if (profile != null && profile.getDefaultRestSeconds() != null) {
            return Math.max(0, profile.getDefaultRestSeconds());
        }
        return Math.max(0, legacyDefault);
    }

    /** How many lines carry a rest written by the generator or an import, so the program rest does not reach them. */
    public static int linesWithOwnRest(List<DayPlan> plan) {
        int lines = 0;
        for (DayPlan day : plan) {
            for (PlannedExercise line : day.getExercises()) {
                lines += line.getRestSeconds() > 0 ? 1 : 0;
            }
        }
        return lines;
    }

    /** Takes that rest away. A rest the user set for one exercise is an override and stays. */
    public static void useProgramRest(List<DayPlan> plan) {
        for (DayPlan day : plan) {
            for (PlannedExercise line : day.getExercises()) {
                line.setRestSeconds(0);
            }
        }
    }
}
