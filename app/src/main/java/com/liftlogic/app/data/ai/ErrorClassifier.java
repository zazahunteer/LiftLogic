package com.liftlogic.app.data.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Turns a provider's error answer into an {@link AiError.Kind}.
 *
 * The rules follow each provider's documented error format:
 * <ul>
 * <li>OpenAI: {"error": {"message", "type", "code"}}. A 429 is a quota problem
 *     only when error.code is one of the billing codes (credit_balance_exhausted,
 *     *_spend_limit_exceeded, organization_usage_limit_exceeded) or error.type /
 *     code is insufficient_quota; any other 429 is a rate limit.</li>
 * <li>Anthropic: {"type": "error", "error": {"type", "message"}} with the types
 *     authentication_error, billing_error (402), permission_error, not_found_error,
 *     request_too_large, rate_limit_error, api_error, overloaded_error (529).</li>
 * <li>Gemini: Google's {"error": {"code", "message", "status", "details"}}.
 *     402 means the prepaid balance is used up. A 429 RESOURCE_EXHAUSTED is a
 *     daily quota when its QuotaFailure names a "PerDay" quota, else a rate limit.</li>
 * <li>OpenRouter: OpenAI format; 402 means no credits, 403 means the input was
 *     flagged by moderation.</li>
 * </ul>
 * Pure Java, so it is tested on the computer with the documented answers.
 */
public final class ErrorClassifier {
    private ErrorClassifier() {
    }

    /**
     * @param retryAfterHeader the "retry-after" header value, or null
     * @param body             the answer body, maybe empty or not JSON
     */
    public static AiError classify(AiProviderType provider, int status, String retryAfterHeader, String body) {
        JSONObject error = errorObject(body);
        String message = error == null ? shortBody(body) : error.optString("message", shortBody(body));
        long retryAfter = parseRetryAfter(retryAfterHeader);
        switch (provider) {
            case ANTHROPIC:
                return anthropic(status, error, message, retryAfter);
            case GEMINI:
                return gemini(status, error, message, retryAfter);
            default:
                return openAi(provider, status, error, message, retryAfter);
        }
    }

    private static AiError openAi(AiProviderType provider, int status, JSONObject error, String message,
                                  long retryAfter) {
        String code = error == null ? "" : error.optString("code", "");
        String type = error == null ? "" : error.optString("type", "");
        String lower = message.toLowerCase(Locale.US);
        String shown = !code.isEmpty() ? code : (!type.isEmpty() ? type : null);
        AiError.Kind kind;
        if (status == 401) {
            kind = AiError.Kind.INVALID_CREDENTIALS;
        } else if (status == 402) {
            kind = AiError.Kind.QUOTA;
        } else if (status == 403) {
            kind = provider == AiProviderType.OPENROUTER && (lower.contains("moderation") || lower.contains("flagged"))
                    ? AiError.Kind.SAFETY : AiError.Kind.PERMISSION;
        } else if (status == 404) {
            kind = code.equals("model_not_found") || lower.contains("model") ? AiError.Kind.MODEL_UNAVAILABLE
                    : AiError.Kind.BAD_REQUEST;
        } else if (status == 408) {
            kind = AiError.Kind.TIMEOUT;
        } else if (status == 413) {
            kind = AiError.Kind.CONTEXT_OVERFLOW;
        } else if (status == 429) {
            kind = isOpenAiQuotaCode(code) || isOpenAiQuotaCode(type) ? AiError.Kind.QUOTA : AiError.Kind.RATE_LIMIT;
        } else if (status == 400 || status == 422) {
            if (code.equals("context_length_exceeded") || lower.contains("maximum context length")
                    || lower.contains("context window")) {
                kind = AiError.Kind.CONTEXT_OVERFLOW;
            } else if (code.equals("model_not_found") || lower.contains("does not exist")
                    && lower.contains("model")) {
                kind = AiError.Kind.MODEL_UNAVAILABLE;
            } else if (code.equals("content_filter") || code.equals("content_policy_violation")) {
                kind = AiError.Kind.SAFETY;
            } else {
                kind = AiError.Kind.BAD_REQUEST;
            }
        } else if (status >= 500) {
            kind = status == 504 ? AiError.Kind.TIMEOUT : AiError.Kind.PROVIDER;
        } else {
            kind = AiError.Kind.UNKNOWN;
        }
        return new AiError(kind, status, shown, message, retryAfter);
    }

    static boolean isOpenAiQuotaCode(String code) {
        return code.equals("insufficient_quota") || code.equals("credit_balance_exhausted")
                || code.equals("organization_spend_limit_exceeded") || code.equals("project_spend_limit_exceeded")
                || code.equals("organization_usage_limit_exceeded") || code.equals("billing_hard_limit_reached");
    }

    private static AiError anthropic(int status, JSONObject error, String message, long retryAfter) {
        String type = error == null ? "" : error.optString("type", "");
        return new AiError(anthropicKind(status, type, message), status, type.isEmpty() ? null : type,
                message, retryAfter);
    }

    /** Also used for an "error" event in the middle of a stream, where there is no HTTP status. */
    static AiError.Kind anthropicKind(int status, String type, String message) {
        String lower = message.toLowerCase(Locale.US);
        if (type.equals("authentication_error") || status == 401) {
            return AiError.Kind.INVALID_CREDENTIALS;
        }
        if (type.equals("billing_error") || status == 402 || lower.contains("credit balance is too low")) {
            return AiError.Kind.QUOTA;
        }
        if (type.equals("permission_error") || status == 403) {
            return AiError.Kind.PERMISSION;
        }
        if (type.equals("not_found_error") || status == 404) {
            return lower.startsWith("model") ? AiError.Kind.MODEL_UNAVAILABLE : AiError.Kind.BAD_REQUEST;
        }
        if (type.equals("request_too_large") || status == 413 || lower.contains("prompt is too long")
                || lower.contains("context window")) {
            return AiError.Kind.CONTEXT_OVERFLOW;
        }
        if (type.equals("rate_limit_error") || status == 429) {
            return AiError.Kind.RATE_LIMIT;
        }
        if (type.equals("timeout_error") || status == 504) {
            return AiError.Kind.TIMEOUT;
        }
        if (type.equals("overloaded_error") || type.equals("api_error") || status >= 500) {
            return AiError.Kind.PROVIDER;
        }
        if (type.equals("invalid_request_error") || status == 400) {
            return AiError.Kind.BAD_REQUEST;
        }
        return AiError.Kind.UNKNOWN;
    }

    private static AiError gemini(int status, JSONObject error, String message, long retryAfter) {
        String state = error == null ? "" : error.optString("status", "");
        String reason = "";
        boolean dailyQuota = false;
        JSONArray details = error == null ? null : error.optJSONArray("details");
        if (details != null) {
            for (int i = 0; i < details.length(); i++) {
                JSONObject detail = details.optJSONObject(i);
                if (detail == null) {
                    continue;
                }
                String kind = detail.optString("@type", "");
                if (kind.endsWith("ErrorInfo")) {
                    reason = detail.optString("reason", reason);
                } else if (kind.endsWith("RetryInfo")) {
                    retryAfter = Math.max(retryAfter, parseDuration(detail.optString("retryDelay", "")));
                } else if (kind.endsWith("QuotaFailure")) {
                    JSONArray violations = detail.optJSONArray("violations");
                    for (int v = 0; violations != null && v < violations.length(); v++) {
                        JSONObject violation = violations.optJSONObject(v);
                        if (violation != null && violation.optString("quotaId", "").contains("PerDay")) {
                            dailyQuota = true;
                        }
                    }
                }
            }
        }
        String lower = message.toLowerCase(Locale.US);
        AiError.Kind kind;
        if (reason.equals("API_KEY_INVALID") || lower.contains("api key not valid") || lower.contains("api key expired")
                || status == 401 || lower.contains("reported as leaked")) {
            kind = AiError.Kind.INVALID_CREDENTIALS;
        } else if (status == 402) {
            kind = AiError.Kind.QUOTA;
        } else if (status == 403 || state.equals("PERMISSION_DENIED") || state.equals("FAILED_PRECONDITION")) {
            kind = AiError.Kind.PERMISSION;
        } else if (status == 404 || state.equals("NOT_FOUND")) {
            kind = AiError.Kind.MODEL_UNAVAILABLE;
        } else if (status == 429 || state.equals("RESOURCE_EXHAUSTED")) {
            kind = dailyQuota ? AiError.Kind.QUOTA : AiError.Kind.RATE_LIMIT;
        } else if (status == 400 && (lower.contains("token count") || lower.contains("maximum number of tokens")
                || lower.contains("too long"))) {
            kind = AiError.Kind.CONTEXT_OVERFLOW;
        } else if (status == 400) {
            kind = AiError.Kind.BAD_REQUEST;
        } else if (status == 504 || state.equals("DEADLINE_EXCEEDED")) {
            kind = AiError.Kind.TIMEOUT;
        } else if (status >= 500) {
            kind = AiError.Kind.PROVIDER;
        } else {
            kind = AiError.Kind.UNKNOWN;
        }
        String code = !reason.isEmpty() ? reason : (state.isEmpty() ? null : state);
        return new AiError(kind, status, code, message, retryAfter);
    }

    /** A failure before any HTTP answer arrived. */
    public static AiError fromException(Exception exception, boolean online) {
        if (exception instanceof SocketTimeoutException) {
            return new AiError(AiError.Kind.TIMEOUT, "No answer in time");
        }
        if (!online) {
            return new AiError(AiError.Kind.OFFLINE, "No internet connection");
        }
        if (exception instanceof UnknownHostException || exception instanceof ConnectException
                || exception instanceof NoRouteToHostException) {
            return new AiError(AiError.Kind.PROVIDER, "The service can not be reached: " + exception.getMessage());
        }
        if (exception instanceof InterruptedIOException) {
            return new AiError(AiError.Kind.TIMEOUT, "The connection stopped answering");
        }
        return new AiError(AiError.Kind.UNKNOWN, exception.getClass().getSimpleName() + ": " + exception.getMessage());
    }

    private static JSONObject errorObject(String body) {
        if (body == null || body.trim().isEmpty()) {
            return null;
        }
        try {
            String trimmed = body.trim();
            if (trimmed.startsWith("[")) {
                // Gemini sometimes wraps the error in a list.
                JSONArray list = new JSONArray(trimmed);
                return list.length() == 0 ? null : list.getJSONObject(0).optJSONObject("error");
            }
            return new JSONObject(trimmed).optJSONObject("error");
        } catch (Exception notJson) {
            return null;
        }
    }

    private static String shortBody(String body) {
        if (body == null) {
            return "";
        }
        return body.length() > 200 ? body.substring(0, 200) : body;
    }

    /** "retry-after" in seconds, as the providers send it. A date or garbage counts as "not given". */
    static long parseRetryAfter(String header) {
        if (header == null) {
            return 0;
        }
        try {
            return Math.round(Double.parseDouble(header.trim()) * 1000);
        } catch (NumberFormatException notSeconds) {
            return 0;
        }
    }

    /** Google's duration format, for example "37s" or "1.5s". */
    static long parseDuration(String value) {
        if (value == null || !value.endsWith("s")) {
            return 0;
        }
        try {
            return Math.round(Double.parseDouble(value.substring(0, value.length() - 1)) * 1000);
        } catch (NumberFormatException wrong) {
            return 0;
        }
    }
}
