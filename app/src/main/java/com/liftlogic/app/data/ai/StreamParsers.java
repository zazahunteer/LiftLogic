package com.liftlogic.app.data.ai;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Reads the streamed answers (Server-Sent Events) of the three answer formats.
 * Each method gets the JSON of one "data:" line, updates the state and
 * returns the new text of this event, or null.
 *
 * Formats, from the official API references:
 * <ul>
 * <li>OpenAI Chat Completions: choices[0].delta.content, finish_reason, and a
 *     last chunk with "usage" when stream_options.include_usage is set.</li>
 * <li>Anthropic Messages: message_start (input tokens), content_block_delta with
 *     text_delta, message_delta (stop_reason, output tokens), error.</li>
 * <li>Gemini streamGenerateContent?alt=sse: candidates[0].content.parts[].text,
 *     finishReason, promptFeedback.blockReason, usageMetadata.</li>
 * </ul>
 * Pure Java, so it is tested on the computer.
 */
public final class StreamParsers {
    /** What has arrived so far in one streamed answer. */
    public static final class State {
        public final StringBuilder text = new StringBuilder();
        public Integer inputTokens;
        public Integer outputTokens;
        public String model;
        public boolean truncated;
        /** Set when the stream reported a failure or a refusal. */
        public AiError error;

        public AiResult toResult(String fallbackModel) {
            return new AiResult(text.toString().trim(), inputTokens, outputTokens, truncated,
                    model != null ? model : fallbackModel);
        }
    }

    private StreamParsers() {
    }

    public static String openAi(AiProviderType provider, String data, State state) throws Exception {
        JSONObject chunk = new JSONObject(data);
        JSONObject error = chunk.optJSONObject("error");
        if (error != null) {
            // OpenRouter reports a failure in the middle of a stream like this.
            int code = error.optInt("code", 0);
            state.error = ErrorClassifier.classify(provider, code, null, "{\"error\":" + error + "}");
            return null;
        }
        if (chunk.has("model")) {
            state.model = chunk.optString("model", state.model);
        }
        JSONObject usage = chunk.optJSONObject("usage");
        if (usage != null) {
            state.inputTokens = usage.has("prompt_tokens") ? usage.optInt("prompt_tokens") : state.inputTokens;
            state.outputTokens = usage.has("completion_tokens") ? usage.optInt("completion_tokens") : state.outputTokens;
        }
        JSONArray choices = chunk.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            return null;
        }
        JSONObject choice = choices.getJSONObject(0);
        String finish = choice.isNull("finish_reason") ? "" : choice.optString("finish_reason", "");
        if (finish.equals("length")) {
            state.truncated = true;
        } else if (finish.equals("content_filter")) {
            state.error = new AiError(AiError.Kind.SAFETY, 0, "content_filter",
                    "The provider's content filter stopped the answer", 0);
        }
        JSONObject delta = choice.optJSONObject("delta");
        if (delta == null) {
            return null;
        }
        if (!delta.isNull("refusal") && !delta.optString("refusal", "").isEmpty()) {
            state.error = new AiError(AiError.Kind.SAFETY, 0, "refusal", delta.optString("refusal"), 0);
            return null;
        }
        String content = delta.isNull("content") ? "" : delta.optString("content", "");
        return append(state, content);
    }

    public static String anthropic(String data, State state) throws Exception {
        JSONObject event = new JSONObject(data);
        String type = event.optString("type", "");
        switch (type) {
            case "message_start": {
                JSONObject message = event.optJSONObject("message");
                if (message != null) {
                    state.model = message.optString("model", state.model);
                    JSONObject usage = message.optJSONObject("usage");
                    if (usage != null && usage.has("input_tokens")) {
                        state.inputTokens = usage.optInt("input_tokens")
                                + usage.optInt("cache_read_input_tokens", 0)
                                + usage.optInt("cache_creation_input_tokens", 0);
                    }
                }
                return null;
            }
            case "content_block_delta": {
                JSONObject delta = event.optJSONObject("delta");
                // Thinking blocks are not shown; only the visible text counts.
                if (delta != null && "text_delta".equals(delta.optString("type"))) {
                    return append(state, delta.optString("text", ""));
                }
                return null;
            }
            case "message_delta": {
                JSONObject delta = event.optJSONObject("delta");
                String stop = delta == null || delta.isNull("stop_reason") ? "" : delta.optString("stop_reason", "");
                if (stop.equals("max_tokens")) {
                    state.truncated = true;
                } else if (stop.equals("refusal")) {
                    state.error = new AiError(AiError.Kind.SAFETY, 0, "refusal", "The model declined to answer", 0);
                }
                JSONObject usage = event.optJSONObject("usage");
                if (usage != null && usage.has("output_tokens")) {
                    state.outputTokens = usage.optInt("output_tokens");
                }
                return null;
            }
            case "error": {
                JSONObject error = event.optJSONObject("error");
                String errorType = error == null ? "" : error.optString("type", "");
                String message = error == null ? "" : error.optString("message", "");
                state.error = new AiError(ErrorClassifier.anthropicKind(0, errorType, message), 0, errorType,
                        message, 0);
                return null;
            }
            default:
                return null;
        }
    }

    public static String gemini(String data, State state) throws Exception {
        JSONObject chunk = new JSONObject(data);
        if (chunk.has("error")) {
            JSONObject error = chunk.getJSONObject("error");
            state.error = ErrorClassifier.classify(AiProviderType.GEMINI, error.optInt("code", 0), null, data);
            return null;
        }
        if (chunk.has("modelVersion")) {
            state.model = chunk.optString("modelVersion", state.model);
        }
        JSONObject usage = chunk.optJSONObject("usageMetadata");
        if (usage != null) {
            if (usage.has("promptTokenCount")) {
                state.inputTokens = usage.optInt("promptTokenCount");
            }
            if (usage.has("candidatesTokenCount") || usage.has("thoughtsTokenCount")) {
                // Thinking tokens are billed as output.
                state.outputTokens = usage.optInt("candidatesTokenCount", 0) + usage.optInt("thoughtsTokenCount", 0);
            }
        }
        JSONObject feedback = chunk.optJSONObject("promptFeedback");
        if (feedback != null && feedback.has("blockReason")) {
            state.error = new AiError(AiError.Kind.SAFETY, 0, feedback.optString("blockReason"),
                    "The question was blocked by the provider's safety settings", 0);
            return null;
        }
        JSONArray candidates = chunk.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) {
            return null;
        }
        JSONObject candidate = candidates.getJSONObject(0);
        String finish = candidate.optString("finishReason", "");
        StringBuilder text = new StringBuilder();
        JSONObject content = candidate.optJSONObject("content");
        JSONArray parts = content == null ? null : content.optJSONArray("parts");
        for (int i = 0; parts != null && i < parts.length(); i++) {
            JSONObject part = parts.getJSONObject(i);
            if (!part.optBoolean("thought", false)) {
                text.append(part.optString("text", ""));
            }
        }
        String delta = append(state, text.toString());
        if (finish.equals("MAX_TOKENS")) {
            state.truncated = true;
        } else if (isGeminiSafetyStop(finish)) {
            state.error = new AiError(AiError.Kind.SAFETY, 0, finish, "The provider's safety filter stopped the answer", 0);
        }
        return delta;
    }

    static boolean isGeminiSafetyStop(String finish) {
        return finish.equals("SAFETY") || finish.equals("PROHIBITED_CONTENT") || finish.equals("BLOCKLIST")
                || finish.equals("SPII") || finish.equals("RECITATION") || finish.equals("IMAGE_SAFETY");
    }

    private static String append(State state, String delta) {
        if (delta == null || delta.isEmpty()) {
            return null;
        }
        state.text.append(delta);
        return delta;
    }
}
