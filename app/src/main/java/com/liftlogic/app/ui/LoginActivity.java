package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Backend;
import com.liftlogic.app.data.DataCallback;

/**
 * Sign in with email and password.
 */
public class LoginActivity extends BaseActivity {

    private TextInputLayout emailLayout;
    private TextInputLayout passwordLayout;
    private EditText email;
    private EditText password;
    private Button login;

    private boolean authBusy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        SystemBars.padScreen(findViewById(R.id.scroll));
        emailLayout = FieldErrors.clearing(findViewById(R.id.emailLayout));
        passwordLayout = FieldErrors.clearing(findViewById(R.id.passwordLayout));
        email = findViewById(R.id.email);
        password = findViewById(R.id.password);
        login = findViewById(R.id.login);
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
                signIn();
                return true;
            }
            return false;
        });
        login.setOnClickListener(view -> signIn());
        findViewById(R.id.forgot).setOnClickListener(view -> resetPassword());
        findViewById(R.id.register).setOnClickListener(view ->
                startActivity(new Intent(this, RegisterActivity.class)));
    }

    private void signIn() {
        if (authBusy) {
            return;
        }
        String emailText = email.getText().toString().trim();
        String passwordText = password.getText().toString();

        boolean emailOk = Patterns.EMAIL_ADDRESS.matcher(emailText).matches();
        emailLayout.setError(emailOk ? null : getString(R.string.error_email));
        passwordLayout.setError(passwordText.isEmpty() ? getString(R.string.error_password_empty) : null);
        if (!emailOk || passwordText.isEmpty() || !canSignIn()) {
            return;
        }

        setBusy(true);
        AppData.get().auth().login(emailText, passwordText, new DataCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (isDestroyed() || isFinishing()) {
                    return;
                }
                setBusy(false);
                if (!getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
                    return;
                }
                // The start screen loads the data and picks the next screen.
                startActivity(new Intent(LoginActivity.this, SplashActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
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

    private void resetPassword() {
        String emailText = email.getText().toString().trim();
        if (!Patterns.EMAIL_ADDRESS.matcher(emailText).matches()) {
            emailLayout.setError(getString(R.string.error_email_for_reset));
            return;
        }
        emailLayout.setError(null);
        if (!canSignIn()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reset_title)
                .setMessage(getString(R.string.reset_message, emailText))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.send, (dialog, which) ->
                        AppData.get().auth().sendPasswordReset(emailText, new DataCallback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                if (isDestroyed() || isFinishing()) {
                                    return;
                                }
                                showMessage(R.string.reset_sent);
                            }

                            @Override
                            public void onError(Exception error) {
                                if (isDestroyed() || isFinishing()) {
                                    return;
                                }
                                showMessage(ErrorMessages.forAuth(error));
                            }
                        }))
                .show();
    }

    /** While the request runs the button is off, so two taps do not send two requests. */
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
        findViewById(R.id.register).setEnabled(!busy);
        findViewById(R.id.forgot).setEnabled(!busy);
        findViewById(R.id.authProgress).setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
        authBusy = busy;
        findViewById(R.id.google).setEnabled(!busy);

        login.setEnabled(!busy);
        login.setText(busy ? R.string.signing_in : R.string.sign_in);
    }
}
