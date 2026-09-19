package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;

import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Backend;
import com.liftlogic.app.data.DataCallback;

/**
 * Creates a new account and its first profile.
 */
public class RegisterActivity extends BaseActivity {

    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_NAME_LENGTH = 30;
    private static final long SLOW_LOAD_MILLIS = 20_000;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextInputLayout nameLayout;
    private TextInputLayout emailLayout;
    private TextInputLayout passwordLayout;
    private EditText name;
    private EditText email;
    private EditText password;
    private Button create;

    private boolean authBusy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        SystemBars.padScreen(findViewById(R.id.scroll));
        nameLayout = FieldErrors.clearing(findViewById(R.id.nameLayout));
        emailLayout = FieldErrors.clearing(findViewById(R.id.emailLayout));
        passwordLayout = FieldErrors.clearing(findViewById(R.id.passwordLayout));
        name = findViewById(R.id.name);
        email = findViewById(R.id.email);
        password = findViewById(R.id.password);
        create = findViewById(R.id.create);
        GoogleAuthFlow googleFlow = new GoogleAuthFlow(this, new GoogleAuthFlow.Ui() {
            public void busy(boolean value) {
                setBusy(value);
            }

            public void notice(int message) {
                ((TextView) findViewById(R.id.authNotice)).setText(message);
            }
        });
        findViewById(R.id.google).setOnClickListener(v -> {
            if (!authBusy && canSignIn()) {
                googleFlow.start(false);
            }
        });

        password.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_DONE) {
                register();
                return true;
            }
            return false;
        });
        create.setOnClickListener(view -> register());
        findViewById(R.id.toLogin).setOnClickListener(view -> finish());
    }

    private void register() {
        if (authBusy) {
            return;
        }
        String nameText = name.getText().toString().trim();
        String emailText = email.getText().toString().trim();
        String passwordText = password.getText().toString();

        boolean nameOk = !nameText.isEmpty() && nameText.length() <= MAX_NAME_LENGTH;
        boolean emailOk = Patterns.EMAIL_ADDRESS.matcher(emailText).matches();
        boolean passwordOk = passwordText.length() >= MIN_PASSWORD_LENGTH;

        nameLayout.setError(nameOk ? null : getString(R.string.error_name));
        emailLayout.setError(emailOk ? null : getString(R.string.error_email));
        passwordLayout.setError(passwordOk ? null : getString(R.string.error_password_short));
        if (!nameOk || !emailOk || !passwordOk || !canSignIn()) {
            return;
        }

        setBusy(true);
        AppData data = AppData.get();
        data.auth().register(emailText, passwordText, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (isDestroyed() || isFinishing()) {
                    return;
                }
                loadAndCreateProfile(nameText, emailText);
            }

            @Override
            public void onError(Exception error) {
                if (isDestroyed() || isFinishing()) {
                    return;
                }
                setBusy(false);
                showMessage(ErrorMessages.forAuth(error));
            }
        });
    }

    /** A new account has no data yet. Loading sets up the storage, then the profile is saved. */
    private void loadAndCreateProfile(String nameText, String emailText) {
        AppData data = AppData.get();
        // When the cloud is very slow the button comes back, so the user is not stuck.
        handler.postDelayed(() -> {
            setBusy(false);
            showMessage(R.string.loading_timeout);
        }, SLOW_LOAD_MILLIS);
        data.load(new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (isDestroyed() || isFinishing()) {
                    return;
                }
                handler.removeCallbacksAndMessages(null);
                data.createProfile(nameText, emailText);
                setBusy(false);
                if (!getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
                    return;
                }
                startActivity(FirstPlanActivity.intent(RegisterActivity.this, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            }

            @Override
            public void onError(Exception error) {
                if (isDestroyed() || isFinishing()) {
                    return;
                }
                handler.removeCallbacksAndMessages(null);
                setBusy(false);
                showMessage(R.string.error_loading);
            }
        });
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private final FirebaseAuth.AuthStateListener sessionListener = auth -> {
        if (auth.getCurrentUser() != null && !authBusy && !isFinishing() && !isDestroyed()) {
            startActivity(new Intent(this, SplashActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        }
    };

    @Override
    protected void onStart() {
        super.onStart();
        Backend.auth().addAuthStateListener(sessionListener);
    }

    @Override
    protected void onStop() {
        Backend.auth().removeAuthStateListener(sessionListener);
        super.onStop();
    }

    private void setBusy(boolean busy) {
        if (isDestroyed()) {
            return;
        }
        findViewById(R.id.toLogin).setEnabled(!busy);
        findViewById(R.id.authProgress).setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
        authBusy = busy;
        findViewById(R.id.google).setEnabled(!busy);

        create.setEnabled(!busy);
        create.setText(busy ? R.string.creating_account : R.string.create_account);
    }
}
