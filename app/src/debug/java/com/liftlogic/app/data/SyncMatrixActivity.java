package com.liftlogic.app.data;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.engine.WorkoutCompletion;
import com.liftlogic.app.core.engine.WorkoutMerge;
import com.liftlogic.app.core.readiness.CheckIn;
import com.liftlogic.app.data.body.BodyRepository;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;

/**
 * Two clients of one account against the local Firestore emulator: the real app and a second,
 * independent one with its own cache. Prints one line "MATRIX PASS" or "MATRIX FAIL" per case.
 * Only in debug and QA builds. Extra "phase": all, before_kill or after_kill.
 */
public class SyncMatrixActivity extends Activity {
    private static final String TAG = "SyncMatrix";
    private static final String EMAIL = "sync-matrix@example.test";
    private static final String PASSWORD = "matrix-only-local";
    private static final long WAIT_SECONDS = 20;

    private FirebaseFirestore other;
    private String uid;
    private TextView status;

    private interface Step {
        void run() throws Exception;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        status = new TextView(this);
        setContentView(status);
        if (!Backend.emulated()) {
            status.setText("Needs the local emulators. Real data is not touched.");
            return;
        }
        String phase = getIntent().getStringExtra("phase");
        new Thread(() -> {
            try {
                signIn();
                if ("before_kill".equals(phase)) {
                    beforeKill();
                } else if ("after_kill".equals(phase)) {
                    afterKill();
                } else {
                    profileOffline();
                    foodAndCheckIn();
                    finishAndSet();
                    deleteAndEdit();
                    deletedMeasurement();
                    editDuringRefresh();
                    gymAfterDroppedAnswer();
                    changesFurtherBack();
                    longHistory();
                    importAndUndo();
                    signOutWhileLoading();
                }
            } catch (Throwable problem) {
                Log.e(TAG, "MATRIX FAIL setup", problem);
            }
            Log.i(TAG, "MATRIX DONE " + phase);
        }).start();
    }

    /** The plane mode on this phone, another setting changed on the other one. */
    private void profileOffline() throws Exception {
        check("profile edited on both phones, one of them offline", () -> {
            // New values every time: what an earlier run left in the cloud must not make this pass.
            UserProfile start = cloudProfile();
            String units = "LB".equals(start.getUnits()) ? "KG" : "LB";
            int sleep = start.getSleepNeedMinutes() == 555 ? 465 : 555;
            network(false);
            onMain(() -> {
                AppData.get().getProfile().setUnits(units);
                AppData.get().saveProfile();
                return null;
            });
            UserRepository second = new UserRepository(other, uid);
            UserProfile theirs = read(second);
            second.rememberProfile(theirs);
            theirs.setSleepNeedMinutes(sleep);
            second.saveProfile(theirs);
            done(other.waitForPendingWrites());
            network(true);
            settle();
            UserProfile cloud = cloudProfile();
            expect(units, cloud.getUnits());
            expect(sleep, cloud.getSleepNeedMinutes());
        });
    }

    /** Food typed here, the check-in answered there: one document, two different parts. */
    private void foodAndCheckIn() throws Exception {
        check("sleep and check-in of one day on two phones", () -> {
            long today = LocalDate.now().toEpochDay();
            DayLog start = done(user().collection("days").document(String.valueOf(today)).get(Source.SERVER))
                    .toObject(DayLog.class);
            int slept = start != null && Integer.valueOf(431).equals(start.getManualSleepMinutes()) ? 377 : 431;
            int energy = start != null && start.getCheckIn() != null
                    && Integer.valueOf(4).equals(start.getCheckIn().getEnergy()) ? 2 : 4;
            network(false);
            onMain(() -> {
                DayLog day = AppData.get().days().today();
                day.setManualSleepMinutes(slept);
                AppData.get().days().save(day);
                return null;
            });
            DayLog theirs = new DayLog(today, "UTC");
            CheckIn answers = new CheckIn();
            answers.setEnergy(energy);
            theirs.setCheckIn(answers);
            new DayLogRepository(other, uid).save(theirs);
            done(other.waitForPendingWrites());
            network(true);
            settle();
            DayLog cloud = done(user().collection("days").document(String.valueOf(today)).get(Source.SERVER))
                    .toObject(DayLog.class);
            expect(slept, cloud.getManualSleepMinutes());
            expect(energy, cloud.getCheckIn().getEnergy());
        });
    }

    /** A set logged here without a network, Finish pressed on the other phone. */
    private void finishAndSet() throws Exception {
        check("a set on one phone and Finish on the other", () -> {
            Workout shared = newWorkout();
            onMain(() -> {
                AppData.get().saveWorkout(shared);
                return null;
            });
            waitForWorkout(shared.getId(), 1);
            network(false);
            onMain(() -> {
                shared.getSets().add(new SetEntry("squat", 105, 5, 2, System.currentTimeMillis()));
                AppData.get().saveWorkout(shared);
                return null;
            });
            Workout theirs = done(workout(other, shared.getId()).get(Source.SERVER)).toObject(Workout.class);
            WorkoutMerge.normalize(theirs);
            WorkoutCompletion.complete(theirs, System.currentTimeMillis());
            done(workout(other, shared.getId()).set(theirs));
            network(true);
            onMain(() -> {
                AppData.get().syncPendingWorkouts();
                return null;
            });
            waitForWorkout(shared.getId(), 2);
            Workout cloud = done(workout(Backend.db(), shared.getId()).get(Source.SERVER)).toObject(Workout.class);
            expect(true, cloud.isFinished());
            expect(2, cloud.getSets().size());
        });
    }

    /** Deleted there, a set added here afterwards: the new work wins and nothing is half there. */
    private void deleteAndEdit() throws Exception {
        check("deleted on one phone and edited on the other", () -> {
            Workout shared = newWorkout();
            onMain(() -> {
                AppData.get().saveWorkout(shared);
                return null;
            });
            waitForWorkout(shared.getId(), 1);
            network(false);
            onMain(() -> {
                shared.getSets().add(new SetEntry("squat", 110, 3, 1, System.currentTimeMillis()));
                AppData.get().saveWorkout(shared);
                return null;
            });
            done(workout(other, shared.getId()).delete());
            network(true);
            onMain(() -> {
                AppData.get().syncPendingWorkouts();
                return null;
            });
            waitForWorkout(shared.getId(), 2);
            onMain(() -> {
                AppData.get().deleteWorkout(shared);
                return null;
            });
            for (int i = 0; i < 40; i++) {
                if (!done(workout(other, shared.getId()).get(Source.SERVER)).exists()) {
                    return;
                }
                Thread.sleep(250);
            }
            throw new AssertionError("the deleted workout is still in the cloud");
        });
    }

    /** The other phone takes only a copy that is newer than its own, so a deletion needs a time of its own. */
    private void deletedMeasurement() throws Exception {
        check("a measurement deleted on one phone", () -> {
            Measurement typed = Measurement.manual(UUID.randomUUID().toString(), BodyMetric.WEIGHT, null, 82.5,
                    System.currentTimeMillis(), ZoneId.systemDefault());
            DocumentReference copy = user().collection("measurements").document(typed.id);
            body((repository, saved) -> repository.saveManual(typed, saved));
            long saved = done(copy.get(Source.SERVER)).getLong("modified");
            body((repository, gone) -> {
                for (Measurement m : repository.all()) {
                    if (m.id.equals(typed.id)) {
                        repository.delete(m, gone);
                        return;
                    }
                }
                throw new AssertionError("the measurement is not on the phone");
            });
            DocumentSnapshot deleted = done(copy.get(Source.SERVER));
            expect(true, deleted.getBoolean("deleted"));
            expect(0.0, deleted.getDouble("value"));
            expect("newer", deleted.getLong("modified") > saved ? "newer" : "not newer");
        });
    }

    /** Signed out before the first answer came: the answer belongs to nobody and must not come back as data. */
    private void signOutWhileLoading() throws Exception {
        check("signed out while the data was on its way", () -> {
            AtomicInteger answers = new AtomicInteger();
            DataCallback<Void> counted = new DataCallback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    answers.incrementAndGet();
                }

                @Override
                public void onError(Exception error) {
                    answers.incrementAndGet();
                }
            };
            onMain(() -> {
                AppData.get().load(counted);
                AppData.get().clear();
                return null;
            });
            Thread.sleep(3000);
            expect(null, AppData.get().getProfile());
            expect(0, answers.get());
            onMain(() -> {
                AppData.get().load(counted);
                AppData.get().load(counted);
                return null;
            });
            for (int i = 0; i < 40 && answers.get() == 0; i++) {
                Thread.sleep(250);
            }
            // Long enough for a second answer to show itself.
            Thread.sleep(1000);
            expect(1, answers.get());
            expect(true, AppData.get().getProfile() != null);
        });
    }

    /** The server answers while the user is typing. The typed value and the one from the cloud are both there. */
    private void editDuringRefresh() throws Exception {
        check("an edit while the server copy is on its way", () -> {
            UserRepository second = new UserRepository(other, uid);
            UserProfile theirs = read(second);
            second.rememberProfile(theirs);
            int minutes = theirs.getSessionMinutes() == 75 ? 45 : 75;
            double height = theirs.getHeightCm() == 181 ? 182 : 181;
            theirs.setSessionMinutes(minutes);
            second.saveProfile(theirs);
            done(other.waitForPendingWrites());
            load();
            onMain(() -> {
                AppData.get().getProfile().setHeightCm(height);
                AppData.get().saveProfile();
                return null;
            });
            for (int i = 0; i < 60 && AppData.get().syncState() != AppData.SyncState.SYNCED; i++) {
                Thread.sleep(250);
            }
            expect(AppData.SyncState.SYNCED, AppData.get().syncState());
            expect(minutes, AppData.get().getProfile().getSessionMinutes());
            expect(height, AppData.get().getProfile().getHeightCm());
        });
    }

    /** A server answer that was not used must not turn the older gym of this phone into an edit. */
    private void gymAfterDroppedAnswer() throws Exception {
        check("a gym edited on both phones after a dropped server answer", () -> {
            UserRepository here = new UserRepository(Backend.db(), uid);
            Gym mine = new Gym();
            mine.setName("Old name");
            here.saveGym(mine);
            settle();
            UserRepository second = new UserRepository(other, uid);
            Gym theirs = gym(second, mine.getId());
            second.rememberGym(theirs);
            theirs.setName("New name");
            second.saveGym(theirs);
            done(other.waitForPendingWrites());
            gym(here, mine.getId());
            mine.getEquipment().add("BARBELL");
            here.saveGym(mine);
            settle();
            Gym cloud = gym(second, mine.getId());
            here.deleteGym(mine.getId());
            settle();
            expect("New name", cloud.getName());
            expect("[BARBELL]", cloud.getEquipment());
        });
    }

    /** A start reads only the newest workouts. What another phone did with an older one must still arrive. */
    private void changesFurtherBack() throws Exception {
        List<String> ids = new ArrayList<>();
        for (int days : new int[]{100, 200}) {
            ids.add(theirWorkout("matrix-old-" + days, days, 100));
        }
        for (int days = 1; days <= 35; days++) {
            ids.add(theirWorkout("matrix-new-" + days, days, 100));
        }
        SharedPreferences times =
                getSharedPreferences("refresh_" + Backend.localScope() + uid, Context.MODE_PRIVATE);
        check("the first start of a week reads everything", () -> {
            times.edit().clear().commit();
            loadFresh();
            expect(100.0, weightOf("matrix-old-200"));
            expect(true, times.getLong("last_full", 0) > 0);
        });
        check("nothing changed further back: only the newest are read", () -> {
            times.edit().putLong("last_full", System.currentTimeMillis() - 86_400_000L).commit();
            long before = times.getLong("last_full", 0);
            theirWorkout("matrix-new-3", 3, 105);
            loadFresh();
            expect(105.0, weightOf("matrix-new-3"));
            expect(100.0, weightOf("matrix-old-200"));
            expect(before, times.getLong("last_full", 0));
        });
        check("an old workout added on the other phone", () -> {
            ids.add(theirWorkout("matrix-old-150", 150, 90));
            loadFresh();
            expect(90.0, weightOf("matrix-old-150"));
        });
        check("an old workout deleted on the other phone", () -> {
            done(workout(other, "matrix-old-100").delete());
            loadFresh();
            expect(null, weightOf("matrix-old-100"));
            network(false);
            load();
            expect(null, weightOf("matrix-old-100"));
            network(true);
        });
        check("an old workout corrected on the other phone arrives within a week", () -> {
            theirWorkout("matrix-old-200", 200, 77);
            times.edit().putLong("last_full", System.currentTimeMillis() - 8 * 86_400_000L).commit();
            loadFresh();
            expect(77.0, weightOf("matrix-old-200"));
        });
        for (String id : ids) {
            done(workout(other, id).delete());
        }
        loadFresh();
    }

    /** More workouts than the first answer holds: the oldest result still counts for the records. */
    private void longHistory() throws Exception {
        int many = DataSync.FIRST_WORKOUTS + 35;
        String oldest = "matrix-long-" + many;
        WriteBatch added = other.batch();
        for (int days = 1; days <= many; days++) {
            added.set(workout(other, "matrix-long-" + days), sampleWorkout(days, days == many ? 200 : 100));
        }
        done(added.commit());
        SharedPreferences times =
                getSharedPreferences("refresh_" + Backend.localScope() + uid, Context.MODE_PRIVATE);
        check("a history longer than the first answer", () -> {
            times.edit().clear().commit();
            loadFresh();
            expect(200.0, weightOf(oldest));
            expect(false, AppData.get().historyMayBeIncomplete());
        });
        check("the same history without a network", () -> {
            network(false);
            load();
            for (int i = 0; i < 40 && weightOf(oldest) == null; i++) {
                Thread.sleep(250);
            }
            expect(200.0, weightOf(oldest));
            expect(false, AppData.get().historyMayBeIncomplete());
            network(true);
        });
        check("a workout older than the first answer, edited here", () -> {
            network(false);
            onMain(() -> {
                Workout edited = AppData.get().getWorkouts().get(AppData.get().indexOfWorkout(oldest));
                WorkoutMerge.edited(edited.getSets().get(0));
                edited.getSets().get(0).setWeight(210);
                AppData.get().saveWorkout(edited);
                return null;
            });
            load();
            for (int i = 0; i < 40 && weightOf("matrix-long-" + (many - 5)) == null; i++) {
                Thread.sleep(250);
            }
            expect(210.0, weightOf(oldest));
            expect(100.0, weightOf("matrix-long-" + (many - 5)));
            network(true);
        });
        WriteBatch removed = other.batch();
        for (int days = 1; days <= many; days++) {
            removed.delete(workout(other, "matrix-long-" + days));
        }
        done(removed.commit());
        loadFresh();
    }

    /** A file of another app without a network: it is here at once, in the account later, and gone after the undo. */
    private void importAndUndo() throws Exception {
        List<Workout> file = new ArrayList<>();
        for (int days = 2; days <= 251; days++) {
            file.add(sampleWorkout(days, 90));
        }
        int before = AppData.get().getWorkouts().size();
        check("an import without a network", () -> {
            network(false);
            TaskCompletionSource<Void> saved = new TaskCompletionSource<>();
            onMain(() -> {
                WorkoutImports.save(this, file, new ArrayList<>(), answer(saved));
                return null;
            });
            done(saved.getTask());
            expect(before + file.size(), AppData.get().getWorkouts().size());
            network(true);
            settle();
            expect(true, done(workout(other, file.get(249).getId()).get(Source.SERVER)).exists());
        });
        check("the import taken back", () -> {
            TaskCompletionSource<Void> undone = new TaskCompletionSource<>();
            onMain(() -> {
                WorkoutImports.undo(this, answer(undone));
                return null;
            });
            done(undone.getTask());
            expect(before, AppData.get().getWorkouts().size());
            expect(false, done(workout(other, file.get(249).getId()).get(Source.SERVER)).exists());
            loadFresh();
            expect(before, AppData.get().getWorkouts().size());
        });
    }

    private static DataCallback<Void> answer(TaskCompletionSource<Void> source) {
        return new DataCallback<Void>() {
            @Override
            public void onSuccess(Void nothing) {
                source.setResult(null);
            }

            @Override
            public void onError(Exception error) {
                source.setException(error);
            }
        };
    }

    private String theirWorkout(String id, int daysAgo, double weight) throws Exception {
        done(workout(other, id).set(sampleWorkout(daysAgo, weight)));
        return id;
    }

    private static Workout sampleWorkout(int daysAgo, double weight) {
        long start = System.currentTimeMillis() - daysAgo * 86_400_000L;
        Workout workout = new Workout();
        workout.setDateMillis(start);
        workout.setEpochDay(LocalDate.now().toEpochDay() - daysAgo);
        workout.setFinished(true);
        workout.setFinishedAtMillis(start + 3_600_000);
        workout.getSets().add(new SetEntry("squat", weight, 5, 2, start));
        return workout;
    }

    /** The weight of the first set of a workout as the screens see it now, or null without the workout. */
    private Double weightOf(String id) throws Exception {
        AtomicReference<Double> weight = new AtomicReference<>();
        onMain(() -> {
            for (Workout workout : AppData.get().getWorkouts()) {
                if (id.equals(workout.getId())) {
                    weight.set(workout.getSets().get(0).getWeight());
                }
            }
            return null;
        });
        return weight.get();
    }

    /** Like a new start of the app, until the server has answered. */
    private void loadFresh() throws Exception {
        load();
        for (int i = 0; i < 80 && AppData.get().syncState() != AppData.SyncState.SYNCED; i++) {
            Thread.sleep(250);
        }
        expect(AppData.SyncState.SYNCED, AppData.get().syncState());
    }

    private Gym gym(UserRepository repository, String id) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Gym> result = new AtomicReference<>();
        repository.loadGyms(Source.SERVER, new DataCallback<List<Gym>>() {
            @Override
            public void onSuccess(List<Gym> gyms) {
                for (Gym gym : gyms) {
                    if (id.equals(gym.getId())) {
                        result.set(gym);
                    }
                }
                latch.countDown();
            }

            @Override
            public void onError(Exception error) {
                latch.countDown();
            }
        });
        latch.await(WAIT_SECONDS, TimeUnit.SECONDS);
        return result.get();
    }

    private void beforeKill() throws Exception {
        Workout shared = newWorkout();
        shared.setId("matrix-kill");
        network(false);
        onMain(() -> {
            AppData.get().getProfile().setHeightCm(177);
            AppData.get().saveProfile();
            AppData.get().saveWorkout(shared);
            return null;
        });
        Log.i(TAG, "MATRIX READY TO KILL");
    }

    private void afterKill() throws Exception {
        check("typed offline, then the process was killed", () -> {
            expect(177.0, AppData.get().getProfile().getHeightCm());
            settle();
            waitForWorkout("matrix-kill", 1);
            expect(177.0, cloudProfile().getHeightCm());
            onMain(() -> {
                for (Workout workout : new ArrayList<>(AppData.get().getWorkouts())) {
                    AppData.get().deleteWorkout(workout);
                }
                AppData.get().getProfile().setHeightCm(0);
                AppData.get().saveProfile();
                return null;
            });
        });
    }

    private void signIn() throws Exception {
        FirebaseAuth auth = Backend.auth();
        if (auth.getCurrentUser() == null || !EMAIL.equals(auth.getCurrentUser().getEmail())) {
            auth.signOut();
            onMain(() -> {
                AppData.get().clear();
                return null;
            });
            try {
                done(auth.signInWithEmailAndPassword(EMAIL, PASSWORD));
            } catch (Exception newAccount) {
                done(auth.createUserWithEmailAndPassword(EMAIL, PASSWORD));
            }
        }
        uid = auth.getUid();
        FirebaseApp app = FirebaseApp.initializeApp(getApplicationContext(), FirebaseApp.getInstance().getOptions(),
                "matrix-" + System.currentTimeMillis());
        FirebaseAuth.getInstance(app).useEmulator("10.0.2.2", 9099);
        other = FirebaseFirestore.getInstance(app);
        other.useEmulator("10.0.2.2", 8080);
        done(FirebaseAuth.getInstance(app).signInWithEmailAndPassword(EMAIL, PASSWORD));
        load();
        if (AppData.get().getProfile() == null) {
            onMain(() -> {
                AppData.get().createProfile("Matrix", EMAIL);
                return null;
            });
            settle();
        }
    }

    private void load() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Exception> failed = new AtomicReference<>();
        runOnUiThread(() -> AppData.get().load(new DataCallback<Void>() {
            @Override
            public void onSuccess(Void ignored) {
                latch.countDown();
            }

            @Override
            public void onError(Exception error) {
                failed.set(error);
                latch.countDown();
            }
        }));
        if (!latch.await(WAIT_SECONDS, TimeUnit.SECONDS) || failed.get() != null) {
            throw new AssertionError("the account did not load", failed.get());
        }
    }

    private static Workout newWorkout() {
        Workout workout = new Workout();
        workout.setId(AppData.get().newWorkoutId());
        workout.setDateMillis(System.currentTimeMillis() - 600_000);
        workout.setEpochDay(LocalDate.now().toEpochDay());
        workout.getExerciseOrder().add("squat");
        workout.getSets().add(new SetEntry("squat", 100, 5, 2, System.currentTimeMillis() - 300_000));
        return workout;
    }

    /** Changes a measurement and waits until the server has it. */
    private void body(BiConsumer<BodyRepository, DataCallback<Void>> work) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        onMain(() -> {
            work.accept(BodyRepository.get(this), new DataCallback<Void>() {
                @Override
                public void onSuccess(Void ignored) {
                    latch.countDown();
                }

                @Override
                public void onError(Exception error) {
                    Log.e(TAG, "Measurement", error);
                }
            });
            return null;
        });
        if (!latch.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
            throw new AssertionError("the measurement was not changed");
        }
        // The copy for the server is sent right after the answer, on the main thread.
        onMain(() -> null);
        settle();
    }

    private void waitForWorkout(String id, int sets) throws Exception {
        int found = -1;
        for (int i = 0; i < 60; i++) {
            Workout cloud = done(workout(other, id).get(Source.SERVER)).toObject(Workout.class);
            found = cloud == null ? -1 : cloud.getSets().size();
            if (found == sets) {
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("expected " + sets + " sets in the cloud, found " + found);
    }

    private UserProfile read(UserRepository repository) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<UserProfile> result = new AtomicReference<>();
        repository.loadProfile(Source.SERVER, new DataCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile profile) {
                result.set(profile);
                latch.countDown();
            }

            @Override
            public void onError(Exception error) {
                latch.countDown();
            }
        });
        latch.await(WAIT_SECONDS, TimeUnit.SECONDS);
        return result.get();
    }

    private DocumentReference user() {
        return Backend.db().collection("users").document(uid);
    }

    private DocumentReference workout(FirebaseFirestore db, String id) {
        return db.collection("users").document(uid).collection("workouts").document(id);
    }

    private UserProfile cloudProfile() throws Exception {
        return done(other.collection("users").document(uid).get(Source.SERVER)).toObject(UserProfile.class);
    }

    private static void network(boolean on) throws Exception {
        done(on ? Backend.db().enableNetwork() : Backend.db().disableNetwork());
    }

    private static void settle() throws Exception {
        done(Backend.db().waitForPendingWrites());
    }

    private static <T> T done(Task<T> task) throws Exception {
        return Tasks.await(task, WAIT_SECONDS, TimeUnit.SECONDS);
    }

    private void onMain(Callable<Void> work) throws Exception {
        AtomicReference<Throwable> failed = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        runOnUiThread(() -> {
            try {
                work.call();
            } catch (Throwable problem) {
                failed.set(problem);
            }
            latch.countDown();
        });
        latch.await(WAIT_SECONDS, TimeUnit.SECONDS);
        if (failed.get() != null) {
            throw new AssertionError(failed.get());
        }
    }

    private static void expect(Object wanted, Object found) {
        if (!String.valueOf(wanted).equals(String.valueOf(found))) {
            throw new AssertionError("expected " + wanted + ", found " + found);
        }
    }

    private void check(String name, Step step) throws Exception {
        String result;
        try {
            step.run();
            result = "MATRIX PASS " + name;
        } catch (Throwable problem) {
            result = "MATRIX FAIL " + name + ": " + problem;
            network(true);
        }
        Log.i(TAG, result);
        String line = result;
        runOnUiThread(() -> status.append(line + "\n"));
    }
}
