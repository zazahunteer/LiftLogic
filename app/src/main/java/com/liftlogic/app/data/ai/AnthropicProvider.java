package com.liftlogic.app.data.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Anthropic's Messages API (POST /v1/messages with the headers "x-api-key" and
 * "anthropic-version"), streamed with Server-Sent Events.
 *
 * The request follows the current API version 2026-10-21: no temperature /
 * top_p / top_k (they are rejected on that version), the system prompt in the
 * "system" field, and alternating user / assistant messages. Current Claude
 * models think adaptively and that thinking counts against max_tokens, so
 * for models that accept it the effort is set to "low" and the limit gets
 * room for the thinking. Thinking text is never shown.
 *
 * The provider-neutral adapter calls the documented REST API directly, the
 * same way as the other providers, so all of them share one streaming, error
 * and cancel path and no extra SDK is added to the app.
 * Format: Claude API reference, Messages and streaming.
 */
public class AnthropicProvider extends HttpAiProvider {
    static final String API_VERSION = "2026-10-21";

    public AnthropicProvider(String apiKey, Poster poster, BooleanSupplier online) {
        super(apiKey, AiProviderType.ANTHROPIC.defaultBaseUrl, poster, online, false);
    }

    @Override
    public AiProviderType type() {
        return AiProviderType.ANTHROPIC;
    }

    @Override
    protected Spec streamSpec(String model, AiRequest request) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", model);
        boolean effort = supportsEffort(model);
        // Thinking shares the output limit on these models; extra room keeps the visible answer whole.
        body.put("max_tokens", effort ? request.maxOutputTokens * 2 : request.maxOutputTokens);
        if (request.system != null) {
            body.put("system", request.system);
        }
        JSONArray messages = new JSONArray();
        for (AiRequest.Turn turn : request.turns) {
            messages.put(new JSONObject().put("role", turn.fromUser ? "user" : "assistant").put("content", turn.text));
        }
        body.put("messages", messages);
        body.put("stream", true);
        if (effort) {
            body.put("output_config", new JSONObject().put("effort", "low"));
        }
        return new Spec(baseUrl + "/messages", body.toString())
                .header("x-api-key", apiKey)
                .header("anthropic-version", API_VERSION);
    }

    /** Models that accept output_config.effort (Opus 4.6+, Sonnet 4.6+, the 5 family, Fable, Mythos). */
    static boolean supportsEffort(String model) {
        String lower = model.toLowerCase(Locale.US);
        return lower.matches("claude-(opus|sonnet|haiku|fable|mythos)-5.*")
                || lower.matches("claude-(opus|sonnet)-4-[6-9].*");
    }

    @Override
    protected String parse(String data, StreamParsers.State state) throws Exception {
        return StreamParsers.anthropic(data, state);
    }

    @Override
    protected Spec modelsSpec() {
        return new Spec(baseUrl + "/models?limit=100", null)
                .header("x-api-key", apiKey)
                .header("anthropic-version", API_VERSION);
    }

    @Override
    protected List<String> parseModels(String body) throws Exception {
        JSONArray data = new JSONObject(body).optJSONArray("data");
        List<String> models = new ArrayList<>();
        for (int i = 0; data != null && i < data.length(); i++) {
            String id = data.getJSONObject(i).optString("id", "");
            if (!id.isEmpty()) {
                models.add(id); // The API lists the newest models first; that order is kept.
            }
        }
        return models;
    }
}
