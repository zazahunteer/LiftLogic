package com.liftlogic.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;

import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.AiError;
import com.liftlogic.app.data.ai.OpenRouterAuth;

import java.util.function.Consumer;

/** Signs in to OpenRouter in the browser. The code that it shows is exchanged for a key. */
final class OpenRouterSignIn {
    private final BaseActivity activity;
    private final Consumer<String> keyReceived;
    private OpenRouterAuth auth;

    OpenRouterSignIn(BaseActivity activity, Consumer<String> keyReceived) {
        this.activity = activity;
        this.keyReceived = keyReceived;
    }

    /** What the exchange needs after the screen was made again, or null. */
    String verifier() {
        return auth == null ? null : auth.verifier;
    }

    void restore(String verifier) {
        auth = new OpenRouterAuth(verifier);
    }

    void start() {
        auth = new OpenRouterAuth();
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(auth.authUrl())));
        } catch (ActivityNotFoundException noBrowser) {
            activity.showMessage(activity.getString(R.string.fail_generic, "no browser"));
            return;
        }
        MyAiTexts.ask(activity, activity.getString(R.string.ai_openrouter_code_title), "", this::exchange);
    }

    private void exchange(String code) {
        OpenRouterAuth current = auth;
        if (current == null || code.trim().isEmpty()) {
            return;
        }
        new Thread(() -> {
            try {
                String key = current.exchange(code);
                activity.runOnUiThread(() -> {
                    auth = null;
                    keyReceived.accept(key);
                    activity.showMessage(R.string.ai_openrouter_done);
                });
            } catch (AiError error) {
                activity.runOnUiThread(() ->
                        activity.showMessage(activity.getString(R.string.fail_generic, error.getMessage())));
            }
        }, "openrouter-sign-in").start();
    }
}
