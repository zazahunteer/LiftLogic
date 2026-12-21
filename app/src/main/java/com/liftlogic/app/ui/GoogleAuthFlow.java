package com.liftlogic.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.MutableContextWrapper;
import android.os.CancellationSignal;

import androidx.core.content.ContextCompat;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException;
import androidx.credentials.exceptions.GetCredentialUnsupportedException;
import androidx.credentials.exceptions.NoCredentialException;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.gms.tasks.Task;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserInfo;
import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Backend;

import java.lang.ref.WeakReference;
import java.util.function.Consumer;

/** Explicit button flow. Tokens are handed only to Firebase for validation. */
public final class GoogleAuthFlow implements DefaultLifecycleObserver {
    public interface Ui {
        void busy(boolean value);

        void notice(int message);
    }

    private final BaseActivity activity;
    private final Ui ui;
    private final CancellationSignal cancellation = new CancellationSignal();
    private boolean running;
    private boolean destroyed;

    public GoogleAuthFlow(BaseActivity activity, Ui ui) {
        this.activity = activity;
        this.ui = ui;
        activity.getLifecycle().addObserver(this);
    }

    private Consumer<AuthCredential> confirmation;

    /** Asks the owner of the open account to choose the Google account again. Nobody is signed in or linked. */
    public void confirm(Consumer<AuthCredential> chosen) {
        confirmation = chosen;
        start(true);
    }

    /**
     * The id of the web client, or 0. The Google Services plugin adds this text only when the Firebase
     * project has a sign-in client, so R.string.default_web_client_id does not exist in every build.
     */
    @SuppressLint("DiscouragedApi")
    private int webClientId() {
        return activity.getResources().getIdentifier("default_web_client_id", "string", activity.getPackageName());
    }

    public void start(boolean link) {
        if (running || destroyed) {
            return;
        }
        FirebaseUser existing = Backend.auth().getCurrentUser();
        if (existing != null && !link) {
            activity.startActivity(new Intent(activity, SplashActivity.class).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            return;
        }
        if (link && existing != null && confirmation == null) {
            for (UserInfo provider : existing.getProviderData()) {
                if (GoogleAuthProvider.PROVIDER_ID.equals(provider.getProviderId())) {
                    ui.notice(R.string.google_linked);
                    return;
                }
            }
        }
        int id = webClientId();
        if (id == 0 || activity.getString(id).isEmpty()) {
            ui.notice(R.string.google_config);
            return;
        }
        running = true;
        ui.busy(true);
        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(new GetSignInWithGoogleOption.Builder(activity.getString(id)).build()).build();
        CredentialManager.create(activity).getCredentialAsync(new MutableContextWrapper(activity), request,
                cancellation, ContextCompat.getMainExecutor(activity),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        if (destroyed) {
                            return;
                        }
                        Credential credential = response.getCredential();
                        if (!(credential instanceof CustomCredential) ||
                                !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
                            finish(R.string.google_invalid);
                            return;
                        }
                        try {
                            String token = GoogleIdTokenCredential.createFrom(credential.getData()).getIdToken();
                            AuthCredential firebaseCredential = GoogleAuthProvider.getCredential(token, null);
                            if (confirmation != null) {
                                finish(0);
                                confirmation.accept(firebaseCredential);
                                return;
                            }
                            FirebaseAuth auth = Backend.auth();
                            FirebaseUser user = auth.getCurrentUser();
                            if (link && user == null) {
                                finish(R.string.google_failed);
                                return;
                            }
                            Task<AuthResult> task =
                                    AppData.get().auth().google(firebaseCredential, link);
                            WeakReference<GoogleAuthFlow> owner =
                                    new WeakReference<>(GoogleAuthFlow.this);
                            task.addOnCompleteListener(ContextCompat.getMainExecutor(activity), result -> {
                                GoogleAuthFlow flow = owner.get();
                                if (flow != null) {
                                    flow.firebaseResult(result, link);
                                }
                            });
                        } catch (Exception error) {
                            finish(R.string.google_invalid);
                        }
                    }

                    @Override
                    public void onError(GetCredentialException error) {
                        if (destroyed) {
                            return;
                        }
                        if (error instanceof GetCredentialCancellationException) {
                            finish(0);
                        } else if (error instanceof NoCredentialException
                                || error instanceof GetCredentialProviderConfigurationException
                                || error instanceof GetCredentialUnsupportedException) {
                            finish(R.string.google_unavailable);
                        } else {
                            finish(R.string.google_failed);
                        }
                    }
                });
    }

    private void firebaseResult(Task<AuthResult> result, boolean link) {
        if (destroyed) {
            return;
        }
        if (!result.isSuccessful()) {
            running = false;
            ui.busy(false);
            if (result.getException() instanceof FirebaseAuthUserCollisionException) {
                ui.notice(R.string.google_collision);
            } else if (result.getException() instanceof FirebaseAuthInvalidCredentialsException) {
                ui.notice(R.string.google_config);
            } else if (result.getException() instanceof FirebaseAuthException && "ERROR_OPERATION_NOT_ALLOWED".equals(
                    ((FirebaseAuthException) result.getException()).getErrorCode())) {
                ui.notice(R.string.google_config);
            } else {
                activity.showMessage(ErrorMessages.forAuth(result.getException()));
            }
            return;
        }
        running = false;
        ui.busy(false);
        if (link) {
            ui.notice(R.string.google_linked);
        } else if (activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
            activity.startActivity(new Intent(activity, SplashActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        }
    }

    private void finish(int message) {
        running = false;
        ui.busy(false);
        if (message != 0) {
            ui.notice(message);
        }
    }

    @Override
    public void onDestroy(LifecycleOwner owner) {
        close();
    }

    public void close() {
        destroyed = true;
        cancellation.cancel();
        activity.getLifecycle().removeObserver(this);
    }

    public static void clear(Context context) {
        CredentialManager.create(context).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                new CancellationSignal(), ContextCompat.getMainExecutor(context),
                new CredentialManagerCallback<Void, ClearCredentialException>() {
                    @Override
                    public void onResult(Void result) {
                    }

                    @Override
                    public void onError(ClearCredentialException error) {
                    }
                });
    }
}
