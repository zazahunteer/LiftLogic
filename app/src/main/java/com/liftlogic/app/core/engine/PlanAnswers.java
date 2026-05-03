package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/** The answers of the user a plan is built from. */
public final class PlanAnswers {
    private PlanAnswers() {
    }

    /** A new profile with only these answers, to try a change without saving it. */
    public static UserProfile copyOf(UserProfile profile) {
        UserProfile copy = new UserProfile();
        copy.setTrainingDays(new ArrayList<>(profile.getTrainingDays()));
        copy.setPriorityMuscles(new ArrayList<>(profile.getPriorityMuscles()));
        copy.setExcludedExercises(new ArrayList<>(profile.getExcludedExercises()));
        copy.setExtraSets(new HashMap<>(profile.getExtraSets()));
        copy.setExercisesPerSession(profile.getExercisesPerSession());
        copy.setSessionMinutes(profile.getSessionMinutes());
        copy.setGoal(profile.getGoal());
        copy.setExperience(profile.getExperience());
        copy.setLiftGoals(profile.getLiftGoals() == null ? new HashMap<>() : new HashMap<>(profile.getLiftGoals()));
        copy.setDefaultRestSeconds(profile.getDefaultRestSeconds());
        return copy;
    }

    /** Whether both would give the same plan. The order of the days and muscles does not matter. */
    public static boolean same(UserProfile first, UserProfile second) {
        return new HashSet<>(first.getTrainingDays()).equals(new HashSet<>(second.getTrainingDays()))
                && new HashSet<>(first.getPriorityMuscles()).equals(new HashSet<>(second.getPriorityMuscles()))
                && first.getExercisesPerSession() == second.getExercisesPerSession()
                && first.getSessionMinutes() == second.getSessionMinutes()
                && first.goalValue() == second.goalValue()
                && first.experienceValue() == second.experienceValue();
    }

    /** Gives the answers of the settings screen to the profile. Everything else in it stays. */
    public static void write(UserProfile answers, UserProfile profile) {
        profile.setTrainingDays(new ArrayList<>(answers.getTrainingDays()));
        profile.setPriorityMuscles(new ArrayList<>(answers.getPriorityMuscles()));
        profile.setExercisesPerSession(answers.getExercisesPerSession());
        profile.setSessionMinutes(answers.getSessionMinutes());
        profile.setGoal(answers.getGoal());
        profile.setExperience(answers.getExperience());
    }

    /**
     * The profile as it would be with these answers, to show the plan that would come out. The lists that are
     * kept elsewhere, like the exercises never to suggest, are taken as they are now.
     */
    public static UserProfile tryOut(UserProfile answers, UserProfile profile) {
        UserProfile result = copyOf(profile);
        write(answers, result);
        return result;
    }

    /** The number of exercises follows the time until the user chooses another one. */
    public static void setMinutes(UserProfile answers, int minutes) {
        if (answers.getExercisesPerSession() == SessionTime.exercisesFor(answers.getSessionMinutes())) {
            answers.setExercisesPerSession(SessionTime.exercisesFor(minutes));
        }
        answers.setSessionMinutes(minutes);
    }
}
