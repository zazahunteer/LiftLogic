package com.liftlogic.app.ui.views;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.engine.MuscleMap;
import com.liftlogic.app.core.engine.VolumeCalculator;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.MuscleRegion;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** The picture of the body: every muscle is on it, and a finger finds the muscle it points at. */
public class BodyMapTest {
    /** 17dp beside a shape, on a figure of 290dp. */
    private static final float REACH = 17 * BodyShapes.HEIGHT / 290;
    private final BodyTouch touch = new BodyTouch();

    private static Map<MuscleRegion, String[]> shapes(boolean isFront) {
        return isFront ? BodyShapes.FRONT : BodyShapes.BACK;
    }

    @Test
    public void everyRegionIsDrawnWhereItsViewSays() {
        for (MuscleRegion region : MuscleRegion.values()) {
            assertEquals(region.name(), region.getView() != MuscleRegion.View.BACK, BodyShapes.FRONT.containsKey(region));
            assertEquals(region.name(), region.getView() != MuscleRegion.View.FRONT, BodyShapes.BACK.containsKey(region));
        }
    }

    @Test
    public void theMiddleOfEveryShapeBelongsToItsMuscle() {
        for (boolean isFront : new boolean[]{true, false}) {
            for (Map.Entry<MuscleRegion, String[]> region : shapes(isFront).entrySet()) {
                for (String shape : region.getValue()) {
                    float[] middle = middle(BodyTouch.outline(shape));
                    assertEquals(shape, region.getKey(), touch.at(isFront, middle[0], middle[1], REACH));
                    assertEquals("a touch without any reach", region.getKey(),
                            touch.at(isFront, middle[0], middle[1], 0.01f));
                }
            }
        }
    }

    /** The middle of the widest line inside the shape at half of its height: it is inside a bent shape too. */
    private static float[] middle(float[] outline) {
        float top = Float.MAX_VALUE;
        float bottom = -Float.MAX_VALUE;
        for (int i = 1; i < outline.length; i += 2) {
            top = Math.min(top, outline[i]);
            bottom = Math.max(bottom, outline[i]);
        }
        float y = (top + bottom) / 2 + 0.013f;
        float left = Float.MAX_VALUE;
        float right = -Float.MAX_VALUE;
        for (int i = 0, j = outline.length - 2; i < outline.length; j = i, i += 2) {
            if (outline[i + 1] > y != outline[j + 1] > y) {
                float x = outline[i] + (outline[j] - outline[i]) * (y - outline[i + 1]) / (outline[j + 1] - outline[i + 1]);
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
        }
        return new float[]{(left + right) / 2, y};
    }

    @Test
    public void smallMusclesHaveRoomForAFinger() {
        for (boolean isFront : new boolean[]{true, false}) {
            for (MuscleRegion region : new MuscleRegion[]{MuscleRegion.FOREARMS, MuscleRegion.CALVES}) {
                if (shapes(isFront).containsKey(region)) {
                    float[] box = touch.bounds(isFront, region);
                    float y = (box[1] + box[3]) / 2;
                    assertEquals(region, touch.at(isFront, box[2] + REACH / 2, y, REACH));
                }
            }
        }
        assertNull("far away from the body", touch.at(true, 76 + 40, 10, REACH));
        assertNull("the head", touch.at(true, 0, 20, REACH));
    }

    @Test
    public void aPointBetweenTwoMusclesGoesToTheNearerOne() {
        MuscleRegion last = null;
        Set<MuscleRegion> seen = new HashSet<>();
        for (float y = 60; y < 360; y += 0.5f) {
            MuscleRegion now = touch.at(false, 12, y, REACH);
            assertNotNull("no hole in the back at " + y, now);
            assertTrue("a muscle comes once from top to bottom", now == last || seen.add(now));
            last = now;
        }
    }

    @Test
    public void thePictureAndTheBarsGiveOneStatus() {
        UserProfile profile = new UserProfile();
        profile.getPriorityMuscles().add(MuscleGroup.BACK.name());
        for (double done = 0; done < 30; done += 0.5) {
            Map<MuscleGroup, Double> sets = new EnumMap<>(MuscleGroup.class);
            for (MuscleGroup muscle : MuscleGroup.values()) {
                sets.put(muscle, done);
            }
            Map<MuscleGroup, MuscleMap.Level> levels = MuscleMap.week(sets, profile);
            for (MuscleGroup muscle : MuscleGroup.values()) {
                VolumeCalculator.Status bar = VolumeCalculator.status(done, VolumeCalculator.targetFor(muscle, profile));
                MuscleMap.Level level = levels.get(muscle);
                boolean below = level == MuscleMap.Level.NONE || level == MuscleMap.Level.LITTLE
                        || level == MuscleMap.Level.BELOW;
                assertEquals(muscle + " " + done, bar, below ? VolumeCalculator.Status.BELOW
                        : level == MuscleMap.Level.MUCH ? VolumeCalculator.Status.ABOVE : VolumeCalculator.Status.IN_RANGE);
            }
        }
    }
}
