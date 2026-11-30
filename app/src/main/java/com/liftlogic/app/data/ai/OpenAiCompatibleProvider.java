package com.liftlogic.app.data.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * OpenAI's Chat Completions API (POST {base}/chat/completions, "Authorization:
 * Bearer"), used for OpenAI itself, OpenRouter and custom compatible services.
 *
 * Differences that matter:
 * <ul>
 * <li>OpenAI: the output limit is "max_completion_tokens" (it includes reasoning
 *     tokens), and usage is requested with stream_options.include_usage;</li>
 * <li>OpenRouter: accepts the OpenAI fields and reports usage;</li>
 * <li>custom services: only the widely supported fields (model, messages,
 *     max_tokens, stream) are sent, so an unknown field can not break them;
 *     token usage is shown only if the service sends it.</li>
 * </ul>
 * Format: OpenAI API reference, "Create chat completion".
 */
public class OpenAiCompatibleProvider extends HttpAiProvider {
    private final AiProviderType type;

    public OpenAiCompatibleProvider(AiProviderType type, String apiKey, String baseUrl, Poster poster,
                                    BooleanSupplier online) {
        super(apiKey, baseUrl, poster, online, type == AiProviderType.CUSTOM);
        this.type = type;
    }

    @Override
    public AiProviderType type() {
        return type;
    }

    @Override
    protected Spec streamSpec(String model, AiRequest request) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", model);
        JSONArray messages = new JSONArray();
        if (request.system != null) {
            // "system" is accepted by every compatible service; OpenAI treats it as a developer message.
            messages.put(new JSONObject().put("role", "system").put("content", request.system));
        }
        for (AiRequest.Turn turn : request.turns) {
            messages.put(new JSONObject().put("role", turn.fromUser ? "user" : "assistant").put("content", turn.text));
        }
        body.put("messages", messages);
        body.put("stream", true);
        if (type == AiProviderType.OPENAI) {
            body.put("max_completion_tokens", request.maxOutputTokens);
            body.put("stream_options", new JSONObject().put("include_usage", true));
            if (reasoningModel(model)) {
                // Reasoning tokens count against the limit; a coach answer needs little reasoning.
                body.put("reasoning_effort", "low");
            }
        } else {
            body.put("max_tokens", request.maxOutputTokens);
            if (type == AiProviderType.OPENROUTER) {
                body.put("stream_options", new JSONObject().put("include_usage", true));
            }
        }
        Spec spec = new Spec(baseUrl + "/chat/completions", body.toString())
                .header("Authorization", "Bearer " + apiKey);
        if (type == AiProviderType.OPENROUTER) {
            // Optional app attribution documented by OpenRouter. It holds no user data.
            spec.header("X-Title", "LiftLogic");
        }
        return spec;
    }

    static boolean reasoningModel(String model) {
        String lower = model.toLowerCase(Locale.US);
        return lower.startsWith("gpt-5") || lower.matches("o\\d.*");
    }

    @Override
    protected String parse(String data, StreamParsers.State state) throws Exception {
        return StreamParsers.openAi(type, data, state);
    }

    @Override
    protected Spec modelsSpec() {
        return new Spec(baseUrl + "/models", null).header("Authorization", "Bearer " + apiKey);
    }

    @Override
    protected List<String> parseModels(String body) throws Exception {
        JSONArray data = new JSONObject(body).optJSONArray("data");
        List<String> models = new ArrayList<>();
        for (int i = 0; data != null && i < data.length(); i++) {
            String id = data.getJSONObject(i).optString("id", "");
            if (!id.isEmpty() && (type != AiProviderType.OPENAI || openAiChatModel(id))) {
                models.add(id);
            }
        }
        Collections.sort(models);
        return models;
    }

    /** OpenAI's list also has audio, image and embedding models, which can not chat. */
    static boolean openAiChatModel(String id) {
        String lower = id.toLowerCase(Locale.US);
        boolean family = lower.startsWith("gpt-") || lower.startsWith("chatgpt-") || lower.matches("o\\d.*");
        boolean other = lower.contains("audio") || lower.contains("realtime") || lower.contains("transcribe")
                || lower.contains("tts") || lower.contains("image") || lower.contains("embedding")
                || lower.contains("moderation") || lower.contains("search") || lower.contains("instruct");
        return family && !other;
    }
}
