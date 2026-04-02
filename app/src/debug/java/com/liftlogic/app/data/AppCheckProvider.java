package com.liftlogic.app.data;

import com.google.firebase.appcheck.AppCheckProviderFactory;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

/**
 * Debug builds use a debug token. The library makes it on the phone and prints it to logcat; it is
 * registered in the Firebase console and never belongs in the code, in git or in a report.
 */
final class AppCheckProvider {

    private AppCheckProvider() {
    }

    static AppCheckProviderFactory factory() {
        return DebugAppCheckProviderFactory.getInstance();
    }
}
