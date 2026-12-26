package com.liftlogic.app.data;

import com.liftlogic.app.core.engine.RecentRefresh;
import com.liftlogic.app.core.engine.WorkoutMerge;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.ReadinessSnapshot;
import com.liftlogic.app.data.body.BodyRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The data of the signed-in user, kept in memory while the app runs.
 * It is loaded once after sign in. The screens read from here, so they do
 * not ask the cloud again and again, and every change goes through here,
 * so the memory and the cloud always hold the same thing.
 * <p>
 * {@link DataSync} loads the data and brings the changes of other devices. The parts that
 * have their own rules are in {@link PlanStore}, {@link GymStore}, {@link DayStore},
 * {@link StrengthRecords} and {@link HealthMemory}.
 */
public final class AppData {
    private static final AppData INSTANCE = new AppData();

    private UserProfile profile;
    /** Newest first. */
    private final List<Workout> workouts = new ArrayList<>();
    private ReadinessSnapshot readiness = ReadinessSnapshot.empty();
    private final Set<Runnable> observers = new HashSet<>();
    private boolean notifying;

    private final DataSync sync = new DataSync(this);
    private final PlanStore plans = new PlanStore(this);
    private final GymStore gyms = new GymStore(this);
    private final DayStore days = new DayStore(this);
    private final HealthMemory health = new HealthMemory();
    private StrengthRecords strength = new StrengthRecords(null);
    private AuthRepository auth;
    private GroupRepository groups;
    private Stores stores;

    private AppData() {
    }

    public static AppData get() {
        return INSTANCE;
    }

    public void observe(Runnable observer) {
        observers.add(observer);
    }

    public void unobserve(Runnable observer) {
        observers.remove(observer);
    }

    /** Tells the visible screens that the saved data changed. A change made while they redraw is not re-announced. */
    void notifyChanged() {
        if (notifying) {
            return;
        }
        notifying = true;
        try {
            for (Runnable observer : new ArrayList<>(observers)) {
                observer.run();
            }
        } finally {
            notifying = false;
        }
    }

    public AuthRepository auth() {
        if (auth == null) {
            auth = new AuthRepository();
        }
        return auth;
    }

    public GroupRepository groups() {
        if (groups == null) {
            groups = new GroupRepository();
        }
        return groups;
    }

    public PlanStore plans() {
        return plans;
    }

    public GymStore gyms() {
        return gyms;
    }

    public DayStore days() {
        return days;
    }

    public StrengthRecords strength() {
        return strength;
    }

    public HealthMemory health() {
        return health;
    }

    /** The profile and gym documents of the signed-in user, or null when nobody is signed in. */
    UserRepository users() {
        return stores == null ? null : stores.users;
    }

    DayLogRepository dayRepository() {
        return stores.days;
    }

    /** Something was written, so an answer of the server from before it is too old. */
    void changed() {
        sync.changed();
    }

    /** How fresh the data on the screen is. An empty screen means "nothing" only when SYNCED. */
    public enum SyncState {SYNCED, REFRESHING, SAVED_COPY}

    /** Loads everything of the signed-in user: from the phone when possible, else from the cloud. */
    public void load(DataCallback<Void> callback) {
        String uid = auth().uid();
        if (uid == null) {
            callback.onError(new IllegalStateException("Nobody is signed in"));
            return;
        }
        stores = new Stores(uid);
        strength.close();
        strength = new StrengthRecords(new StrengthRecordRepository(uid));
        sync.load(stores, callback);
    }

    public boolean isLoaded() {
        return sync.isLoaded();
    }

    public SyncState syncState() {
        return sync.state();
    }

    /** Asks the server again when the last try did not succeed, for example after the internet is back. */
    public void refreshAgain() {
        sync.refreshAgain();
    }

    /** A screen that edits the plan was opened. Changes of other devices wait until it is closed. */
    public void beginEditing() {
        sync.beginEditing();
    }

    public void endEditing() {
        sync.endEditing();
    }

    /** Every place that receives a profile goes through here, so the user's own exercises are always known. */
    void setProfile(UserProfile newProfile) {
        profile = newProfile;
        if (newProfile != null) {
            stores.users.rememberProfile(newProfile);
        }
        ExerciseCatalog.setCustom(newProfile == null ? null : newProfile.getCustomExercises());
    }

    public UserProfile getProfile() {
        return profile;
    }

    /** Creates the first profile of a new user and saves it. */
    public void createProfile(String name, String email) {
        profile = new UserProfile();
        ExerciseCatalog.setCustom(null);
        profile.setUid(auth().uid());
        profile.setName(name);
        profile.setEmail(email);
        profile.setCreatedAt(System.currentTimeMillis());
        sync.changed();
        stores.users.createProfile(profile);
    }

    public void saveProfile() {
        sync.changed();
        stores.users.saveProfile(profile);
    }

    void ownExercisesChanged() {
        ExerciseCatalog.setCustom(profile.getCustomExercises());
        saveProfile();
    }

    /** All workouts, newest first, with the one in progress. */
    public List<Workout> getWorkouts() {
        return workouts;
    }

    /** Only finished workouts. The progression engine learns from these. */
    public List<Workout> finishedWorkouts() {
        List<Workout> result = new ArrayList<>();
        for (Workout workout : workouts) {
            if (workout.isFinished()) {
                result.add(workout);
            }
        }
        return result;
    }

    /** True while the older workouts are not here yet, so "best ever" can not be claimed. */
    public boolean historyMayBeIncomplete() {
        return !sync.hasWholeHistory();
    }

    /** The older part of the history arrived. What was logged, changed or deleted in the meantime stays as it is. */
    void addOlderWorkouts(List<Workout> history) {
        List<Workout> older = new ArrayList<>(workouts);
        List<String> deleted = LocalWorkoutJournal.deletedIds();
        history.removeIf(workout -> deleted.contains(workout.getId()));
        RecentRefresh.addPage(older, history);
        older.sort(Comparator.comparingLong(Workout::getDateMillis).reversed());
        workouts.clear();
        workouts.addAll(older);
        notifyChanged();
    }

    /** The workout that was started and not finished yet, or null. */
    public Workout activeWorkout() {
        for (Workout workout : workouts) {
            if (!workout.isFinished()) {
                return workout;
            }
        }
        return null;
    }

    /** The exercises of the open workout, or of the next plan day when none is open. */
    public List<String> exercisesOfToday() {
        Workout active = activeWorkout();
        if (active != null) {
            return new ArrayList<>(active.getExerciseOrder());
        }
        List<String> ids = new ArrayList<>();
        DayPlan next = profile == null ? null : profile.nextDay();
        if (next != null) {
            for (PlannedExercise planned : next.getExercises()) {
                ids.add(planned.getExerciseId());
            }
        }
        return ids;
    }

    public String newWorkoutId() {
        return stores.workouts.newId();
    }

    public void syncPendingWorkouts() {
        if (sync.isLoaded() && stores != null) {
            stores.workouts.replayPending();
        }
    }

    public void acceptSyncedWorkout(String owner, Workout merged) {
        if (!Objects.equals(owner, auth().uid())) {
            return;
        }
        // After this the journal forgets the workout, so a server answer from before it is too old.
        sync.workoutChanged();
        int index = indexOfWorkout(merged.getId());
        if (index < 0) {
            return;
        }
        Workout current = workouts.get(index);
        current.setSets(merged.getSets());
        current.setDeletedSetIds(merged.getDeletedSetIds());
        current.setFinished(merged.isFinished());
        current.setFinishedAtMillis(merged.getFinishedAtMillis());
        current.setDurationSeconds(merged.getDurationSeconds());
        current.setResumedAtMillis(merged.getResumedAtMillis());
        current.setSessionRpe(merged.getSessionRpe());
        current.setSessionRpeAtMillis(merged.getSessionRpeAtMillis());
        current.setGymSnapshot(merged.getGymSnapshot());
        current.setPrescriptions(merged.getPrescriptions());
        current.setSubstitutions(merged.getSubstitutions());
        current.setShortMinutes(merged.getShortMinutes());
        notifyChanged();
    }

    /** Saves a new or changed workout, here and in the cloud. The same id is never kept twice. */
    public void saveWorkout(Workout workout) {
        WorkoutMerge.normalize(workout);
        String localVersion = LocalWorkoutJournal.save(workout);
        sync.workoutChanged();
        int index = indexOfWorkout(workout.getId());
        if (index < 0) {
            workouts.add(workout);
        } else if (workouts.get(index) != workout) {
            workouts.set(index, workout);
        }
        workouts.sort(Comparator.comparingLong(Workout::getDateMillis).reversed());
        stores.workouts.queue(workout, localVersion);
        publishGroupStats();
        // A screen that stays open (a retained tab) shows the committed result without a restart.
        notifyChanged();
    }

    public void deleteWorkout(Workout workout) {
        if (!workout.isFinished()) {
            LocalWorkoutJournal.clearRestFor(workout.getId());
        }
        sync.workoutChanged();
        workouts.remove(workout);
        stores.workouts.delete(workout.getId());
        publishGroupStats();
        notifyChanged();
    }

    /**
     * Brings a deleted workout back as a new document. The deletion of the old one may still be on
     * its way to the server and would take a document with the same id away again.
     */
    public void restoreWorkout(Workout workout) {
        workout.setId(newWorkoutId());
        saveWorkout(workout);
    }

    /** Many workouts came or went at once, and the account knows it already. */
    void workoutsExchanged() {
        sync.workoutChanged();
        publishGroupStats();
        notifyChanged();
    }

    int indexOfWorkout(String workoutId) {
        for (int i = 0; i < workouts.size(); i++) {
            if (workouts.get(i).getId().equals(workoutId)) {
                return i;
            }
        }
        return -1;
    }

    /** Sends the numbers of this week to the group, when the user is in one. */
    public void publishGroupStats() {
        if (profile == null || profile.getGroupId() == null) {
            return;
        }
        groups().publish(profile.getGroupId(), groupRow());
    }

    /** The line of this user in the table of a group. */
    public GroupMember groupRow() {
        return GroupMember.of(auth().uid(), profile, workouts, LocalDate.now());
    }

    public ReadinessSnapshot getReadiness() {
        return readiness;
    }

    public void setReadiness(ReadinessSnapshot readiness) {
        this.readiness = readiness;
    }

    /** Forgets everything, used at sign out. */
    public void clear() {
        setProfile(null);
        gyms.all().clear();
        workouts.clear();
        days.all().clear();
        health.clear();
        BodyRepository.signOut();
        readiness = ReadinessSnapshot.empty();
        strength.close();
        sync.signOut();
        stores = null;
        groups = null;
    }
}
