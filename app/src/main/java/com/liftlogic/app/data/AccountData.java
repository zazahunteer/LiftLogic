package com.liftlogic.app.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserInfo;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import com.liftlogic.app.core.engine.WorkoutMerge;
import com.liftlogic.app.core.export.AccountFile;
import com.liftlogic.app.core.export.BackupRun;
import com.liftlogic.app.core.export.DataReport;
import com.liftlogic.app.core.export.SetsTable;
import com.liftlogic.app.core.model.CustomExercise;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** The account as a whole: a copy of everything for the user, and the deletion of everything. */
public final class AccountData {
    /** One batch of Firestore holds at most 500 writes. */
    private static final int BATCH = 400;
    private static final long WAIT_SECONDS = 60;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AccountData() {
    }

    /** A file for the user. */
    public static final class Export {
        public final String text;
        /** True without internet: only what this phone has is inside. */
        public final boolean onlyFromPhone;

        Export(String text, boolean onlyFromPhone) {
            this.text = text;
            this.onlyFromPhone = onlyFromPhone;
        }
    }

    /**
     * Calls back when the server has every change that was made up to now. Without internet it
     * waits, so the caller shows its own text until then.
     */
    public static void whenSent(Runnable sent) {
        Backend.db().waitForPendingWrites().addOnSuccessListener(done -> sent.run());
    }

    /** Workouts that are saved on this phone and not in the account yet. */
    public static int workoutsWaiting() {
        return LocalWorkoutJournal.waiting();
    }

    /**
     * Every logged set as a table for Excel or Google Sheets.
     *
     * @param online false takes what is on this phone at once, without waiting for the server
     */
    public static void setsTable(boolean online, DataCallback<Export> callback) {
        String uid = AppData.get().auth().uid();
        run(callback, () -> {
            QuerySnapshot cloud = done(user(uid).collection(UserCollections.WORKOUTS).get(source(online)));
            return new Export(table(workouts(cloud), Collections.emptyList()), cloud.getMetadata().isFromCache());
        });
    }

    /** Every document of the account as one JSON file. */
    public static void everything(boolean online, DataCallback<Export> callback) {
        String uid = AppData.get().auth().uid();
        run(callback, () -> {
            BackupRun.Copy copy = copy(uid, online);
            return new Export(copy.json, copy.onlyFromPhone);
        });
    }

    /** Both files from one read of the account. It waits for the cloud, so not on the main thread. */
    static BackupRun.Copy copy(String uid, boolean online) throws Exception {
        // All reads start together: a slow connection is waited for once and not seven times.
        Task<DocumentSnapshot> profileRead = user(uid).get(source(online));
        Map<String, Task<QuerySnapshot>> reads = new LinkedHashMap<>();
        for (String name : UserCollections.ALL) {
            reads.put(name, user(uid).collection(name).get(source(online)));
        }
        DocumentSnapshot profile = done(profileRead);
        boolean fromCache = profile.getMetadata().isFromCache();
        Map<String, List<Object>> collections = new LinkedHashMap<>();
        List<Workout> workouts = new ArrayList<>();
        for (String name : UserCollections.ALL) {
            QuerySnapshot cloud = done(reads.get(name));
            fromCache |= cloud.getMetadata().isFromCache();
            if (name.equals(UserCollections.WORKOUTS)) {
                // Asked before and after: a set that is logged in between must not make the two files differ.
                Set<String> unsent = LocalWorkoutJournal.waitingIds();
                workouts = workouts(cloud);
                unsent.addAll(LocalWorkoutJournal.waitingIds());
                collections.put(name, withUnsent(cloud, workouts, unsent));
            } else {
                collections.put(name, new ArrayList<>(documents(cloud).values()));
            }
        }
        // Without the open app nobody has told the catalog about the user's own exercises.
        UserProfile owner = profile.toObject(UserProfile.class);
        DataReport report = DataReport.of(workouts);
        return new BackupRun.Copy(AccountFile.write(report, profile.getData(), collections, Instant.now()),
                table(workouts, owner == null ? Collections.emptyList() : owner.getCustomExercises()), report, fromCache);
    }

    private static String table(List<Workout> workouts, List<CustomExercise> own) {
        return SetsTable.write(workouts, id -> {
            Exercise exercise = ExerciseCatalog.byId(id);
            for (CustomExercise written : own) {
                if (exercise == null && id.equals(written.getId())) {
                    return written.getName();
                }
            }
            return exercise == null ? null : exercise.getName();
        }, ZoneId.systemDefault());
    }

    private static List<Workout> workouts(QuerySnapshot cloud) {
        List<Workout> result = new ArrayList<>();
        for (DocumentSnapshot document : cloud.getDocuments()) {
            Workout workout = document.toObject(Workout.class);
            if (workout != null) {
                workout.setId(document.getId());
                WorkoutMerge.normalize(workout);
                result.add(workout);
            }
        }
        return LocalWorkoutJournal.merge(result);
    }

    /** The saved documents, and the newer version of the workouts that were not sent yet. */
    private static List<Object> withUnsent(QuerySnapshot cloud, List<Workout> workouts, Set<String> unsent) {
        Map<String, Object> saved = documents(cloud);
        List<Object> result = new ArrayList<>();
        for (Workout workout : workouts) {
            result.add(unsent.contains(workout.getId()) ? workout : saved.get(workout.getId()));
        }
        return result;
    }

    private static Map<String, Object> documents(QuerySnapshot cloud) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (DocumentSnapshot document : cloud.getDocuments()) {
            Map<String, Object> fields = new HashMap<>(document.getData());
            fields.put("id", document.getId());
            result.put(document.getId(), fields);
        }
        return result;
    }

    /** True when the user signs in with a password and not only with Google. */
    public static boolean hasPassword() {
        FirebaseUser user = Backend.auth().getCurrentUser();
        if (user != null) {
            for (UserInfo provider : user.getProviderData()) {
                if (EmailAuthProvider.PROVIDER_ID.equals(provider.getProviderId())) {
                    return true;
                }
            }
        }
        return false;
    }

    public static AuthCredential password(String password) {
        return EmailAuthProvider.getCredential(AppData.get().auth().email(), password);
    }

    /** Asks the server whether this is really the owner. Nothing is changed yet. */
    public static void confirmOwner(AuthCredential credential, DataCallback<Void> callback) {
        FirebaseUser user = Backend.auth().getCurrentUser();
        run(callback, () -> done(user.reauthenticate(credential)));
    }

    /**
     * Deletes the account after {@link #confirmOwner}. The sign-in goes last: when the connection
     * breaks in the middle, the user can still sign in and delete the rest.
     */
    public static void delete(Context context, DataCallback<Void> callback) {
        Context app = context.getApplicationContext();
        FirebaseUser user = Backend.auth().getCurrentUser();
        String uid = user.getUid();
        String groupId = AppData.get().getProfile() == null ? null : AppData.get().getProfile().getGroupId();
        AppData.get().clear();
        run(callback, () -> {
            GroupRepository groups = new GroupRepository();
            for (Group group : done(groups.ownedBy(uid))) {
                done(groups.deleteGroup(group));
            }
            if (groupId != null) {
                done(groups.leave(groupId, uid));
            }
            // Before the workouts, so one that waits here is not sent into the emptied account.
            LocalWorkoutJournal.erase(uid);
            FirebaseFirestore db = Backend.db();
            for (String name : UserCollections.ALL) {
                empty(db, user(uid).collection(name));
            }
            done(user(uid).delete());
            done(user.delete());
            LocalData.erase(app, uid);
            Backend.eraseCache();
            return null;
        });
    }

    private static void empty(FirebaseFirestore db, Query all) throws Exception {
        while (true) {
            // Asking the server shows a lost connection here, before the next deletion is queued.
            List<DocumentSnapshot> documents = done(all.limit(BATCH).get(Source.SERVER)).getDocuments();
            if (documents.isEmpty()) {
                return;
            }
            WriteBatch batch = db.batch();
            for (DocumentSnapshot document : documents) {
                batch.delete(document.getReference());
            }
            done(batch.commit());
        }
    }

    private static DocumentReference user(String uid) {
        return Backend.db().collection("users").document(uid);
    }

    private static Source source(boolean online) {
        return online ? Source.DEFAULT : Source.CACHE;
    }

    private static <T> T done(Task<T> task) throws Exception {
        try {
            return Tasks.await(task, WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException failed) {
            throw failed.getCause() instanceof Exception ? (Exception) failed.getCause() : failed;
        }
    }

    static <T> void run(DataCallback<T> callback, Callable<T> work) {
        WORKER.execute(() -> {
            try {
                T result = work.call();
                MAIN.post(() -> callback.onSuccess(result));
            } catch (Exception problem) {
                MAIN.post(() -> callback.onError(problem));
            }
        });
    }
}
