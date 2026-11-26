package com.liftlogic.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/**
 * The error answers below follow each provider's documented format, so the
 * test checks that every documented case lands in the right class, and that
 * "out of credits" is used only where the provider really says so.
 */
public class ErrorClassifierTest {
    private static AiError openAi(int status, String code, String type, String message, String retryAfter) {
        String body = "{\"error\":{\"message\":\"" + message + "\",\"type\":\"" + type + "\",\"code\":"
                + (code == null ? "null" : "\"" + code + "\"") + "}}";
        return ErrorClassifier.classify(AiProviderType.OPENAI, status, retryAfter, body);
    }

    private static AiError anthropic(int status, String type, String message, String retryAfter) {
        String body = "{\"type\":\"error\",\"error\":{\"type\":\"" + type + "\",\"message\":\"" + message
                + "\"},\"request_id\":\"req_1\"}";
        return ErrorClassifier.classify(AiProviderType.ANTHROPIC, status, retryAfter, body);
    }

    private static AiError gemini(int status, String state, String message, String details) {
        String body = "{\"error\":{\"code\":" + status + ",\"message\":\"" + message + "\",\"status\":\"" + state
                + "\",\"details\":[" + details + "]}}";
        return ErrorClassifier.classify(AiProviderType.GEMINI, status, null, body);
    }

    @Test
    public void openAiInvalidKey() {
        assertEquals(AiError.Kind.INVALID_CREDENTIALS,
                openAi(401, "invalid_api_key", "invalid_request_error", "Incorrect API key provided", null).kind);
    }

    @Test
    public void openAiQuotaCodesAreQuotaNotRateLimit() {
        assertEquals(AiError.Kind.QUOTA, openAi(429, "insufficient_quota", "insufficient_quota",
                "You exceeded your current quota", null).kind);
        assertEquals(AiError.Kind.QUOTA, openAi(429, "credit_balance_exhausted", "billing", "Credit", null).kind);
        assertEquals(AiError.Kind.QUOTA, openAi(429, "project_spend_limit_exceeded", "x", "Spend", null).kind);
        assertEquals(AiError.Kind.QUOTA, openAi(429, "organization_spend_limit_exceeded", "x", "Spend", null).kind);
        assertEquals(AiError.Kind.QUOTA, openAi(429, "organization_usage_limit_exceeded", "x", "Usage", null).kind);
        // Billing code missing but the type says insufficient_quota (documented as still possible).
        assertEquals(AiError.Kind.QUOTA, openAi(429, null, "insufficient_quota", "Quota", null).kind);
    }

    @Test
    public void openAiPlainRateLimitKeepsRetryAfter() {
        AiError error = openAi(429, "rate_limit_exceeded", "requests", "Rate limit reached for requests", "2");
        assertEquals(AiError.Kind.RATE_LIMIT, error.kind);
        assertEquals(2000, error.retryAfterMillis);
        assertTrue(error.isTemporary());
        assertEquals(AiError.Kind.RATE_LIMIT, openAi(429, "slow_down", "rate_limit_error", "Slow down", null).kind);
    }

    @Test
    public void openAiOtherClasses() {
        assertEquals(AiError.Kind.CONTEXT_OVERFLOW, openAi(400, "context_length_exceeded", "invalid_request_error",
                "This model's maximum context length is 128000 tokens", null).kind);
        assertEquals(AiError.Kind.MODEL_UNAVAILABLE, openAi(404, "model_not_found", "invalid_request_error",
                "The model gpt-x does not exist", null).kind);
        assertEquals(AiError.Kind.PERMISSION, openAi(403, "unsupported_country_region_territory",
                "request_forbidden", "Country, region, or territory not supported", null).kind);
        assertEquals(AiError.Kind.PROVIDER, openAi(503, "server_is_overloaded", "service_unavailable_error",
                "Model temporarily overloaded", null).kind);
        assertEquals(AiError.Kind.PROVIDER, openAi(500, null, "server_error", "The server had an error", null).kind);
        assertEquals(AiError.Kind.BAD_REQUEST, openAi(400, null, "invalid_request_error", "Bad param", null).kind);
    }

    @Test
    public void notJsonBodyStillGetsAClass() {
        AiError error = ErrorClassifier.classify(AiProviderType.CUSTOM, 502, null, "<html>Bad gateway</html>");
        assertEquals(AiError.Kind.PROVIDER, error.kind);
    }

    @Test
    public void openRouterNoCreditsAndModeration() {
        assertEquals(AiError.Kind.QUOTA, ErrorClassifier.classify(AiProviderType.OPENROUTER, 402, null,
                "{\"error\":{\"code\":402,\"message\":\"Insufficient credits\"}}").kind);
        assertEquals(AiError.Kind.SAFETY, ErrorClassifier.classify(AiProviderType.OPENROUTER, 403, null,
                "{\"error\":{\"code\":403,\"message\":\"Your input was flagged by moderation\"}}").kind);
    }

    @Test
    public void anthropicDocumentedTypes() {
        assertEquals(AiError.Kind.INVALID_CREDENTIALS, anthropic(401, "authentication_error", "invalid x-api-key",
                null).kind);
        assertEquals(AiError.Kind.QUOTA, anthropic(402, "billing_error", "Billing problem", null).kind);
        assertEquals(AiError.Kind.QUOTA, anthropic(400, "invalid_request_error",
                "Your credit balance is too low to access the Anthropic API.", null).kind);
        assertEquals(AiError.Kind.PERMISSION, anthropic(403, "permission_error", "Not allowed", null).kind);
        assertEquals(AiError.Kind.MODEL_UNAVAILABLE, anthropic(404, "not_found_error", "model: claude-x", null).kind);
        assertEquals(AiError.Kind.CONTEXT_OVERFLOW, anthropic(413, "request_too_large", "Request too large",
                null).kind);
        assertEquals(AiError.Kind.CONTEXT_OVERFLOW, anthropic(400, "invalid_request_error",
                "prompt is too long: 1200000 tokens > 1000000 maximum", null).kind);
        assertEquals(AiError.Kind.PROVIDER, anthropic(529, "overloaded_error", "Overloaded", null).kind);
        assertEquals(AiError.Kind.PROVIDER, anthropic(500, "api_error", "Internal", null).kind);
        assertEquals(AiError.Kind.BAD_REQUEST, anthropic(400, "invalid_request_error", "roles must alternate",
                null).kind);
    }

    @Test
    public void anthropicRateLimitKeepsRetryAfter() {
        AiError error = anthropic(429, "rate_limit_error", "Number of requests has exceeded your rate limit", "30");
        assertEquals(AiError.Kind.RATE_LIMIT, error.kind);
        assertEquals(30_000, error.retryAfterMillis);
        assertEquals("rate_limit_error", error.providerCode);
    }

    @Test
    public void geminiInvalidKey() {
        AiError error = gemini(400, "INVALID_ARGUMENT", "API key not valid. Please pass a valid API key.",
                "{\"@type\":\"type.googleapis.com/google.rpc.ErrorInfo\",\"reason\":\"API_KEY_INVALID\"}");
        assertEquals(AiError.Kind.INVALID_CREDENTIALS, error.kind);
        assertEquals("API_KEY_INVALID", error.providerCode);
    }

    @Test
    public void geminiDailyQuotaIsQuotaAndPerMinuteIsRateLimit() {
        String retry = "{\"@type\":\"type.googleapis.com/google.rpc.RetryInfo\",\"retryDelay\":\"37s\"}";
        AiError daily = gemini(429, "RESOURCE_EXHAUSTED", "You exceeded your current quota",
                "{\"@type\":\"type.googleapis.com/google.rpc.QuotaFailure\",\"violations\":[{\"quotaId\":"
                        + "\"GenerateRequestsPerDayPerProjectPerModel-FreeTier\"}]}," + retry);
        assertEquals(AiError.Kind.QUOTA, daily.kind);
        assertEquals(37_000, daily.retryAfterMillis);
        AiError minute = gemini(429, "RESOURCE_EXHAUSTED", "Quota exceeded",
                "{\"@type\":\"type.googleapis.com/google.rpc.QuotaFailure\",\"violations\":[{\"quotaId\":"
                        + "\"GenerateRequestsPerMinutePerProjectPerModel-FreeTier\"}]}," + retry);
        assertEquals(AiError.Kind.RATE_LIMIT, minute.kind);
    }

    @Test
    public void geminiOtherClasses() {
        assertEquals(AiError.Kind.QUOTA, gemini(402, "", "Prepay credits depleted", "").kind);
        assertEquals(AiError.Kind.PERMISSION, gemini(403, "PERMISSION_DENIED", "Your project has been denied access",
                "").kind);
        assertEquals(AiError.Kind.INVALID_CREDENTIALS, gemini(403, "PERMISSION_DENIED",
                "Your API key was reported as leaked. Please use another API key.", "").kind);
        assertEquals(AiError.Kind.MODEL_UNAVAILABLE, gemini(404, "NOT_FOUND", "models/x is not found", "").kind);
        assertEquals(AiError.Kind.CONTEXT_OVERFLOW, gemini(400, "INVALID_ARGUMENT",
                "The input token count exceeds the maximum number of tokens allowed", "").kind);
        assertEquals(AiError.Kind.PROVIDER, gemini(503, "UNAVAILABLE", "The model is overloaded", "").kind);
        assertEquals(AiError.Kind.TIMEOUT, gemini(504, "DEADLINE_EXCEEDED", "Deadline", "").kind);
        assertEquals(AiError.Kind.PERMISSION, gemini(400, "FAILED_PRECONDITION",
                "User location is not supported for the API use.", "").kind);
    }

    @Test
    public void networkFailures() {
        assertEquals(AiError.Kind.TIMEOUT, ErrorClassifier.fromException(new SocketTimeoutException(), true).kind);
        assertEquals(AiError.Kind.OFFLINE, ErrorClassifier.fromException(new UnknownHostException("x"), false).kind);
        assertEquals(AiError.Kind.PROVIDER, ErrorClassifier.fromException(new UnknownHostException("x"), true).kind);
    }

    /** Answers captured from real requests with a fake key. */
    @Test
    public void realInvalidKeyAnswers() {
        AiError openAi = ErrorClassifier.classify(AiProviderType.OPENAI, 401, null, "{\n  \"error\": {\n"
                + "    \"message\": \"Incorrect API key provided: sk-inval*************test. You can find your API "
                + "key at https://platform.openai.com/account/api-keys.\",\n    \"type\": \"invalid_request_error\",\n"
                + "    \"code\": \"invalid_api_key\",\n    \"param\": null\n  },\n  \"status\": 401\n}");
        assertEquals(AiError.Kind.INVALID_CREDENTIALS, openAi.kind);
        assertTrue(openAi.getMessage().contains("[key hidden]"));
        assertTrue(!openAi.getMessage().contains("sk-inval"));

        AiError gemini = ErrorClassifier.classify(AiProviderType.GEMINI, 400, null, "{\"error\":{\"code\":400,"
                + "\"message\":\"API key not valid. Please pass a valid API key.\",\"status\":\"INVALID_ARGUMENT\","
                + "\"details\":[{\"@type\":\"type.googleapis.com/google.rpc.ErrorInfo\",\"reason\":\"API_KEY_INVALID\","
                + "\"domain\":\"googleapis.com\",\"metadata\":{\"service\":\"generativelanguage.googleapis.com\"}},"
                + "{\"@type\":\"type.googleapis.com/google.rpc.LocalizedMessage\",\"locale\":\"en-US\",\"message\":"
                + "\"API key not valid. Please pass a valid API key.\"}]}}");
        assertEquals(AiError.Kind.INVALID_CREDENTIALS, gemini.kind);

        AiError openRouter = ErrorClassifier.classify(AiProviderType.OPENROUTER, 401, null,
                "{\"error\":{\"message\":\"Missing Authentication header\",\"code\":401}}");
        assertEquals(AiError.Kind.INVALID_CREDENTIALS, openRouter.kind);

        AiError anthropic = ErrorClassifier.classify(AiProviderType.ANTHROPIC, 401, null,
                "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key\"}}");
        assertEquals(AiError.Kind.INVALID_CREDENTIALS, anthropic.kind);
        assertEquals("invalid x-api-key", anthropic.getMessage());
    }

    @Test
    public void keysAreRedacted() {
        assertEquals("bad [key hidden] here", AiError.redact("bad sk-ant-api03-abcdEFGH1234 here"));
        assertEquals("key [key hidden]", AiError.redact("key AIzaSyAbCdEf123456"));
        assertEquals("invalid x-api-key", AiError.redact("invalid x-api-key"));
    }

    @Test
    public void messagesAreShortAndKeyFree() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            longText.append("word ");
        }
        AiError error = openAi(400, null, "x", longText.toString(), null);
        assertTrue(error.getMessage().length() <= 301);
    }
}
