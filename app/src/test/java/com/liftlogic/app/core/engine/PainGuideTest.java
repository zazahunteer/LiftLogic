package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.BodyArea;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class PainGuideTest {

    private static boolean loads(String id, BodyArea area) {
        return PainGuide.loads(ExerciseCatalog.byId(id), area);
    }

    @Test
    public void theObviousExercisesAreMarked() {
        assertTrue(loads("squat", BodyArea.KNEE));
        assertTrue(loads("leg_extension", BodyArea.KNEE));
        assertTrue(loads("walking_lunge", BodyArea.KNEE));
        assertTrue(loads("deadlift", BodyArea.LOWER_BACK));
        assertTrue(loads("barbell_row", BodyArea.LOWER_BACK));
        assertTrue(loads("bench_press", BodyArea.SHOULDER));
        assertTrue(loads("overhead_press", BodyArea.SHOULDER));
        assertTrue(loads("pull_up", BodyArea.ELBOW));
        assertTrue(loads("skull_crusher", BodyArea.ELBOW));
        assertTrue(loads("push_up", BodyArea.WRIST));
        assertTrue(loads("hip_thrust", BodyArea.HIP));
        assertTrue(loads("calf_raise", BodyArea.ANKLE));
        assertTrue(loads("overhead_press", BodyArea.NECK));
    }

    @Test
    public void workFarFromThePainIsNotMarked() {
        assertFalse(loads("bench_press", BodyArea.KNEE));
        assertFalse(loads("db_curl", BodyArea.HIP));
        assertFalse(loads("leg_extension", BodyArea.SHOULDER));
        assertFalse(loads("machine_chest_press", BodyArea.LOWER_BACK));
        assertFalse(loads("squat", BodyArea.ELBOW));
    }

    @Test
    public void everyPlaceLeavesSomethingToTrain() {
        for (BodyArea area : BodyArea.values()) {
            int free = 0;
            int marked = 0;
            for (Exercise exercise : ExerciseCatalog.all()) {
                if (PainGuide.loads(exercise, area)) {
                    marked++;
                } else {
                    free++;
                }
            }
            assertTrue(area + " marks nothing", marked > 0);
            assertTrue(area + " leaves only " + free, free >= 10);
        }
    }

    @Test
    public void onlyThePainfulPlacesAreNamed() {
        assertEquals(Collections.singletonList(BodyArea.KNEE), PainGuide.loaded(ExerciseCatalog.byId("squat"),
                Arrays.asList(BodyArea.ELBOW, BodyArea.KNEE)));
    }

    @Test
    public void unknownNamesFromANewerVersionAreLeftOut() {
        assertEquals(Collections.singletonList(BodyArea.KNEE), BodyArea.fromNames(Arrays.asList("KNEE", "TAIL")));
        assertTrue(BodyArea.fromNames(null).isEmpty());
    }
}
