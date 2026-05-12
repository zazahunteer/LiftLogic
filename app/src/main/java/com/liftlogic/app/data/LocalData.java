package com.liftlogic.app.data;

import android.content.Context;

import java.io.File;

/** Everything one account keeps on the phone, in one place, so the deletion can not forget a file. */
final class LocalData {

    private LocalData() {
    }

    /** Removes the files of this account only. Another account on the same phone keeps its own. */
    static void erase(Context context, String uid) {
        ProfilePhotoStore.deleteOf(context, uid);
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
