package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.engine.SessionTargets;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.RangedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The rules around the formulas: which set counts, what an answer means, and what is never asked for. */
public class LiftTimelineTest {
    private static final String BENCH = "bench_press";
    private static final long DAY = 20_000;
    private final List<Workout> history = new ArrayList<>();

    private static SetEntry set(double kg, int reps, Integer left) {
        SetEntry set = new SetEntry(BENCH, kg, reps, left == null ? 0 : left, 0);
        set.setEffortRecorded(left != null);
        return set;
    }

    private Workout did(long day, SetEntry... sets) {
        Workout workout = new Workout();
        workout.setId("w" + day);
        workout.setDateMillis(day * 86_400_000L);
        workout.setFinished(true);
        Collections.addAll(workout.getSets(), sets);
        history.add(workout);
        return workout;
    }

    private static void asked(Workout workout, double kg, int reps, Prescription.Reason reason) {
        Prescription target = new Prescription(BENCH, kg, reps, 3, reason).withPlan(5, 2, 180).withRange(3, 5);
        SessionTargets.freeze(workout, target, 180);
        SessionTargets.remember(workout, target);
    }

    private static Exercise bench(int low, int high) {
        return new RangedExercise(ExerciseCatalog.byId(BENCH), low, high);
    }

    private static Gym gym() {
        return Gym.conventional(null, false);
    }

    private static SetEntry oldSet(int left) {
        SetEntry set = set(100, 5, left);
        set.setEffortRecorded(null);
        return set;
    }
}
