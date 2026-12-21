package com.liftlogic.app.data;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * Sign in, sign up and sign out with Firebase Authentication.
 * Firebase keeps the passwords, the app never stores them.
 */
public class AuthRepository {

    private final FirebaseAuth auth = Backend.auth();

    public boolean isLoggedIn() {
        return auth.getCurrentUser() != null;
    }

    /** The id of the signed-in user, or null when nobody is signed in. */
    public String uid() {
        FirebaseUser user = auth.getCurrentUser();
        return user == null ? null : user.getUid();
    }

    /** The email of the signed-in user, or an empty text. */
    public String email() {
        FirebaseUser user = auth.getCurrentUser();
        return user == null || user.getEmail() == null ? "" : user.getEmail();
    }

    /** True when this account can be opened with the provider: "google.com" or "password". */
    public boolean isLinked(String provider) {
        FirebaseUser user = auth.getCurrentUser();
        return user != null && user.getProviderData().stream()
                .anyMatch(info -> provider.equals(info.getProviderId()));
    }

    public void login(String email, String password, DataCallback<Void> callback) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> callback.onSuccess(null))
                .addOnFailureListener(callback::onError);
    }

    public void register(String email, String password, DataCallback<Void> callback) {
        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> callback.onSuccess(null))
                .addOnFailureListener(callback::onError);
    }

    /** Sends an email with a link to set a new password. */
    public void sendPasswordReset(String email, DataCallback<Void> callback) {
        auth.sendPasswordResetEmail(email)
                .addOnSuccessListener(result -> callback.onSuccess(null))
                .addOnFailureListener(callback::onError);
    }

    /** Linking requires an already authenticated user and preserves their UID. */
    public Task<AuthResult> google(
            AuthCredential credential, boolean link) {
        FirebaseUser user = auth.getCurrentUser();
        if (link) {
            if (user == null) return Tasks.forException(
                    new IllegalStateException("Sign in before linking Google"));
            return user.linkWithCredential(credential);
        }
        return auth.signInWithCredential(credential);
    }

    public void logout() {
        auth.signOut();
    }
}
