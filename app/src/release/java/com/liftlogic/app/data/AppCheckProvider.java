package com.liftlogic.app.data;

import com.google.firebase.appcheck.AppCheckProviderFactory;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/** Release builds prove with Play Integrity that they are the real app. */
final class AppCheckProvider {

    private AppCheckProvider() {
    }

    static AppCheckProviderFactory factory() {
        return PlayIntegrityAppCheckProviderFactory.getInstance();
    }
}
