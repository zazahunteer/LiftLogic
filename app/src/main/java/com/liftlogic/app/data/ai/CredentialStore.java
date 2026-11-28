package com.liftlogic.app.data.ai;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Keeps the user's own API keys on the phone, encrypted.
 *
 * <ul>
 * <li>Each user has an AES-256 key in the Android Keystore. The key can not
 *     be read out of the Keystore, not even by the app; it only encrypts and
 *     decrypts (AES-GCM, a new random IV every time).</li>
 * <li>Only the encrypted text is stored, in a private file of this user.
 *     A copy of the file is useless on another phone, because the Keystore key
 *     does not leave this phone. The app also has backups switched off.</li>
 * <li>Keys are never sent to Firestore, never logged and never shown again
 *     after saving (the screen shows only the last 4 characters).</li>
 * </ul>
 * The Jetpack library for this (EncryptedSharedPreferences) is deprecated,
 * so the Keystore is used directly.
 * Based on the Android Keystore system guide (developer.android.com/privacy-and-security/keystore).
 */
public class CredentialStore {

    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int TAG_BITS = 128;

    private final SharedPreferences file;
    private final String alias;

    public CredentialStore(Context context, String scope) {
        this.file = context.getApplicationContext()
                .getSharedPreferences("liftlogic_ai_secrets_" + scope, Context.MODE_PRIVATE);
        this.alias = "liftlogic_ai_" + scope;
    }

    public void save(AiProviderType provider, String apiKey) throws Exception {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey());
        byte[] encrypted = cipher.doFinal(apiKey.getBytes(StandardCharsets.UTF_8));
        String value = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
        file.edit().putString(provider.name(), value).apply();
    }

    /** The key, or null when there is none or it can not be decrypted any more. */
    public String load(AiProviderType provider) {
        String value = file.getString(provider.name(), null);
        if (value == null) {
            return null;
        }
        try {
            String[] parts = value.split(":");
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey(),
                    new GCMParameterSpec(TAG_BITS, Base64.decode(parts[0], Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception unreadable) {
            // For example the Keystore key was removed with the screen lock. The key must be entered again.
            delete(provider);
            return null;
        }
    }

    public boolean has(AiProviderType provider) {
        return file.contains(provider.name());
    }

    /** The last 4 characters, so the user can recognise the key without seeing it. */
    public String hint(AiProviderType provider) {
        String key = load(provider);
        return key == null || key.length() < 8 ? null : "…" + key.substring(key.length() - 4);
    }

    public void delete(AiProviderType provider) {
        file.edit().remove(provider.name()).apply();
    }

    /** Removes every key of this user and the Keystore key that protected them. */
    @SuppressLint("ApplySharedPref")
    public void deleteAll() {
        // At once: a later write would bring the file back after the account was deleted.
        file.edit().clear().commit();
        try {
            KeyStore store = KeyStore.getInstance(KEYSTORE);
            store.load(null);
            store.deleteEntry(alias);
        } catch (Exception alreadyGone) {
            // Nothing to remove.
        }
    }

    private SecretKey secretKey() throws Exception {
        KeyStore store = KeyStore.getInstance(KEYSTORE);
        store.load(null);
        KeyStore.Entry entry = store.getEntry(alias, null);
        if (entry instanceof KeyStore.SecretKeyEntry) {
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }
}
