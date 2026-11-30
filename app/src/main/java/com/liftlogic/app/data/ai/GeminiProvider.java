package com.liftlogic.app.data.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Google's Gemini API with the user's own key from Google AI Studio:
 * POST /v1beta/models/{model}:streamGenerateContent?alt=sse, key in the
 * "x-goog-api-key" header (not in the address, so it can not end up in logs
 * of addresses).
 *
 * Gemini 3 models think by default and the thinking counts as output, so the
 * thinking level is set to "low" for them.
 * Format: Gemini API reference, generateContent and streaming.
 */
public class GeminiProvider extends HttpAiProvider {
    public GeminiProvider(String apiKey, Poster poster, BooleanSupplier online) {
        super(apiKey, AiProviderType.GEMINI.defaultBaseUrl, poster, online, false);
    }

    @Override
    public AiProviderType type() {
        return AiProviderType.GEMINI;
    }

    @Override
    protected Spec streamSpec(String model, AiRequest request) throws Exception {
        JSONObject body = new JSONObject();
        if (request.system != null) {
            body.put("systemInstruction", new JSONObject().put("parts",
                    new JSONArray().put(new JSONObject().put("text", request.system))));
        }
        JSONArray contents = new JSONArray();
        for (AiRequest.Turn turn : request.turns) {
            contents.put(new JSONObject().put("role", turn.fromUser ? "user" : "model")
                    .put("parts", new JSONArray().put(new JSONObject().put("text", turn.text))));
        }
        body.put("contents", contents);
        JSONObject config = new JSONObject().put("maxOutputTokens", request.maxOutputTokens);
        if (model.toLowerCase(Locale.US).startsWith("gemini-3")) {
            config.put("thinkingConfig", new JSONObject().put("thinkingLevel", "low"));
        }
        body.put("generationConfig", config);
        String name = URLEncoder.encode(stripPrefix(model), StandardCharsets.UTF_8.name());
        return new Spec(baseUrl + "/models/" + name + ":streamGenerateContent?alt=sse", body.toString())
                .header("x-goog-api-key", apiKey);
    }

    private static String stripPrefix(String model) {
        return model.startsWith("models/") ? model.substring("models/".length()) : model;
    }

    @Override
    protected String parse(String data, StreamParsers.State state) throws Exception {
        return StreamParsers.gemini(data, state);
    }

    @Override
    protected Spec modelsSpec() {
        return new Spec(baseUrl + "/models?pageSize=1000", null).header("x-goog-api-key", apiKey);
    }

    @Override
    protected List<String> parseModels(String body) throws Exception {
        JSONArray list = new JSONObject(body).optJSONArray("models");
        List<String> models = new ArrayList<>();
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject model = list.getJSONObject(i);
            JSONArray methods = model.optJSONArray("supportedGenerationMethods");
            boolean chat = false;
            for (int m = 0; methods != null && m < methods.length(); m++) {
                chat |= "generateContent".equals(methods.optString(m));
            }
            String name = stripPrefix(model.optString("name", ""));
            if (chat && name.startsWith("gemini")) {
                models.add(name);
            }
        }
        return models;
    }
}
