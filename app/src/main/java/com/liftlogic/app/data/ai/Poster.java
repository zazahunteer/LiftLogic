package com.liftlogic.app.data.ai;

/**
 * Runs code on the main thread, now or later. On the phone it is a Handler;
 * in the tests it runs the code at once, so the logic can be checked without
 * Android.
 */
public interface Poster {

    void post(Runnable task);

    void postDelayed(Runnable task, long delayMillis);

    /** Removes a task posted with {@link #postDelayed}, if it did not run yet. */
    void cancel(Runnable task);
}
