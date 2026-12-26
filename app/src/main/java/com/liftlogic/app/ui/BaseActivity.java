package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.liftlogic.app.R;
import com.liftlogic.app.background.BackupWorker;
import com.liftlogic.app.background.DailyCheckWorker;
import com.liftlogic.app.background.NetworkMonitor;
import com.liftlogic.app.background.NextWorkoutWidget;
import com.liftlogic.app.background.ReminderScheduler;
import com.liftlogic.app.background.RestTimerService;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.BackupStore;
import com.liftlogic.app.data.Prefs;
import com.liftlogic.app.data.RestStore;
import com.liftlogic.app.data.ai.AiSession;

/**
 * Parent of all screens. It holds what every screen needs:
 * edge to edge drawing, the "you are offline" bar, the toolbar setup and short messages.
 */
public abstract class BaseActivity extends AppCompatActivity implements NetworkMonitor.Listener {

    private NetworkMonitor network;
    /** One message for a lost connection, not one on every screen. */
    private static boolean toldOffline;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLanguage.use(this);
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
        // A sheet or editor that closed after saving hands its one confirmation over.
        Feedback.showPending(this, snackbarAnchor());
    }

    @Override
    protected void onPause() {
        // The latest message belongs to this screen; it must not linger after navigation.
        Feedback.clear();
        super.onPause();
    }

    @Override
    protected void onStop() {
        network.stop();
        // The home screen may be next: the plan, the language or the account may have changed here.
        NextWorkoutWidget.refresh(this);
        super.onStop();
    }

    /** A system event: the internet connection appeared or disappeared. */
    @Override
    public void onNetworkChanged(boolean online) {
        if (online) {
            AppData.get().syncPendingWorkouts();
            AppData.get().refreshAgain();
        }
        if (!online && !toldOffline) {
            if (AppData.get().auth().isLoggedIn()) {
                showFeedback(Feedback.Kind.LOCAL, getString(R.string.offline_message), 0, null);
            } else {
                showMessage(R.string.offline_signed_out);
            }
        }
        toldOffline = !online;
    }

    /** Says at once that signing in needs the internet, instead of a request that cannot arrive. */
    protected final boolean canSignIn() {
        if (!isOnline()) {
            showMessage(R.string.offline_signed_out);
        }
        return isOnline();
    }

    protected boolean isOnline() {
        return network != null && network.isOnline();
    }

    /** Asks for notifications when a feature needs them. */
    protected final NotificationAccess notifications = new NotificationAccess(this);

    /**
     * Closes the account and its background work, then opens the sign in screen. What exists only on
     * this phone (the photo, workouts that were not sent yet) stays in files of this account alone.
     */
    protected void signOut() {
        stopBackgroundWork();
        AppData.get().auth().logout();
        openSignIn();
    }

    /** The timer, the daily check and the weekly copy of this user. The folder of the copies is forgotten. */
    protected final void stopBackgroundWork() {
        new RestStore(this).clear();
        stopService(new Intent(this, RestTimerService.class));
        DailyCheckWorker.cancel(this);
        BackupWorker.cancel(this);
        BackupStore copies = BackupStore.ofUser(this);
        if (copies != null) {
            copies.forget();
        }
    }

    /** The last part of leaving an account, when nobody is signed in any more. */
    protected final void openSignIn() {
        new Prefs(this).clear();
        ReminderScheduler.scheduleNext(this);
        // The AI session of this account is closed; its encrypted key and chat stay only in its own files.
        AiSession.signOut();
        GoogleAuthFlow.clear(getApplicationContext());
        AppData.get().clear();
        startActivity(new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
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
        startActivity(new Intent(this, SplashActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, getIntent().getIntExtra(MainActivity.EXTRA_TAB, R.id.nav_today))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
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

    /** Keeps a bar at the bottom of the screen above the navigation bar of the phone. */
    protected void padBottom(int viewId) {
        View view = findViewById(viewId);
        if (view != null) {
            SystemBars.padBottom(view);
        }
    }

    /** The same, but the keyboard pushes the bar up when it opens. */
    protected void padBottomWithKeyboard(int viewId) {
        View view = findViewById(viewId);
        if (view != null) {
            SystemBars.padBottomWithKeyboard(view);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    /** A bar at the bottom of the screen that messages must not cover (for example a text field), or null. */
    protected View snackbarAnchor() {
        return null;
    }

    protected void showMessage(int textResource) {
        showMessage(getString(textResource));
    }

    protected void showMessage(String text) {
        Feedback.show(this, snackbarAnchor(), Feedback.Kind.INFO, text, 0, null);
    }

    /** Something deleted on another screen came back: a screen that lists it draws itself again. */
    void onRestored() {
    }

    /** A committed result: one icon, the words and an optional truthful action. */
    protected void showFeedback(Feedback.Kind kind, String text, int action, Runnable onAction) {
        Feedback.show(this, snackbarAnchor(), kind, text, action, onAction);
    }
}
