package com.liftlogic.app.ui;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.liftlogic.app.background.NetworkMonitor;
import com.liftlogic.app.data.AppData;

/**
 * Parent of all screens. It holds what every screen needs:
 * edge to edge drawing, the "you are offline" bar, the toolbar setup and short messages.
 */
public abstract class BaseActivity extends AppCompatActivity implements NetworkMonitor.Listener {

    private NetworkMonitor network;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SystemBars.enable(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        network = new NetworkMonitor(this);
        network.start(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
    }

    @Override
    protected void onStop() {
        network.stop();
        super.onStop();
    }

    /** A system event: the internet connection appeared or disappeared. */
    @Override
    public void onNetworkChanged(boolean online) {
        if (online) {
            AppData.get().syncPendingWorkouts();
            AppData.get().refreshAgain();
        }
    }

    /** Says at once that signing in needs the internet, instead of a request that cannot arrive. */
    protected final boolean canSignIn() {
        return isOnline();
    }

    protected boolean isOnline() {
        return network != null && network.isOnline();
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}
