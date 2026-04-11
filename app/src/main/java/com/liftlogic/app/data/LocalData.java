package com.liftlogic.app.data;

import java.io.File;

/** Everything one account keeps on the phone, in one place, so the deletion can not forget a file. */
final class LocalData {

    private LocalData() {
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
