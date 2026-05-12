package com.liftlogic.app.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.nio.charset.StandardCharsets;

/**
 * Keeps the profile photo as a small file inside the private folder of the app.
 * The photo never leaves the phone.
 * <p>
 */
public final class ProfilePhotoStore {

    private static final String FILE_NAME = "profile_photo.jpg";

    /** The file that was read last and its picture. Every screen shows the photo, the disk is asked once. */
    private static String loadedName;
    private static Bitmap loaded;

    private ProfilePhotoStore() {
    }

    private static String fileName(Context context) {
        String uid = AppData.get().auth().uid();
        if (uid == null) {
            return "signed_out_photo.jpg";
        }
        String name = nameOf(uid);
        FirebaseUser original =
                FirebaseAuth.getInstance().getCurrentUser();
        File legacy = new File(context.getFilesDir(), FILE_NAME), target = new File(context.getFilesDir(), name);
        if (!Backend.emulated() && original != null && uid.equals(original.getUid()) && legacy.exists()
                && !target.exists()) {
            legacy.renameTo(target);
        }
        return name;
    }

    /** The saved photo, or null when there is none. */
    public static synchronized Bitmap load(Context context) {
        String uid = AppData.get().auth().uid();
        if (uid != null && nameOf(uid).equals(loadedName)) {
            return loaded;
        }
        String name = fileName(context);
        File file = new File(context.getFilesDir(), name);
        loaded = file.exists() ? BitmapFactory.decodeFile(file.getPath()) : null;
        loadedName = name;
        return loaded;
    }

    public static synchronized void delete(Context context) {
        loadedName = null;
        context.deleteFile(fileName(context));
    }

    /** The photo of an account that may be signed out already. */
    static synchronized void deleteOf(Context context, String uid) {
        loadedName = null;
        context.deleteFile(nameOf(uid));
    }

    private static String nameOf(String uid) {
        return "profile_photo_" + Backend.localScope() + Base64.encodeToString(
                uid.getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE | Base64.NO_WRAP) + ".jpg";
    }
}
