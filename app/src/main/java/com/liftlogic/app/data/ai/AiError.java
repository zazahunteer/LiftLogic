package com.liftlogic.app.data.ai;

/**
 * Why an AI request failed, in classes the app can act on.
 *
 * The class comes from the provider's documented answer (HTTP status, error
 * type or code, stop reason), never from a guess. "Out of credits" is only
 * one of many classes and is used only when the provider says so.
 *
 * The message never contains the API key: it is built from the provider's
 * error message, which is cut to a short length.
 */
public class AiError extends Exception {

    public enum Kind {
        /** The key is wrong, revoked or expired (401, API_KEY_INVALID). */
        INVALID_CREDENTIALS,
        /** The key is valid but may not do this (403): region, workspace, project. */
        PERMISSION,
        /** Credits, prepaid balance, spend limit or daily quota are used up. Retrying does not help. */
        QUOTA,
        /** Too many requests in a short time. Retrying later helps. */
        RATE_LIMIT,
        /** The chosen model does not exist or this key can not use it. */
        MODEL_UNAVAILABLE,
        /** The request is longer than the model accepts. */
        CONTEXT_OVERFLOW,
        /** A problem on the provider's side (5xx, overloaded). Usually temporary. */
        PROVIDER,
        /** No answer in time. */
        TIMEOUT,
        /** The phone has no internet. */
        OFFLINE,
        /** The model or its safety filter declined to answer. */
        SAFETY,
        /** The user pressed "Stop". */
        CANCELLED,
        /** The request itself is wrong (400 that is none of the above). */
        BAD_REQUEST,
        /** The app's own daily limit of the built-in AI is reached. */
        BUILT_IN_LIMIT,
        /** The built-in AI is not set up in this build (no Firebase) or switched off. */
        UNAVAILABLE,
        /** The endpoint address is not allowed (not HTTPS, private network). */
        ENDPOINT_BLOCKED,
        /** Anything else. */
        UNKNOWN
    }

    private static final int MAX_DETAIL = 300;

    public final Kind kind;
    /** The HTTP status, or 0 when there was no HTTP answer. */
    public final int httpStatus;
    /** The provider's own code or type, for example "insufficient_quota". May be null. */
    public final String providerCode;
    /** How long the provider asked to wait, or 0 when it did not say. */
    public final long retryAfterMillis;

    public AiError(Kind kind, int httpStatus, String providerCode, String detail, long retryAfterMillis) {
        super(shorten(detail));
        this.kind = kind;
        this.httpStatus = httpStatus;
        this.providerCode = providerCode;
        this.retryAfterMillis = Math.max(0, retryAfterMillis);
    }

    public AiError(Kind kind, String detail) {
        this(kind, 0, null, detail, 0);
    }

    /** True for failures that may pass if the same request is sent again a bit later. */
    public boolean isTemporary() {
        return kind == Kind.RATE_LIMIT || kind == Kind.PROVIDER || kind == Kind.TIMEOUT;
    }

    private static String shorten(String text) {
        if (text == null) {
            return "";
        }
        // Some providers repeat a masked part of the key ("sk-inval****test"); it is removed before the
        // message is shown or saved, so no piece of a key reaches the settings file.
        String clean = redact(text.replaceAll("\\s+", " ").trim());
        return clean.length() <= MAX_DETAIL ? clean : clean.substring(0, MAX_DETAIL) + "…";
    }

    static String redact(String text) {
        return text.replaceAll("(?i)\\b(sk|sk-ant|sk-or|sk-proj|rk|AIza)[-_A-Za-z0-9*]{4,}", "[key hidden]")
                .replaceAll("\\S*\\*{3,}\\S*", "[key hidden]");
    }

    @Override
    public String toString() {
        return kind + (httpStatus > 0 ? " (" + httpStatus + ")" : "")
                + (providerCode != null ? " " + providerCode : "") + ": " + getMessage();
    }
}
