package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The strength in the exercises of one muscle, all together. The app can not measure a muscle, so this is the
 * closest honest number, and no text may call it growth of the muscle.
 */
public final class MuscleStrength {
    private static final int WEEK = 7;

    public final StrengthTrend trend;
    private final List<LiftTimeline> lines;

    private MuscleStrength(StrengthTrend trend, List<LiftTimeline> lines) {
        this.trend = trend;
        this.lines = lines;
    }

    public static MuscleStrength of(MuscleGroup muscle, List<Workout> finished, StrengthContext context) {
        Set<String> ids = new LinkedHashSet<>();
        for (Workout workout : finished) {
            ids.addAll(workout.exerciseIds());
        }
        List<LiftTimeline> lines = new ArrayList<>();
        double growth = 0;
        double doubt = 0;
        int judged = 0;
        for (String id : ids) {
            Exercise exercise = ExerciseCatalog.byId(id);
            if (exercise == null || !exercise.isWeighted() || exercise.getPrimary() != muscle) {
                continue;
            }
            LiftTimeline line = LiftTimeline.of(exercise, finished, context);
            lines.add(line);
            if (StrengthTrend.of(line) != StrengthTrend.NOT_ENOUGH_DATA) {
                growth += line.last().state.weeklyGrowth();
                doubt += line.last().state.growthDoubt();
                judged++;
            }
        }
        return new MuscleStrength(judged == 0 ? StrengthTrend.NOT_ENOUGH_DATA : StrengthTrend.judge(growth / judged,
                doubt / judged, change(lines, StrengthConfig.STANDSTILL_DAYS)), lines);
    }

    /**
     * How much the estimates changed in the last weeks, the average of the exercises: 0.03 is 3 percent.
     *
     * @return null when no exercise was trained both before and during this time
     */
    public Double change(int weeks) {
        return change(lines, weeks * WEEK);
    }

    private static Double change(List<LiftTimeline> lines, int days) {
        double sum = 0;
        int count = 0;
        for (LiftTimeline line : lines) {
            Double change = line.isEmpty() ? null : line.change(days);
            sum += change == null ? 0 : change;
            count += change == null ? 0 : 1;
        }
        return count == 0 ? null : sum / count;
    }
}
