package com.liftlogic.app.data;

import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The data of the signed-in user, kept in memory while the app runs.
 * It is loaded once after sign in. The screens read from here, so they do
 * not ask the cloud again and again, and every change goes through here,
 * so the memory and the cloud always hold the same thing.
 * <p>
 * {@link DataSync} loads the data and brings the changes of other devices. The parts that
 * have their own rules are in {@link PlanStore}, {@link GymStore}, the day store,
 * the strength records and the health memory.
 */
public final class AppData {
    private static final AppData INSTANCE = new AppData();

    private UserProfile profile;
    /** Newest first. */
    private final List<Workout> workouts = new ArrayList<>();
    private final Set<Runnable> observers = new HashSet<>();

    private final DataSync sync = new DataSync(this);
    private final PlanStore plans = new PlanStore(this);
    private final GymStore gyms = new GymStore(this);
    private AuthRepository auth;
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

    public AuthRepository auth() {
        if (auth == null) {
            auth = new AuthRepository();
        }
        return auth;
    }

    public PlanStore plans() {
        return plans;
    }

    public GymStore gyms() {
        return gyms;
    }

    /** The profile and gym documents of the signed-in user, or null when nobody is signed in. */
    UserRepository users() {
        return stores == null ? null : stores.users;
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

    /** Every place that receives a profile goes through here, so the user's own exercises are always known. */
    void setProfile(UserProfile newProfile) {
        profile = newProfile;
        if (newProfile != null) {
            stores.users.rememberProfile(newProfile);
        }
    }

    public UserProfile getProfile() {
        return profile;
    }

    /** Creates the first profile of a new user and saves it. */
    public void createProfile(String name, String email) {
        profile = new UserProfile();
        profile.setName(name);
        sync.changed();
        stores.users.createProfile(profile);
    }

    public void saveProfile() {
        sync.changed();
        stores.users.saveProfile(profile);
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

    /** The workout that was started and not finished yet, or null. */
    public Workout activeWorkout() {
        for (Workout workout : workouts) {
            if (!workout.isFinished()) {
                return workout;
            }
        }
        return null;
    }

    public void syncPendingWorkouts() {
        if (sync.isLoaded() && stores != null) {
            stores.workouts.replayPending();
        }
    }

    int indexOfWorkout(String workoutId) {
        for (int i = 0; i < workouts.size(); i++) {
            if (workouts.get(i).getId().equals(workoutId)) {
                return i;
            }
        }
        return -1;
    }
}
