package com.liftlogic.app.core.health;

/**
 * What the Connections screen may say about one source. A given permission is not data: "working" is only
 * said when something really arrived.
 */
public enum ConnectionState {
    NEEDS_ANDROID_14, NOT_CONNECTED, WAITING, WORKING;

    /**
     * @param supported   this phone has Health Connect built in
     * @param connected   the user turned the source on and Android still allows it
     * @param lastMillis  the time of the newest value that arrived, or 0 when nothing did
     */
    public static ConnectionState of(boolean supported, boolean connected, long lastMillis) {
        if (!supported) {
            return NEEDS_ANDROID_14;
        }
        if (!connected) {
            return NOT_CONNECTED;
        }
        return lastMillis > 0 ? WORKING : WAITING;
    }
}
