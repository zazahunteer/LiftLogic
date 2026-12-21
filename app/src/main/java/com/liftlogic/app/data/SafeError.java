package com.liftlogic.app.data;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * The copy of an error that may leave the phone: its kind, its place in the code and its causes. The message
 * stays here, because it can hold the path of an account or something the user typed.
 */
final class SafeError extends Throwable {

    private SafeError(Throwable error, Throwable cause) {
        super(error.getClass().getName(), cause);
        setStackTrace(error.getStackTrace());
    }

    static Throwable of(Throwable error) {
        return copy(error, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /** @param seen the errors of this chain that are copied already: a chain can lead back to its start */
    private static Throwable copy(Throwable error, Set<Throwable> seen) {
        return error == null || !seen.add(error) ? null : new SafeError(error, copy(error.getCause(), seen));
    }

    /** The kind of the error, without the name of this copy in front of it. */
    @Override
    public String toString() {
        return getMessage();
    }
}
