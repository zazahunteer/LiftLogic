package com.liftlogic.app.data.ai;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Official account sign-in for OpenRouter (OAuth with PKCE), the only provider
 * in the list that documents a sign-in flow for third-party apps.
 *
 * Headless mode, as documented: the app opens
 * https://openrouter.ai/auth?code_challenge=...&code_challenge_method=S256 in
 * the browser, the user signs in and approves there, OpenRouter shows a code,
 * the user pastes it into the app, and the app exchanges it at
 * POST https://openrouter.ai/api/v1/auth/keys for an API key that the user
 * controls (and can revoke) in their OpenRouter account. The app never sees
 * the password.
 * Flow: openrouter.ai/docs/use-cases/oauth-pkce.
 */
public final class OpenRouterAuth {
    private static final String AUTH_URL = "https://openrouter.ai/auth";
    private static final String EXCHANGE_URL = "https://openrouter.ai/api/v1/auth/keys";

    /** The secret half of PKCE. It stays in the app until the code is exchanged. */
    public final String verifier;

    public OpenRouterAuth() {
        byte[] random = new byte[48];
        new SecureRandom().nextBytes(random);
        verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    public OpenRouterAuth(String verifier) {
        this.verifier = verifier;
    }

    public String authUrl() {
        try {
            return AUTH_URL + "?code_challenge=" + challenge(verifier) + "&code_challenge_method=S256&key_label="
                    + URLEncoder.encode("LiftLogic", StandardCharsets.UTF_8.name());
        } catch (Exception impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static String challenge(String verifier) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
    }

    /** Exchanges the pasted code for the user's key. Runs on a background thread. */
    public String exchange(String code) throws AiError {
        HttpURLConnection connection = null;
        try {
            JSONObject body = new JSONObject().put("code", code.trim()).put("code_verifier", verifier)
                    .put("code_challenge_method", "S256");
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            connection = (HttpURLConnection) new URL(EXCHANGE_URL).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(30_000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(bytes);
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300 ? connection.getInputStream()
                    : connection.getErrorStream();
            String answer = read(stream);
            if (status == 403) {
                throw new AiError(AiError.Kind.INVALID_CREDENTIALS, status, null,
                        "The code is wrong or expired (codes last 10 minutes). Start the sign-in again.", 0);
            }
            if (status < 200 || status >= 300) {
                throw ErrorClassifier.classify(AiProviderType.OPENROUTER, status, null, answer);
            }
            String key = new JSONObject(answer).optString("key", "");
            if (key.isEmpty()) {
                throw new AiError(AiError.Kind.PROVIDER, "OpenRouter did not send a key");
            }
            return key;
        } catch (AiError error) {
            throw error;
        } catch (Exception network) {
            throw ErrorClassifier.fromException(network, true);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String read(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        try (InputStream in = stream) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1 && out.size() < 65_536) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
