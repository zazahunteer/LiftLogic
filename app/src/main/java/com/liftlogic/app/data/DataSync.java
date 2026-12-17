package com.liftlogic.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.engine.RecentRefresh;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Brings the data of the account into {@link AppData}.
 * <p>
 * Loading is in two steps. First the copy that Firestore keeps on the phone:
 * it answers at once, so the app opens without waiting for the network.
 * Then the server copy is fetched quietly and joined with what is on the phone.
 */
final class DataSync {
    /** The app opens with these. The older ones follow while it is already in use. */
    static final int FIRST_WORKOUTS = 300;
    private static final int DAYS_TO_LOAD = 120;
    /** The days that another phone can still have changed since the last start. */
    private static final int RECENT_DAYS = 14;
    /** The app came back to the screen after this time: another phone may have been used. */
    private static final long OLD_MILLIS = 30 * 60_000;
    private static final String LAST_FULL = "last_full";
    /** How many workouts there were when this phone and the server agreed the last time. */
    private static final String CONFIRMED = "confirmed_workouts";
    /** Writes come one after another only while the user is typing, so a few tries are enough. */
    private static final int REFRESH_TRIES = 5;

    private final AppData data;
    private Stores stores;
    private boolean loaded;
    private AppData.SyncState state = AppData.SyncState.SYNCED;
    /** Every workout of the account is in memory. */
    private boolean whole;
    /** Grows with every write. A server answer that was asked for before a write is not applied, but asked for again. */
    private int writes;
    /** The part of {@link #writes} that touched workouts. */
    private int workoutWrites;
    /** Open screens that edit parts of the plan. The plan is not exchanged under an open dialog. */
    private int editors;
    /** When the server answered the last time, by the clock that does not jump. */
    private long refreshedAt;

    DataSync(AppData data) {
        this.data = data;
    }

    boolean isLoaded() {
        return loaded;
    }

    AppData.SyncState state() {
        return state;
    }

    boolean hasWholeHistory() {
        return whole;
    }

    void changed() {
        writes++;
    }

    void workoutChanged() {
        writes++;
        workoutWrites++;
    }

    void signOut() {
        stores = null;
        loaded = false;
        whole = false;
        state = AppData.SyncState.SYNCED;
    }

    /** Loads the profile, the gyms, the workouts and the days: from the phone when possible, else from the cloud. */
    void load(Stores newStores, DataCallback<Void> callback) {
        stores = newStores;
        new Loading(Source.CACHE, callback).start();
    }

    /**
     * One answer of the cloud or of its copy on the phone. It is dropped when the user signed out in the
     * meantime: the data of one account must never land in another one.
     */
    private abstract class Answer<T> implements DataCallback<T> {
        private final Stores asked = stores;

        abstract void got(T result);

        abstract void failed(Exception error);

        @Override
        public final void onSuccess(T result) {
            if (asked == stores) {
                got(result);
            }
        }

        @Override
        public final void onError(Exception error) {
            if (asked == stores) {
                failed(error);
            }
        }
    }

    /**
     * The first loading from one source. The four parts are asked for at the same time, and the app opens
     * when all of them are here. A day that cannot be read does not block the app: the days start empty.
     */
    private final class Loading {
        private final Source source;
        private final DataCallback<Void> callback;
        private UserProfile profile;
        private List<Gym> gyms;
        private List<Workout> workouts;
        private List<DayLog> days = Collections.emptyList();
        private int waiting = 4;
        private boolean failed;

        Loading(Source source, DataCallback<Void> callback) {
            this.source = source;
            this.callback = callback;
        }

        void start() {
            stores.users.loadProfile(source, new Part<>(true, result -> profile = result));
            stores.users.loadGyms(source, new Part<>(true, result -> gyms = result));
            stores.workouts.loadRecent(FIRST_WORKOUTS, source, new Part<>(true, result -> workouts = result));
            stores.days.loadRecent(DAYS_TO_LOAD, source, new Part<>(false, result -> days = result));
        }

        private final class Part<T> extends Answer<T> {
            private final boolean needed;
            private final Consumer<T> keep;

            Part(boolean needed, Consumer<T> keep) {
                this.needed = needed;
                this.keep = keep;
            }

            @Override
            void got(T result) {
                keep.accept(result);
                arrived();
            }

            @Override
            void failed(Exception error) {
                if (needed) {
                    giveUp(error);
                } else {
                    arrived();
                }
            }
        }

        private void arrived() {
            waiting--;
            if (waiting > 0 || failed) {
                return;
            }
            boolean onPhone = source == Source.CACHE;
            if (onPhone && profile == null) {
                // Nothing on the phone yet: a new account or a fresh install.
                giveUp(null);
                return;
            }
            data.setProfile(profile);
            takeGyms(gyms);
            data.getWorkouts().clear();
            data.getWorkouts().addAll(LocalWorkoutJournal.merge(workouts));
            stores.workouts.replayPending();
            takeDays(days);
            loaded = true;
            whole = workouts.size() < FIRST_WORKOUTS;
            if (onPhone || !whole) {
                state = AppData.SyncState.REFRESHING;
            }
            callback.onSuccess(null);
            if (!whole) {
                addOlder(workouts, onPhone);
            } else if (onPhone) {
                refreshFromServer();
            }
        }

        private void giveUp(Exception error) {
            if (failed) {
                return;
            }
            failed = true;
            if (source == Source.CACHE) {
                new Loading(Source.DEFAULT, callback).start();
            } else {
                callback.onError(error);
            }
        }
    }

    /**
     * The app is already open with the newest workouts, now the older ones follow.
     *
     * @param newest the answer itself. The list on the screen may end with an old workout that waits to be
     *               sent, and everything before it would be missed.
     */
    private void addOlder(List<Workout> newest, boolean onPhone) {
        List<Workout> history = new ArrayList<>(newest);
        Source source = onPhone ? Source.CACHE : Source.SERVER;
        WorkoutRefresh.older(stores.workouts, history, source, new Fresh<Void>() {
            @Override
            void got(Void done) {
                data.addOlderWorkouts(history);
                if (onPhone) {
                    whole = RecentRefresh.isWhole(history.size(), FIRST_WORKOUTS, times().getInt(CONFIRMED, 0));
                    refreshFromServer();
                } else {
                    confirmWhole(true);
                    finishRefresh(AppData.SyncState.SYNCED);
                }
            }
        });
    }

    private void takeGyms(List<Gym> result) {
        data.gyms().all().clear();
        data.gyms().all().addAll(result);
        for (Gym gym : result) {
            stores.users.rememberGym(gym);
        }
    }

    private void takeDays(List<DayLog> result) {
        data.days().all().clear();
        for (DayLog day : result) {
            data.days().all().put(day.getEpochDay(), day);
            stores.days.remember(day);
        }
    }

    void beginEditing() {
        editors++;
    }

    void endEditing() {
        editors--;
        if (editors == 0) {
            refreshAgain();
        }
    }

    /**
     * Asks the server again when the last try did not succeed, for example after the internet is back,
     * and when its last answer is old.
     */
    void refreshAgain() {
        boolean old = state == AppData.SyncState.SYNCED
                && SystemClock.elapsedRealtime() - refreshedAt >= OLD_MILLIS;
        if (loaded && stores != null && (state == AppData.SyncState.SAVED_COPY || old)) {
            state = AppData.SyncState.REFRESHING;
            refreshFromServer();
        }
    }

    private void finishRefresh(AppData.SyncState newState) {
        state = newState;
        refreshedAt = SystemClock.elapsedRealtime();
        data.notifyChanged();
    }

    /** One answer of a refresh. Without a network the phone copy is the best there is, and the screens say so. */
    private abstract class Fresh<T> extends Answer<T> {
        @Override
        final void failed(Exception error) {
            finishRefresh(AppData.SyncState.SAVED_COPY);
        }
    }

    /**
     * Brings the changes of other devices. The answer of the server already contains the writes
     * of this phone that are still on their way, and unsent workouts are merged set by set, so
     * nothing typed here is lost. Without a network the phone copy stays.
     */
    private void refreshFromServer() {
        int before = workoutWrites;
        boolean all = RecentRefresh.needsAll(times().getLong(LAST_FULL, 0), System.currentTimeMillis());
        WorkoutRefresh.read(stores.workouts, data.getWorkouts(), all, new Fresh<WorkoutRefresh.Answer>() {
            @Override
            void got(WorkoutRefresh.Answer fresh) {
                refreshTheRest(fresh, before, 1);
            }
        });
    }

    private static SharedPreferences times() {
        return FirebaseApp.getInstance().getApplicationContext().getSharedPreferences(
                "refresh_" + Backend.localScope() + AppData.get().auth().uid(), Context.MODE_PRIVATE);
    }

    /**
     * The workouts are the largest part, so they are read again only when one of them was changed
     * here. The days are read again from the phone: the first answer has already brought them there.
     */
    private void refreshTheRest(WorkoutRefresh.Answer fresh, int workoutsBefore, int attempt) {
        Source ofDays = attempt == 1 ? Source.SERVER : Source.CACHE;
        int before = writes;
        stores.users.loadProfile(Source.SERVER, new Fresh<UserProfile>() {
            @Override
            void got(UserProfile freshProfile) {
                if (freshProfile == null) {
                    finishRefresh(AppData.SyncState.SAVED_COPY);
                    return;
                }
                stores.users.loadGyms(Source.SERVER, new Fresh<List<Gym>>() {
                    @Override
                    void got(List<Gym> freshGyms) {
                        stores.days.loadRecent(fresh.all ? DAYS_TO_LOAD : RECENT_DAYS, ofDays, new Fresh<List<DayLog>>() {
                            @Override
                            void got(List<DayLog> freshDays) {
                                if (editors > 0 || attempt >= REFRESH_TRIES && before != writes) {
                                    finishRefresh(AppData.SyncState.SAVED_COPY);
                                } else if (workoutsBefore != workoutWrites) {
                                    refreshFromServer();
                                } else if (before != writes) {
                                    refreshTheRest(fresh, workoutsBefore, attempt + 1);
                                } else {
                                    new FreshCopy(data, stores).apply(freshProfile, freshGyms, fresh.workouts, freshDays);
                                    confirmWhole(fresh.all);
                                    finishRefresh(AppData.SyncState.SYNCED);
                                }
                            }
                        });
                    }
                });
            }
        });
    }

    /** The server gave all workouts, or counted as many as there are here. */
    private void confirmWhole(boolean allWereRead) {
        whole = true;
        SharedPreferences.Editor edit = times().edit().putInt(CONFIRMED, data.getWorkouts().size());
        if (allWereRead) {
            edit.putLong(LAST_FULL, System.currentTimeMillis());
        }
        edit.apply();
    }
}
