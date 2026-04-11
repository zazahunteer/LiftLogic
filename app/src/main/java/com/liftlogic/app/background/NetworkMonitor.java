package com.liftlogic.app.background;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

/**
 * Listens to the system events "internet is back" and "internet is lost".
 * The system reports them on a background thread, so a Handler passes them
 * to the main thread, where the screen may be changed.
 */
public class NetworkMonitor {

    public interface Listener {
        void onNetworkChanged(boolean online);
    }

    private final ConnectivityManager manager;
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private Listener listener;

    private final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(@NonNull Network network) {
            report(true);
        }

        @Override
        public void onLost(@NonNull Network network) {
            report(false);
        }
    };

    public NetworkMonitor(Context context) {
        manager = context.getSystemService(ConnectivityManager.class);
    }

    public void start(Listener listener) {
        this.listener = listener;
        manager.registerDefaultNetworkCallback(callback);
        if (!isOnline()) {
            listener.onNetworkChanged(false);
        }
    }

    public void stop() {
        listener = null;
        mainThread.removeCallbacksAndMessages(null);
        try {
            manager.unregisterNetworkCallback(callback);
        } catch (IllegalArgumentException alreadyRemoved) {
            // The callback was not registered, nothing to remove.
        }
    }

    /** True when the phone has a network with internet right now. */
    public boolean isOnline() {
        Network network = manager.getActiveNetwork();
        NetworkCapabilities capabilities = network == null ? null : manager.getNetworkCapabilities(network);
        return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void report(boolean online) {
        mainThread.post(() -> {
            if (listener != null) {
                listener.onNetworkChanged(online);
            }
        });
    }
}
