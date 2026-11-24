package com.liftlogic.app.data.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.liftlogic.app.data.Backend;

/**
 * Which Gemini model the built-in AI uses. The name can be changed without a new release: the
 * document config/ai in Firestore may hold {"model": "gemini-..."}. Without the document, without
 * internet or with a strange value the app uses the name it was built with.
 */
public final class BuiltInModel {

    /** Stable since September 2026. The older gemini-3.5-flash is only redirected to a newer one. */
    public static final String DEFAULT = "gemini-3.8-flash";

    private static final String FILE = "liftlogic_ai_model";
    private static final String KEY_MODEL = "model";
    private static final String KEY_READ_AT = "read_at";
    private static final long READ_AGAIN_AFTER_MILLIS = 24 * 3600_000L;

    private static volatile String current = DEFAULT;

    private BuiltInModel() {
    }

    public static String current() {
        return current;
    }

    /** Only a Gemini name is accepted, so a typing error in the console can not break the coach. */
    static String choose(String remote) {
        return remote != null && remote.matches("gemini-[a-z0-9][a-z0-9.\\-]{1,60}") ? remote : DEFAULT;
    }

    /** Uses the remembered name now and reads the document at most once a day. */
    public static void refresh(Context context) {
        SharedPreferences saved = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
        current = choose(saved.getString(KEY_MODEL, null));
        long age = System.currentTimeMillis() - saved.getLong(KEY_READ_AT, 0);
        if (age >= 0 && age < READ_AGAIN_AFTER_MILLIS) {
            return;
        }
        Backend.db().collection("config").document("ai").get()
                .addOnSuccessListener(document -> {
                    String model = document.getString("model");
                    current = choose(model);
                    saved.edit().putString(KEY_MODEL, model).putLong(KEY_READ_AT, System.currentTimeMillis()).apply();
                })
                .addOnFailureListener(error -> Log.i("LiftLogicAI", "The model name stays " + current));
    }

    /** The server does not know this model: back to the built-in name, and the document is read again soon. */
    static void reject(Context context, String model) {
        if (model.equals(current)) {
            current = DEFAULT;
        }
        context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().apply();
    }
}
