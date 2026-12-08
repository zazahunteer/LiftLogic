package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.PlateStack;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 400 made-up people train for 24 weeks with the new calculation. It checks that the weights fit a person,
 * not that a person gets stronger: how fast they grow is given from outside.
 */
public class StrengthSimulationTest {

    static PlannedExercise line(int low, int high, int sets) {
        PlannedExercise line = new PlannedExercise("bench_press", sets);
        line.setRepsMin(low);
        line.setRepsMax(high);
        line.setRir(2);
        return line;
    }

    static Gym gym(double smallestPlate) {
        Gym gym = Gym.conventional(null, false);
        List<PlateStack> plates = new ArrayList<>();
        for (PlateStack plate : gym.getPlates()) {
            if (plate.getWeight() >= smallestPlate) {
                plates.add(plate);
            }
        }
        gym.setPlates(plates);
        return gym;
    }

    private static PeopleSimulation people(PeopleSimulation.Coach coach, double plate) {
        return new PeopleSimulation(coach, gym(plate), Arrays.asList(line(3, 5, 3), line(6, 10, 4)), 0, 3);
    }

    @Test
    public void theWeightsFitPeopleWhoGrowAtAnySpeed() {
        for (double plate : new double[]{1.25, 2.5}) {
            for (double growth : new double[]{0.002, 0.005, 0.015}) {
                StrengthCoach coach = new StrengthCoach();
                coach.experience = growth > 0.01 ? UserProfile.Experience.BEGINNER : UserProfile.Experience.INTERMEDIATE;
                PeopleSimulation.Result result = people(coach, plate).run(growth);
                String text = String.format(Locale.US, "step %.1f, growth %.1f%%: %s, top %.1f -> %.1f, standing %.1f%%"
                                + " growing %.1f%% of %d", plate * 2, growth * 100, result, result.firstTop,
                        result.lastTop, 100.0 * coach.standing / coach.judged, 100.0 * coach.growing / coach.judged,
                        coach.judged);
                System.out.println(text);
                assertTrue(text, result.failedShare() < 0.06);
                assertTrue(text, result.averageReserve() >= 2 && result.averageReserve() <= 3.6);
            }
        }
    }

    @Test
    public void itWorksWithoutAWatchAndWithoutAnswers() {
        for (boolean answers : new boolean[]{true, false}) {
            StrengthCoach coach = new StrengthCoach();
            coach.watch = false;
            PeopleSimulation people = people(coach, 1.25);
            people.answers = answers;
            PeopleSimulation.Result result = people.run(0.005);
            System.out.println("no watch, answers " + answers + ": " + result);
            assertTrue(result.toString(), result.failedShare() < 0.08);
        }
    }

    @Test
    public void whoGrowsSlowlyIsNotCalledStandingStill() {
        for (double growth : new double[]{-0.004, -0.002, 0, 0.001, 0.0035}) {
            StrengthCoach coach = new StrengthCoach();
            coach.experience = UserProfile.Experience.INTERMEDIATE;
            PeopleSimulation.Result result = people(coach, 1.25).run(growth);
            double told = coach.peopleStanding / 400.0;
            assertTrue("growth " + growth + " told " + told, growth >= 0.0035 ? told < 0.06 : growth >= 0.001
                    ? told < 0.3 : growth <= -0.002 ? told > 0.85 : told > 0.4);
            System.out.printf(Locale.US, "growth %.2f%%: people told once %d, standing %.1f%%, growing %.1f%%, %s%n",
                    growth * 100, coach.peopleStanding,
                    100.0 * coach.standing / coach.judged, 100.0 * coach.growing / coach.judged, result);
        }
    }
}
