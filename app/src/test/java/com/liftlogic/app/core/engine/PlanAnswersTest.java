package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;

public class PlanAnswersTest {
    private static UserProfile profile() {
        UserProfile profile = new UserProfile();
        profile.setTrainingDays(new ArrayList<>(Arrays.asList(1, 3, 5)));
        profile.setPriorityMuscles(new ArrayList<>(Arrays.asList("CHEST", "BACK")));
        profile.setSessionMinutes(60);
        profile.setExercisesPerSession(SessionTime.exercisesFor(60));
        profile.setGoal(UserProfile.Goal.STRENGTH.name());
        return profile;
    }

    @Test
    public void aCopyHasTheSameAnswers() {
        assertTrue(PlanAnswers.same(profile(), PlanAnswers.copyOf(profile())));
    }

    @Test
    public void theOrderOfDaysAndMusclesDoesNotMatter() {
        UserProfile other = profile();
        other.setTrainingDays(new ArrayList<>(Arrays.asList(5, 1, 3)));
        other.setPriorityMuscles(new ArrayList<>(Arrays.asList("BACK", "CHEST")));
        assertTrue(PlanAnswers.same(profile(), other));
    }

    @Test
    public void everyAnswerCounts() {
        UserProfile days = profile();
        days.setTrainingDays(new ArrayList<>(Arrays.asList(1, 3)));
        UserProfile goal = profile();
        goal.setGoal(UserProfile.Goal.values()[1].name().equals(profile().getGoal())
                ? UserProfile.Goal.values()[0].name() : UserProfile.Goal.values()[1].name());
        UserProfile time = profile();
        time.setSessionMinutes(75);
        UserProfile exercises = profile();
        exercises.setExercisesPerSession(3);
        UserProfile muscles = profile();
        muscles.setPriorityMuscles(new ArrayList<>());
        UserProfile experience = profile();
        experience.setExperience(UserProfile.Experience.ADVANCED.name());
        for (UserProfile changed : Arrays.asList(days, goal, time, exercises, muscles, experience)) {
            assertFalse(PlanAnswers.same(profile(), changed));
        }
    }

    /** The lists are changed on their own screens while the answers wait on the settings screen. */
    @Test
    public void aTryOutUsesTheListsAsTheyAreNow() {
        UserProfile profile = profile();
        UserProfile answers = PlanAnswers.copyOf(profile);
        answers.setSessionMinutes(75);
        profile.setExcludedExercises(new ArrayList<>(Arrays.asList("bench_press")));
        profile.getLiftGoals().put("dip", UserProfile.Goal.STRENGTH.name());
        UserProfile tried = PlanAnswers.tryOut(answers, profile);
        assertEquals(75, tried.getSessionMinutes());
        assertEquals(profile.getExcludedExercises(), tried.getExcludedExercises());
        assertEquals(profile.getLiftGoals(), tried.getLiftGoals());
        assertEquals(60, profile.getSessionMinutes());
    }

    @Test
    public void writingKeepsTheRestOfTheProfile() {
        UserProfile answers = PlanAnswers.copyOf(profile());
        answers.setSessionMinutes(90);
        UserProfile profile = profile();
        profile.setName("Tester");
        profile.setExcludedExercises(new ArrayList<>(Arrays.asList("dip")));
        answers.setExcludedExercises(new ArrayList<>());
        PlanAnswers.write(answers, profile);
        assertTrue(PlanAnswers.same(answers, profile));
        assertEquals("Tester", profile.getName());
        assertEquals("the list is changed on its own screen", 1, profile.getExcludedExercises().size());
    }

    @Test
    public void exercisesFollowTheTimeUntilTheUserChoosesAnotherNumber() {
        UserProfile answers = profile();
        PlanAnswers.setMinutes(answers, 90);
        assertEquals(SessionTime.exercisesFor(90), answers.getExercisesPerSession());
        answers.setExercisesPerSession(3);
        PlanAnswers.setMinutes(answers, 45);
        assertEquals(3, answers.getExercisesPerSession());
        assertEquals(45, answers.getSessionMinutes());
    }
}
