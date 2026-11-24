package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A summary of the last seven days. The coach screen shows it,
 * and its text is what the AI coach gets to read.
 */
public class WeeklyStats {

    private static final int WEEK_DAYS = 7;
    private static final int STUCK_LOOKBACK_DAYS = 60;

    private final int workouts;
    private final int sets;
    private final double volume;
    private final Map<MuscleGroup, Double> muscleSets;
    private final List<MuscleGroup> below = new ArrayList<>();
    private final List<MuscleGroup> above = new ArrayList<>();
    private final List<Exercise> stuckExercises = new ArrayList<>();

    private WeeklyStats(int workouts, int sets, double volume, Map<MuscleGroup, Double> muscleSets) {
        this.workouts = workouts;
        this.sets = sets;
        this.volume = volume;
        this.muscleSets = muscleSets;
    }

    /**
     * @param all           all known workouts in any order; only the finished ones count
     * @param todayEpochDay the last day of the week to summarise
     */
    public static WeeklyStats build(List<Workout> all, UserProfile profile, long todayEpochDay) {
        List<Workout> history = finished(all);
        long from = todayEpochDay - WEEK_DAYS + 1;
        int workouts = 0;
        int sets = 0;
        double volume = 0;
        List<String> recentIds = new ArrayList<>();

        for (Workout workout : history) {
            boolean inWeek = workout.getEpochDay() >= from && workout.getEpochDay() <= todayEpochDay;
            if (inWeek && !workout.workSets().isEmpty()) {
                workouts++;
                sets += workout.workSets().size();
                volume += workout.volume();
            }
            if (workout.getEpochDay() >= todayEpochDay - STUCK_LOOKBACK_DAYS) {
                for (String id : workout.exerciseIds()) {
                    if (!recentIds.contains(id)) {
                        recentIds.add(id);
                    }
                }
            }
        }

        WeeklyStats stats = new WeeklyStats(workouts, sets, volume,
                VolumeCalculator.setsPerMuscle(history, from, todayEpochDay));

        for (MuscleGroup muscle : MuscleGroup.values()) {
            VolumeCalculator.Status status = VolumeCalculator.status(
                    stats.muscleSets.get(muscle), VolumeCalculator.targetFor(muscle, profile));
            if (status == VolumeCalculator.Status.BELOW) {
                stats.below.add(muscle);
            } else if (status == VolumeCalculator.Status.ABOVE) {
                stats.above.add(muscle);
            }
        }

        ProgressionEngine engine = new ProgressionEngine();
        for (String id : recentIds) {
            Exercise exercise = ExerciseCatalog.byId(id);
            if (exercise != null && exercise.isWeighted()
                    && engine.isStuck(exercise, history)) {
                stats.stuckExercises.add(exercise);
            }
        }
        return stats;
    }

    /** A running workout is not a result yet: it can still change or be deleted. */
    private static List<Workout> finished(List<Workout> history) {
        List<Workout> result = new ArrayList<>();
        for (Workout workout : history) {
            if (workout.isFinished()) {
                result.add(workout);
            }
        }
        return result;
    }

    /**
     * Days since the muscle was last the main muscle of a set.
     *
     * @return the number of days, or -1 when it was never trained
     */
    public static int daysSinceTrained(MuscleGroup muscle, List<Workout> history, long todayEpochDay) {
        long lastDay = -1;
        for (Workout workout : finished(history)) {
            for (SetEntry set : workout.workSets()) {
                Exercise exercise = ExerciseCatalog.byId(set.getExerciseId());
                if (exercise != null && exercise.getPrimary() == muscle) {
                    lastDay = Math.max(lastDay, workout.getEpochDay());
                }
            }
        }
        return lastDay < 0 ? -1 : (int) (todayEpochDay - lastDay);
    }

    /** The summary as plain text lines, for the AI coach. */
    public String toText(UserProfile profile) {
        StringBuilder text = new StringBuilder();
        text.append("Workouts in the last 7 days: ").append(workouts).append('\n');
        text.append("Total sets: ").append(sets)
                .append(", total volume: ").append(Math.round(volume)).append(" kg\n");
        text.append("Weekly sets per muscle (target range):\n");
        for (MuscleGroup muscle : MuscleGroup.values()) {
            VolumeCalculator.Target target = VolumeCalculator.targetFor(muscle, profile);
            text.append(String.format(Locale.US, "- %s (%s): %.1f sets, target %d to %d%s\n",
                    muscle.getLabel(), muscle.name(), muscleSets.get(muscle), target.min, target.max,
                    profile.isPriority(muscle) ? ", priority muscle" : ""));
        }
        text.append("Exercises with no progress: ")
                .append(stuckExercises.isEmpty() ? "none" : join(stuckExercises)).append('\n');
        return text.toString();
    }

    private static String join(List<Exercise> items) {
        StringBuilder text = new StringBuilder();
        for (Exercise item : items) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(item.getName());
        }
        return text.toString();
    }

    public int getWorkouts() {
        return workouts;
    }

    public int getSets() {
        return sets;
    }

    public double getVolume() {
        return volume;
    }

    public Map<MuscleGroup, Double> getMuscleSets() {
        return muscleSets;
    }

    /** Muscles that got fewer sets than their target range. */
    public List<MuscleGroup> getBelow() {
        return below;
    }

    public List<Exercise> getStuckExercises() {
        return stuckExercises;
    }
}
