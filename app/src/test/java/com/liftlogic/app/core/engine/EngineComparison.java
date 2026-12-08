package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.strength.LiftTimeline;
import com.liftlogic.app.core.strength.StrengthContext;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The old and the new calculation over a real history, day by day. Each of them sees only the workouts before
 * that day, so the table shows what the app would have asked.
 */
final class EngineComparison {
    private final Exercise exercise;
    private final Gym gym;
    private final ZoneId zone;
    private final UserProfile.Experience experience;

    EngineComparison(Exercise exercise, Gym gym, ZoneId zone, UserProfile.Experience experience) {
        this.exercise = exercise;
        this.gym = gym;
        this.zone = zone;
        this.experience = experience;
    }

    /** One line a workout: the date, what the old one asked, what the new one asks, what was done, the estimate. */
    List<String> rows(List<Workout> history) {
        List<Workout> before = new ArrayList<>();
        List<String> rows = new ArrayList<>();
        for (Workout workout : ExerciseHistory.sessions(exercise, history)) {
            long day = ProgressData.day(workout, zone);
            StrengthContext context = StrengthContext.of(day, zone, experience);
            PlannedExercise line = lineOf(workout);
            Prescription old = new ProgressionEngine().prescribe(exercise, line, false, before, gym, null);
            Prescription now = new ProgressionEngine(context).prescribe(exercise, line, false, before, gym, null);
            before.add(workout);
            LiftTimeline after = LiftTimeline.of(exercise, before, context);
            String estimate = after.isEmpty() ? "-" : String.format(Locale.US, "%.0f +-%.0f", after.today().max(),
                    after.today().max() * after.today().uncertainty());
            rows.add(String.format(Locale.US, "%s | %d-%d | %s | %s | %s | %s", LocalDate.ofEpochDay(day),
                    line.getRepsMin(), line.getRepsMax(), text(old), text(now), done(workout), estimate));
        }
        return rows;
    }

    /** The rep range that was asked for that day, or a range around the reps that were done. */
    private PlannedExercise lineOf(Workout workout) {
        PlannedExercise saved = workout.getPrescriptions().get(exercise.getId());
        PlannedExercise line = new PlannedExercise(exercise.getId(), workout.progressSets(exercise.getId()).size());
        RepRange range = RepRange.ofSession(workout, exercise);
        line.setRepsMin(saved != null && saved.getRangeMin() > 0 ? saved.getRangeMin() : Math.max(1, range.min - 1));
        line.setRepsMax(saved != null && saved.getRangeMax() > 0 ? saved.getRangeMax() : range.max + 1);
        line.setRir(saved == null ? -1 : saved.getRir());
        return line;
    }

    private static String text(Prescription target) {
        return target.getWeight() <= 0 ? "choose it yourself" : String.format(Locale.US, "%s x %d (%s)",
                kg(target.getWeight()), target.getReps(), target.getReason());
    }

    private String done(Workout workout) {
        StringBuilder text = new StringBuilder();
        for (SetEntry set : workout.progressSets(exercise.getId())) {
            text.append(text.length() == 0 ? "" : ", ").append(kg(set.getWeight())).append(" x ").append(set.getReps());
            text.append(set.effortKnown() ? " (" + set.getRir() + " left)" : "");
        }
        return text.toString();
    }

    private static String kg(double weight) {
        return weight == Math.rint(weight) ? String.valueOf((long) weight) : String.valueOf(weight);
    }
}
