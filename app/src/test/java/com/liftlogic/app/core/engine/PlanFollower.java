package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.List;

/**
 * Plays a user who does exactly what the app asks for. The workouts are built
 * with the same classes as the workout screen, so a long simulation shows what
 * a real user would get.
 */
final class PlanFollower {

    static final double START_WEIGHT = 40;

    /** How the user answers "how many more reps could you do?". */
    enum Effort { NOT_RECORDED, TWO_IN_RESERVE, TO_FAILURE, OLD_APP }

    final UserProfile profile;
    final Gym gym;
    final List<Workout> history = new ArrayList<>();
    private final SessionBuilder builder = new SessionBuilder();
    private long day = 20_000;

    PlanFollower(UserProfile profile, Gym gym) {
        this.profile = profile;
        this.gym = gym;
    }

    /** One finished workout of a plan day with every set done as asked. */
    Workout train(DayPlan plan, Effort effort) {
        Workout workout = new Workout();
        workout.setId("w" + day);
        workout.setEpochDay(day);
        workout.setDateMillis(day * 86_400_000L);
        for (SessionBuilder.Item item : builder.build(plan, gym, profile, history, null)) {
            String id = item.exercise.getId();
            workout.getExerciseOrder().add(id);
            SessionTargets.freeze(workout, item.target, 90);
            SessionTargets.remember(workout, item.target);
            double weight = item.target.getWeight();
            if (item.exercise.isWeighted() && weight <= 0) {
                weight = START_WEIGHT;
            }
            for (int i = 0; i < item.target.getSets(); i++) {
                workout.getSets().add(set(id, weight, item.target.getReps(), effort, workout.getDateMillis() + i));
            }
        }
        workout.setFinished(true);
        history.add(workout);
        day += 2;
        return workout;
    }

    static SetEntry set(String id, double weight, int reps, Effort effort, long time) {
        SetEntry set = new SetEntry(id, weight, reps, effort == Effort.TWO_IN_RESERVE ? 2 : 0, time);
        if (effort != Effort.OLD_APP) {
            set.setEffortRecorded(effort != Effort.NOT_RECORDED);
        }
        return set;
    }
}
