package com.liftlogic.app.ui;

import android.os.Bundle;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.liftlogic.app.R;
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

    /**
     * Android can close the app in the background and later reopen a screen
     * with empty memory. In that case the screen sends the user through the
     * start screen, which loads the data again.
     *
     * @return false when the screen must stop its setup
     */
    protected boolean requireData() {
        if (AppData.get().isLoaded()) {
            return true;
        }
        finish();
        return false;
    }

    /** The toolbar of a screen that is not a tab. It sits under the status bar. */
    protected void setUpToolbar(int titleResource, boolean showBack) {
        Toolbar toolbar = findViewById(R.id.toolbar);
        SystemBars.padTop(toolbar);
        setSupportActionBar(toolbar);
        ActionBar bar = getSupportActionBar();
        if (bar != null) {
            bar.setTitle(titleResource);
            // TalkBack says this name when the screen opens.
            setTitle(titleResource);
            bar.setDisplayHomeAsUpEnabled(showBack);
            bar.setHomeAsUpIndicator(R.drawable.ic_arrow_back);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}
