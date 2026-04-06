package com.liftlogic.app.ui;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.liftlogic.app.R;

/**
 * Turns a technical error into a message the user can understand.
 */
public final class ErrorMessages {

    private ErrorMessages() {
    }

    /** @return the string resource that explains a sign in or sign up error */
    public static int forAuth(Exception error) {
        if (error instanceof FirebaseNetworkException) {
            return R.string.error_network;
        }
        if (error instanceof FirebaseTooManyRequestsException) {
            return R.string.error_too_many;
        }
        // Weak password is a kind of "invalid credentials", so it is checked first.
        if (error instanceof FirebaseAuthWeakPasswordException) {
            return R.string.error_weak_password;
        }
        if (error instanceof FirebaseAuthUserCollisionException) {
            return R.string.error_email_taken;
        }
        if (error instanceof FirebaseAuthInvalidCredentialsException
                || error instanceof FirebaseAuthInvalidUserException) {
            return R.string.error_wrong_login;
        }
        return R.string.error_generic;
    }
}
