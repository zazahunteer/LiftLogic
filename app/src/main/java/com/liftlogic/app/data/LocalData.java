package com.liftlogic.app.data;

import android.content.Context;

import com.liftlogic.app.data.ai.CredentialStore;
import com.liftlogic.app.data.ai.UserScope;
import com.liftlogic.app.data.body.BodyRepository;

import java.io.File;

/** Everything one account keeps on the phone, in one place, so the deletion can not forget a file. */
final class LocalData {

    private LocalData() {
    }

    /** Removes the files of this account only. Another account on the same phone keeps its own. */
    static void erase(Context context, String uid) {
        String scope = UserScope.of(uid);
        String local = Backend.localScope();
        BodyRepository.signOut();
        context.deleteDatabase("body_" + local + scope + ".db");
        new CredentialStore(context, scope).deleteAll();
        for (String file : new String[]{
                "progress_" + local + uid,
                "rest_" + local + uid,
                "refresh_" + local + uid,
                "import_" + local + uid,
                "liftlogic_insights_" + scope,
                "liftlogic_insights_" + local + scope,
                "liftlogic_ai_" + scope,
                "liftlogic_ai_secrets_" + scope,
                "library_filters"}) {
            context.deleteSharedPreferences(file);
        }
        deleteFolder(new File(context.getFilesDir(), "ai/" + scope));
        ProfilePhotoStore.deleteOf(context, uid);
        CrashReports.erase(context);
        new BackupStore(context, uid).forget();
    }

    private static void deleteFolder(File folder) {
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                deleteFolder(file);
            }
        }
        folder.delete();
    }
}
