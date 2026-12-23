package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.MuscleRegion;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How bright every muscle is on the picture of the body. The numbers are those of the bars under the picture
 * ({@link VolumeCalculator}), so the two can not disagree.
 */
public final class MuscleMap {

    /** Five steps are as many as the eye can tell apart in one colour. */
    public enum Level { NONE, LITTLE, BELOW, ENOUGH, MUCH }

    private static final double HALF = 0.5;

    private MuscleMap() {
    }

    /** A week against its target. */
    public static Map<MuscleGroup, Level> week(Map<MuscleGroup, Double> sets, UserProfile profile) {
        Map<MuscleGroup, Level> levels = new EnumMap<>(MuscleGroup.class);
        for (MuscleGroup muscle : MuscleGroup.values()) {
            double done = sets.getOrDefault(muscle, 0.0);
            VolumeCalculator.Target target = VolumeCalculator.targetFor(muscle, profile);
            levels.put(muscle, done <= 0 ? Level.NONE
                    : done > target.max ? Level.MUCH
                    : done >= target.min ? Level.ENOUGH
                    : done >= target.min * HALF ? Level.BELOW : Level.LITTLE);
        }
        return levels;
    }

    /** A longer time has no target. Then the muscles are only compared with the one that got the most. */
    public static Map<MuscleGroup, Level> compared(Map<MuscleGroup, Double> sets) {
        double most = 0;
        for (double done : sets.values()) {
            most = Math.max(most, done);
        }
        Map<MuscleGroup, Level> levels = new EnumMap<>(MuscleGroup.class);
        for (MuscleGroup muscle : MuscleGroup.values()) {
            double share = most <= 0 ? 0 : sets.getOrDefault(muscle, 0.0) / most;
            levels.put(muscle, share <= 0 ? Level.NONE : share <= .25 ? Level.LITTLE : share <= HALF ? Level.BELOW
                    : share <= .75 ? Level.ENOUGH : Level.MUCH);
        }
        return levels;
    }

    /** Sets of every region, for the sheet of one muscle. The user's own exercises have no regions. */
    public static Map<MuscleRegion, Double> regions(List<Workout> workouts) {
        Map<MuscleRegion, Double> sets = new EnumMap<>(MuscleRegion.class);
        for (Workout workout : workouts) {
            for (SetEntry set : workout.workSets()) {
                ExerciseInfo info = ExerciseLibrary.of(set.getExerciseId());
                if (info != null) {
                    info.getPrimary().forEach(region -> sets.merge(region, 1.0, Double::sum));
                    info.getSecondary().forEach(region -> sets.merge(region, HALF, Double::sum));
                }
            }
        }
        return sets;
    }
}
