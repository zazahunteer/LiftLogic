package com.liftlogic.app.data;

import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.engine.RecentRefresh;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Reads the workouts that can have changed on another phone. Usually these are the newest ones; the older
 * ones are only counted, which costs one read instead of hundreds. See {@link RecentRefresh}.
 */
final class WorkoutRefresh {
    private static final int NEWEST = 30;

    /** The history as the server has it now. */
    static final class Answer {
        final List<Workout> workouts;
        /** The whole history was read, not only the newest part. */
        final boolean all;

        private Answer(List<Workout> workouts, boolean all) {
            this.workouts = workouts;
            this.all = all;
        }
    }

    private WorkoutRefresh() {
    }

    /** @param known the workouts of this phone */
    static void read(WorkoutRepository server, List<Workout> known, boolean all, DataCallback<Answer> callback) {
        if (all) {
            readAll(server, callback);
            return;
        }
        server.loadRecent(NEWEST, Source.SERVER, then(callback, fresh -> {
            if (fresh.size() < NEWEST) {
                callback.onSuccess(new Answer(fresh, false));
                return;
            }
            List<Workout> joined = RecentRefresh.join(fresh, known, NEWEST);
            int sent = 0;
            Set<String> waiting = LocalWorkoutJournal.waitingIds();
            for (Workout workout : joined) {
                sent += waiting.contains(workout.getId()) ? 0 : 1;
            }
            int inCloud = sent;
            server.count(then(callback, count -> {
                if (RecentRefresh.agrees(inCloud, waiting.size(), count)) {
                    callback.onSuccess(new Answer(joined, false));
                } else {
                    readAll(server, callback);
                }
            }));
        }));
    }

    private static void readAll(WorkoutRepository server, DataCallback<Answer> callback) {
        server.loadRecent(DataSync.FIRST_WORKOUTS, Source.SERVER, then(callback, newest -> {
            List<Workout> history = new ArrayList<>(newest);
            older(server, history, Source.SERVER, then(callback, done -> callback.onSuccess(new Answer(history, true))));
        }));
    }

    /**
     * Adds everything that is older than the end of this history, page after page, so that a history of
     * many years never comes as one huge answer.
     */
    static void older(WorkoutRepository from, List<Workout> history, Source source, DataCallback<Void> callback) {
        if (history.size() < DataSync.FIRST_WORKOUTS) {
            callback.onSuccess(null);
            return;
        }
        long end = history.get(history.size() - 1).getDateMillis();
        from.loadUpTo(end, DataSync.FIRST_WORKOUTS, source, then(callback, page -> {
            if (RecentRefresh.addPage(history, page) == 0 || page.size() < DataSync.FIRST_WORKOUTS) {
                callback.onSuccess(null);
            } else {
                older(from, history, source, callback);
            }
        }));
    }

    private interface Next<T> {
        void got(T result);
    }

    /** One step on the way to the answer. Its failure is the failure of the whole. */
    private static <T> DataCallback<T> then(DataCallback<?> whole, Next<T> next) {
        return new DataCallback<T>() {
            @Override
            public void onSuccess(T result) {
                next.got(result);
            }

            @Override
            public void onError(Exception error) {
                whole.onError(error);
            }
        };
    }
}
