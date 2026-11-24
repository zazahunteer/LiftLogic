package com.liftlogic.app.data.ai;

import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.DayLog;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongFunction;

/**
 * The user's data as the Coach code reads it, in one read-only object.
 *
 * The text sent to a model is built by {@link CoachPacket}
 * (a versioned JSON packet with eligibility enforced in code). This class
 * keeps the data holder and the helpers both use. Pure Java, tested on the
 * computer.
 */
public final class CoachContext {

    /** The data the builders read. Nothing here is changed. */
    public static final class Data {
        public UserProfile profile;
        public List<Workout> workouts = new ArrayList<>();
        public Map<Long, DayLog> dayLogs = Collections.emptyMap();
        /** Days read from Health Connect. On-device only; the packet never reads them. */
        public List<DayMetrics> healthDays = new ArrayList<>();
        public ReadinessSnapshot readiness = ReadinessSnapshot.empty();
        /** The food of a day from the source the user chose, or null. */
        public LongFunction<NutritionDay> nutritionOf = day -> null;
        /** Body measurements of this account: typed, older day documents, and imported (on-device only). */
        public List<Measurement> measurements = new ArrayList<>();
        /** The user's preferred weight reading per day. */
        public Map<Long, String> weightPreferred = Collections.emptyMap();
        public long nowMillis;
        public ZoneId zone = ZoneId.systemDefault();
    }

    private CoachContext() {
    }

    /** The exercises the user really does: in the plan or in the logged workouts. */
    public static Set<String> knownExercises(Data data) {
        Set<String> ids = new HashSet<>();
        if (data.profile != null && data.profile.getPlan() != null) {
            for (DayPlan day : data.profile.getPlan()) {
                for (PlannedExercise planned : day.getExercises()) {
                    ids.add(planned.getExerciseId());
                }
            }
        }
        for (Workout workout : data.workouts) {
            ids.addAll(workout.exerciseIds());
        }
        return ids;
    }

    static String nameOf(String id) {
        Exercise exercise = ExerciseCatalog.byId(id);
        return exercise == null ? id : exercise.getName();
    }
}
