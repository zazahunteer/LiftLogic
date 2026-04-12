package com.liftlogic.app.data;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * Makes objects out of the documents of the cloud. A year of workouts takes a noticeable part of a second,
 * so it happens away from the screen; the answer comes back on the main thread, as before.
 */
final class Reading {
    private static final Executor WORK = Executors.newSingleThreadExecutor();

    private Reading() {
    }

    static <R, T> void answer(Task<R> asked, Function<R, T> convert, DataCallback<T> callback) {
        asked.onSuccessTask(WORK, found -> Tasks.forResult(convert.apply(found)))
                .addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(callback::onError);
    }
}
