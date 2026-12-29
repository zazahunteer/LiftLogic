package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.google.firebase.auth.FirebaseUser;
import com.liftlogic.app.background.DailyCheckWorker;
import com.liftlogic.app.background.RestTimerService;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ai.AiSession;
import com.liftlogic.app.data.ai.SharePolicy;
import com.liftlogic.app.data.Backend;
import com.liftlogic.app.data.body.BodyRepository;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.RestStore;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.concurrent.TimeUnit;

/**
 * Debug-only harness. It works only against the isolated local emulators and
 * opens the app as a test persona: "empty", "active", "history", or the
 * original workflow account when no persona is given.
 */
public class WorkflowQaActivity extends BaseActivity {
    private static final String PASSWORD = "local-test-123";
    private String persona;
    private String email;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView status = new TextView(this);
        status.setText("Local emulator workflow QA");
        setContentView(status);
        if (!Backend.emulated()) {
            status.setText("QA requires isolated local emulators; production data is untouched.");
            return;
        }
        persona = getIntent().getStringExtra("persona");
        email = persona == null ? "workflow@example.test" : "qa-" + persona + "@example.test";
        FirebaseUser current = Backend.auth().getCurrentUser();
        if (current != null && !email.equals(current.getEmail())) {
            Backend.auth().signOut();
            AppData.get().clear();
        }
        Backend.auth().signInWithEmailAndPassword(email, PASSWORD).addOnCompleteListener(this, result -> {
            if (result.isSuccessful()) {
                load(status);
            } else {
                Backend.auth().createUserWithEmailAndPassword(email, PASSWORD).addOnCompleteListener(this, created -> {
                    if (created.isSuccessful()) {
                        load(status);
                    } else {
                        status.setText("Local auth emulator unavailable");
                    }
                });
            }
        });
    }

    private void load(TextView status) {
        AppData.get().load(new DataCallback<Void>() {
            public void onError(Exception e) {
                status.setText("Local Firestore emulator unavailable");
            }

            public void onSuccess(Void ignored) {
                AppData data = AppData.get();
                if (data.getProfile() == null) {
                    data.createProfile(persona == null ? "Local QA" : "QA " + persona, email);
                }
                UserProfile p = data.getProfile();
                if (!"empty".equals(persona)) {
                    if (!p.hasPlan()) {
                        seedPlan(data, p);
                    }
                    if (data.gyms().all().isEmpty()) {
                        Gym gym = Gym.createDefault("Local QA gym");
                        gym.setId("qa-gym");
                        gym.setEquipment(persona == null ? Arrays.asList("BARBELL", "BODYWEIGHT")
                                : Arrays.asList("BARBELL", "BODYWEIGHT", "DUMBBELLS", "MACHINES", "CABLE", "PULLUP_BAR",
                                        "DIP_BARS"));
                        data.gyms().save(gym);
                        p.setActiveGymId(gym.getId());
                        data.saveProfile();
                    }
                }
                if ("history".equals(persona) && data.finishedWorkouts().isEmpty()) {
                    seedHistory(data);
                }
                if ("active".equals(persona) && data.activeWorkout() == null) {
                    seedActive(data);
                }
                if (getIntent().getBooleanExtra("weigh_ins", false)) {
                    seedWeight();
                }
                if (getIntent().getBooleanExtra("coach_report", false)) {
                    seedReport();
                }
                String destination = getIntent().getStringExtra("destination");
                Intent next;
                String priority = getIntent().getStringExtra("priority");
                if (priority != null) {
                    AppData.get().getProfile().setPriorityMuscles(
                            new ArrayList<>(Collections.singletonList(priority)));
                    AppData.get().saveProfile();
                }
                String mode = getIntent().getStringExtra("plan_mode");
                if (mode != null) {
                    p.setPlanMode(mode);
                    data.saveProfile();
                }
                String old = getIntent().getStringExtra("trained_ten_days_ago");
                if (old != null) {
                    Workout w = session(AppData.get(), 10, 18, "Old", -1);
                    add(w, old, 10, 12, 2);
                    AppData.get().saveWorkout(w);
                }
                if (getIntent().getBooleanExtra("run_check", false)) {
                    // The periodic work can not be started early, so the same worker runs once.
                    WorkManager.getInstance(WorkflowQaActivity.this)
                            .enqueue(new OneTimeWorkRequest.Builder(
                                    DailyCheckWorker.class).setInitialDelay(3,
                                    TimeUnit.SECONDS).build());
                }
                int rest = getIntent().getIntExtra("rest_seconds", 0);
                if (rest > 0 && AppData.get().activeWorkout() != null) {
                    // Measures the end of a rest without typing a set: only in debug and QA builds.
                    new RestStore(WorkflowQaActivity.this).start(
                            AppData.get().activeWorkout().getId(), "qa", "bench_press", rest);
                    RestTimerService.start(WorkflowQaActivity.this, rest,
                            "Next: Barbell Row", "Next: Barbell Row, 60 kilos, 6 reps.");
                }
                if (destination != null && destination.startsWith("hub:")) {
                    next = Places.of(WorkflowQaActivity.this, destination.substring(4));
                } else if (destination != null && destination.startsWith("exercise:")) {
                    next = ExerciseDetailActivity.intent(WorkflowQaActivity.this, destination.substring(9),
                            getIntent().getStringExtra("entry"));
                } else if ("workout".equals(destination)) {
                    next = new Intent(WorkflowQaActivity.this, WorkoutActivity.class).putExtra(
                            WorkoutActivity.EXTRA_PLAN_INDEX, getIntent().getIntExtra("day", 1));
                } else if ("quick".equals(destination)) {
                    next = new Intent(WorkflowQaActivity.this, WorkoutActivity.class).putExtra(
                                    WorkoutActivity.EXTRA_PLAN_INDEX, getIntent().getIntExtra("day", 1))
                            .putExtra("quick_exercise", "squat");
                } else if ("nutrition".equals(destination)) {
                    next = new Intent(WorkflowQaActivity.this, NutritionActivity.class);
                } else if ("readiness".equals(destination)) {
                    next = new Intent(WorkflowQaActivity.this, ReadinessActivity.class);
                } else {
                    next = new Intent(WorkflowQaActivity.this, MainActivity.class).putExtra("tab",
                            getResources().getIdentifier("nav_" + (destination == null ? "today" : destination), "id",
                                    getPackageName()));
                }
                startActivity(next);
                finish();
            }
        });
    }

    /** An invented answer of an AI, so the suggestions can be checked without a key and without a request. */
    private void seedReport() {
        AiSession session = AiSession.get(this);
        String recipient = session.state().activeRecipient();
        session.state().decide(recipient, EnumSet.of(SharePolicy.Category.TRAINING), System.currentTimeMillis());
        session.save();
        session.store().setWeeklyReport("{\"summary\":\"A test answer: your back work grows, your chest got few sets.\","
                        + "\"suggestions\":[{\"muscle\":\"CHEST\",\"setsChange\":2,\"reason\":\"Test reason.\"}]}",
                LocalDate.now().toEpochDay(), recipient + "|" + session.state().allowed(recipient));
    }

    /** Invented weigh-ins of eight weeks, every other morning. */
    private void seedWeight() {
        BodyRepository body = BodyRepository.get(this);
        if (body == null || !body.series("WEIGHT").isEmpty()) {
            return;
        }
        ZoneId zone = ZoneId.systemDefault();
        for (int daysAgo = 56; daysAgo >= 0; daysAgo -= 2) {
            long time = LocalDate.now().minusDays(daysAgo).atTime(0, 5).atZone(zone).toInstant().toEpochMilli();
            double kilograms = 80 + daysAgo * 0.05 + daysAgo % 3 * 0.3;
            body.saveManual(Measurement.manual("qa-weight-" + daysAgo, BodyMetric.WEIGHT, null, kilograms, time, zone),
                    new DataCallback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                        }

                        @Override
                        public void onError(Exception error) {
                        }
                    });
        }
    }

    private void seedPlan(AppData data, UserProfile p) {
        if (persona == null) {
            p.setTrainingDays(Arrays.asList(1, 3, 5));
            p.setDefaultRestSeconds(90);
            PlannedExercise a = new PlannedExercise("squat", 2);
            a.setRepsMin(5);
            a.setRepsMax(8);
            a.setWeight(20);
            a.setRir(2);
            a.setRestOverrideSeconds(75);
            PlannedExercise b = new PlannedExercise("squat", 2);
            b.setRepsMin(8);
            b.setRepsMax(12);
            b.setWeight(15);
            b.setRestOverrideSeconds(180);
            p.setPlan(Arrays.asList(new DayPlan("Day A", Arrays.asList(a)), new DayPlan("Day B", Arrays.asList(b))));
        } else {
            // Every day of the week is a training day, so the card shows the upcoming workout.
            p.setTrainingDays(Arrays.asList(1, 2, 3, 4, 5, 6, 7));
            p.setDefaultRestSeconds(90);
            p.setPlan(Arrays.asList(new DayPlan("Upper A",
                            Arrays.asList(line("bench_press", 3, 5, 8, 70), line("barbell_row", 3, 6, 10, 60),
                                    line("pull_up", 3, 5, 12, 0), line("db_shoulder_press", 3, 8, 12, 20))),
                    new DayPlan("Lower A",
                            Arrays.asList(line("squat", 3, 5, 8, 90), line("romanian_deadlift", 3, 6, 10, 80),
                                    line("leg_press", 3, 8, 12, 120))),
                    new DayPlan("Upper B",
                            Arrays.asList(line("overhead_press", 3, 5, 8, 45), line("lat_pulldown", 3, 8, 12, 55),
                                    line("db_curl", 3, 8, 12, 12)))));
        }
        p.setPlanMode("CUSTOM_LOCKED");
        data.saveProfile();
    }

    private static PlannedExercise line(String id, int sets, int min, int max, double weight) {
        PlannedExercise e = new PlannedExercise(id, sets);
        e.setRepsMin(min);
        e.setRepsMax(max);
        e.setWeight(weight);
        e.setRir(2);
        return e;
    }

    private Workout session(AppData data, int daysAgo, int hour, String title, int planIndex) {
        Workout w = new Workout();
        w.setId(data.newWorkoutId());
        ZoneId zone = ZoneId.systemDefault();
        LocalDate day = LocalDate.now().minusDays(daysAgo);
        w.setDateMillis(day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli());
        w.setEpochDay(day.toEpochDay());
        w.setZoneId(zone.getId());
        Gym gym = data.gyms().active();
        w.setGymId(gym.getId());
        w.setGymName(gym.getName());
        w.setPlanTitle(title);
        w.setPlanIndex(planIndex);
        w.setFinished(true);
        w.setDurationSeconds(3300);
        return w;
    }

    private static void add(Workout w, String exercise, double weight, int reps, int rir) {
        if (!w.getExerciseOrder().contains(exercise)) {
            w.getExerciseOrder().add(exercise);
        }
        w.getSets().add(new SetEntry(exercise, weight, reps, rir, w.getDateMillis() + w.getSets().size() * 180000L));
    }

    private void seedHistory(AppData data) {
        // Twelve weeks of a slowly rising bench press and squat.
        for (int week = 0; week < 12; week++) {
            int ago = 7 * (11 - week) + 1;
            Workout upper = session(data, ago + 2, 18, "Upper A", 0);
            SetEntry warm = new SetEntry("bench_press", 40, 10, 0, upper.getDateMillis());
            warm.setType(SetEntry.TYPE_WARMUP);
            upper.getExerciseOrder().add("bench_press");
            upper.getSets().add(warm);
            for (int s = 0; s < 3; s++) {
                add(upper, "bench_press", 70 + week * 2.5, s == 2 ? 4 : 5, 1);
            }
            for (int s = 0; s < 3; s++) {
                add(upper, "barbell_row", 60 + week * 1.25, 8, 2);
            }
            for (int s = 0; s < 3; s++) {
                add(upper, "pull_up", 0, 6 + week / 3, 1);
            }
            data.saveWorkout(upper);
            Workout lower = session(data, ago, 18, "Lower A", 1);
            for (int s = 0; s < 3; s++) {
                add(lower, "squat", 90 + week * 2.5, 5, 1);
            }
            for (int s = 0; s < 2; s++) {
                add(lower, "romanian_deadlift", 80 + week * 2.5, 8, 2);
            }
            data.saveWorkout(lower);
        }
        // Long ago, with a pause: the line must break here.
        Workout old = session(data, 210, 18, "Upper A", 0);
        for (int s = 0; s < 3; s++) {
            add(old, "bench_press", 60, 5, 1);
        }
        data.saveWorkout(old);
        Workout older = session(data, 200, 18, "Upper A", 0);
        for (int s = 0; s < 3; s++) {
            add(older, "bench_press", 62.5, 5, 1);
        }
        data.saveWorkout(older);
        // Two workouts on one day.
        Workout morning = session(data, 3, 8, "Morning arms", -1);
        for (int s = 0; s < 2; s++) {
            add(morning, "db_curl", 14, 10, 2);
        }
        data.saveWorkout(morning);
        Workout evening = session(data, 3, 19, "Evening arms", -1);
        for (int s = 0; s < 2; s++) {
            add(evening, "db_curl", 16, 8, 1);
        }
        data.saveWorkout(evening);
        // The brief's record check: 80x8 + 90x6, then one set with no countable load.
        Workout check = session(data, 1, 18, "Tonnage check", -1);
        add(check, "leg_press", 80, 8, 2);
        add(check, "leg_press", 90, 6, 1);
        add(check, "leg_press", 0, 10, 0);
        data.saveWorkout(check);
        // An old set saved before set types existed.
        Workout legacy = session(data, 120, 18, "Legacy", -1);
        add(legacy, "overhead_press", 40, 6, 0);
        legacy.getSets().get(0).setType(null);
        legacy.getSets().get(0).setEffortRecorded(null);
        data.saveWorkout(legacy);
    }

    private void seedActive(AppData data) {
        Workout w = session(data, 0, LocalTime.now().getHour(), "Upper A", 0);
        w.setFinished(false);
        w.setDurationSeconds(0);
        long left = getIntent().getIntExtra("left_hours", 0) * 3600000L;
        w.setDateMillis(System.currentTimeMillis() - 1500000L - left);
        UserProfile p = data.getProfile();
        for (PlannedExercise planned : p.getPlan().get(0).getExercises()) {
            w.getExerciseOrder().add(planned.getExerciseId());
            PlannedExercise snapshot = new PlannedExercise(planned.getExerciseId(), planned.getSets());
            snapshot.setWeight(planned.getWeight());
            snapshot.setRepsMin(planned.getRepsMin());
            snapshot.setRepsMax(planned.getRepsMax());
            snapshot.setRir(planned.getRir());
            snapshot.setRestOverrideSeconds(90);
            w.getPrescriptions().put(planned.getExerciseId(), snapshot);
            w.getReasons().put(planned.getExerciseId(), "AS_WRITTEN");
        }
        w.getSets().add(new SetEntry("bench_press", 70, 8, 2, System.currentTimeMillis() - 900000L - left));
        w.getSets().add(new SetEntry("bench_press", 70, 7, 2, System.currentTimeMillis() - 600000L - left));
        data.saveWorkout(w);
    }
}
