package com.liftlogic.app.data;

import android.content.Context;
import android.content.pm.ApplicationInfo;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.File;

/** Production always uses the original app. Debug QA uses an isolated named app and local emulators. */
public final class Backend {
    private static FirebaseApp qa;

    public static void init(Context context) {
        if (!FirebaseApp.getApps(context).isEmpty()) {
            // Firebase answers the built-in AI only for apps that pass App Check. While it is
            // not enforced for the database and the login, a missing token changes nothing there.
            FirebaseAppCheck.getInstance()
                    .installAppCheckProviderFactory(AppCheckProvider.factory());
        }
        // The QA build has a made-up project, so it always talks to the local emulators.
        boolean debuggable = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (context.getPackageName().endsWith(".qa")
                || debuggable && new File(context.getFilesDir(), "qa-emulators").exists()) {
            qa = FirebaseApp.initializeApp(context, FirebaseApp.getInstance().getOptions(), "workflow-qa");
            FirebaseAuth.getInstance(qa).useEmulator("10.0.2.2", 9099);
            FirebaseFirestore.getInstance(qa).useEmulator("10.0.2.2", 8080);
        }
    }

    /** Removes the copy of the database on the phone. Every repository made before this must be dropped. */
    static void eraseCache() throws Exception {
        FirebaseFirestore old = db();
        Tasks.await(old.terminate());
        Tasks.await(old.clearPersistence());
        // The next call of db() makes a new one, and that one does not know the emulator yet.
        if (qa != null) {
            db().useEmulator("10.0.2.2", 8080);
        }
    }

    public static String localScope() {
        return qa == null ? "" : "qa_";
    }

    public static boolean emulated() {
        return qa != null;
    }

    public static FirebaseAuth auth() {
        return qa == null ? FirebaseAuth.getInstance() : FirebaseAuth.getInstance(qa);
    }

    public static FirebaseFirestore db() {
        return qa == null ? FirebaseFirestore.getInstance() : FirebaseFirestore.getInstance(qa);
    }
}
