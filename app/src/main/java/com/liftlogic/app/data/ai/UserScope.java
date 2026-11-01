package com.liftlogic.app.data.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * A short, stable name for one signed-in user, used to keep each user's AI
 * key, settings and chat in separate files on a shared phone. The account id
 * itself is not written into file names.
 */
public final class UserScope {

    private UserScope() {
    }

    public static String of(String uid) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(uid.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                hex.append(String.format("%02x", hash[i]));
            }
            return hex.toString();
        } catch (Exception impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
