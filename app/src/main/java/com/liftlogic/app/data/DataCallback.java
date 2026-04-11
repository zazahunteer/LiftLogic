package com.liftlogic.app.data;

/**
 * The answer of an operation that takes time, like reading from the cloud.
 * Exactly one of the two methods is called, on the main thread.
 */
public interface DataCallback<T> {

    void onSuccess(T result);

    void onError(Exception error);
}
