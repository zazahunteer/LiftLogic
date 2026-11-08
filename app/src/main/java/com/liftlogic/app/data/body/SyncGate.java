package com.liftlogic.app.data.body;

import java.util.HashSet;
import java.util.Set;

/**
 * Keeps one sync per account and kind running at a time, so opening a screen
 * twice, or a screen and "Sync now" together, never starts a second run that
 * reads the same pages again. Used on the main thread only.
 */
final class SyncGate {

    private static final Set<String> RUNNING = new HashSet<>();

    private SyncGate() {
    }

    static synchronized boolean begin(String key) {
        return RUNNING.add(key);
    }

    static synchronized void end(String key) {
        RUNNING.remove(key);
    }

    static synchronized boolean running(String key) {
        return RUNNING.contains(key);
    }
}
