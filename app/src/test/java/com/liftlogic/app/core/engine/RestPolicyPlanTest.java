package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

/** One rest for the whole program has to reach the exercises that carry a rest of their own. */
public class RestPolicyPlanTest {

    @Test
    public void theProgramRestReplacesTheRestOfTheLines() {
        PlannedExercise squat = new PlannedExercise("squat", 3);
        squat.setRestSeconds(180);
        PlannedExercise curl = new PlannedExercise("db_curl", 3);
        PlannedExercise bench = new PlannedExercise("bench_press", 3);
        bench.setRestSeconds(150);
        bench.setRestOverrideSeconds(200);
        UserProfile profile = new UserProfile();
        DayPlan day = new DayPlan("A", new ArrayList<>(Arrays.asList(squat, curl, bench)));
        profile.setPlan(Collections.singletonList(day));
        profile.setDefaultRestSeconds(75);

        assertEquals("the line still wins", 180, RestPolicy.seconds(squat, day, profile, 120));
        assertEquals(2, RestPolicy.linesWithOwnRest(profile.getPlan()));
        RestPolicy.useProgramRest(profile.getPlan());
        assertEquals(75, RestPolicy.seconds(squat, day, profile, 120));
        assertEquals(75, RestPolicy.seconds(curl, day, profile, 120));
        assertEquals("the number the user typed for one exercise stays", 200,
                RestPolicy.seconds(bench, day, profile, 120));
        assertEquals(0, RestPolicy.linesWithOwnRest(profile.getPlan()));
    }
}
