package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.FirebaseApp;
import com.liftlogic.app.R;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.Prefs;

/**
 * The first screen. It decides where the user goes: to sign in,
 * to the first setup, or to the main screen.
 *
 * Loading normally takes well under a second, because the data comes from the
 * copy on the phone. When the cloud is slow and nothing is on the phone yet,
 * the screen says so after a while instead of spinning forever.
 */
public class SplashActivity extends AppCompatActivity {

    /** A notification asks for one tab. When the data is in memory it opens without loading again. */
    public static final String ACTION_OPEN_TAB = "com.liftlogic.app.OPEN_TAB";
    private static final long SLOW_LOAD_MILLIS = 12_000;
    /** The data of the phone is usually here sooner. Then this screen is never drawn, and the app opens at once. */
    private static final long HIDDEN_MILLIS = 1_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private View progress;
    private TextView message;
    private Button retry;
    /** Grows with every attempt, so the answer of an old attempt is ignored. */
    private int attempt;
    /** Until this moment the system keeps its own start picture instead of this screen. */
    private long hiddenUntil;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SystemBars.enable(this);
        setContentView(R.layout.activity_splash);
        progress = findViewById(R.id.progress);
        message = findViewById(R.id.message);
        retry = findViewById(R.id.retry);
        retry.setOnClickListener(view -> start());
        hiddenUntil = SystemClock.uptimeMillis() + HIDDEN_MILLIS;
        progress.getViewTreeObserver().addOnPreDrawListener(
                () -> message.getVisibility() == View.VISIBLE || SystemClock.uptimeMillis() >= hiddenUntil);
        start();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void start() {
        // Without google-services.json Firebase is not set up. The app must not
        // crash in that case, it explains what is missing.
        if (FirebaseApp.getApps(this).isEmpty()) {
            showMessage(R.string.setup_needed, false);
            return;
        }
        AppData data = AppData.get();
        if (!data.auth().isLoggedIn()) {
            open(LoginActivity.class);
            if (!new Prefs(this).hadAccount()) {
                startActivity(new Intent(this, RegisterActivity.class));
            }
            return;
        }
        if (ACTION_OPEN_TAB.equals(getIntent().getAction()) && data.isLoaded()) {
            route();
            return;
        }
        final int thisAttempt = ++attempt;
        progress.setVisibility(View.VISIBLE);
        message.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        handler.removeCallbacksAndMessages(null);
        // The attempt goes on: if the answer arrives later the screen still moves on.
        handler.postDelayed(() -> {
            if (thisAttempt == attempt) {
                showMessage(R.string.loading_timeout, true);
            }
        }, SLOW_LOAD_MILLIS);

        data.load(new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (thisAttempt == attempt && !isFinishing()) {
                    handler.removeCallbacksAndMessages(null);
                    route();
                }
            }

            @Override
            public void onError(Exception error) {
                if (thisAttempt == attempt && !isFinishing()) {
                    handler.removeCallbacksAndMessages(null);
                    showMessage(R.string.error_loading, true);
                }
            }
        });
    }

    private void route() {
        AppData data = AppData.get();
        UserProfile profile = data.getProfile();
        if (profile == null) {
            // The account exists but the profile was never saved: create it now.
            String email = data.auth().email();
            String name = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
            data.createProfile(name, email);
            profile = data.getProfile();
        }
        if (profile.getTrainingDays().isEmpty()) {
            startActivity(FirstPlanActivity.intent(this, true));
            finish();
        } else {
            // No equipment inventory is asked for. An account that used to stop here at the gym
            // editor gets the plan that editor would have generated, then goes on to the app.
            if (data.gyms().all().isEmpty() && !profile.hasPlan()) {
                data.plans().regenerate();
            }
            open(MainActivity.class);
        }
    }

    private void open(Class<?> screen) {
        startActivity(new Intent(this, screen).putExtra(MainActivity.EXTRA_TAB,
                getIntent().getIntExtra(MainActivity.EXTRA_TAB, R.id.nav_today))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    private void showMessage(int textResource, boolean canRetry) {
        progress.setVisibility(canRetry && textResource == R.string.loading_timeout ? View.VISIBLE : View.GONE);
        message.setText(textResource);
        message.setVisibility(View.VISIBLE);
        retry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
    }
}
