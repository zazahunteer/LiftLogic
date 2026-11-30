package com.liftlogic.app.data.ai;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.APINotConfiguredException;
import com.google.firebase.ai.type.Candidate;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.ContentBlockedException;
import com.google.firebase.ai.type.FinishReason;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerationConfig;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.type.InvalidAPIKeyException;
import com.google.firebase.ai.type.InvalidLocationException;
import com.google.firebase.ai.type.PromptBlockedException;
import com.google.firebase.ai.type.QuotaExceededException;
import com.google.firebase.ai.type.RequestTimeoutException;
import com.google.firebase.ai.type.ResponseStoppedException;
import com.google.firebase.ai.type.ServerException;
import com.google.firebase.ai.type.ServiceDisabledException;
import com.google.firebase.ai.type.ThinkingConfig;
import com.google.firebase.ai.type.ThinkingLevel;
import com.google.firebase.ai.type.UnsupportedUserLocationException;
import com.google.firebase.ai.type.UsageMetadata;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

/**
 * LiftLogic's built-in free AI: Gemini through Firebase AI Logic.
 *
 * The Gemini key of the app stays on Firebase's servers; the phone holds no
 * secret. The answer arrives in one piece (not streamed); "Stop" drops it.
 * Its limits are honest: Firebase's project quota is shared by all users, and
 * the app adds its own daily limit per user ({@link AiState#BUILT_IN_DAILY_LIMIT}).
 * Calls follow the official guide: firebase.google.com/docs/ai-logic
 */
public class BuiltInAiProvider implements AiProvider {

    /** The server refused this copy of the app, see {@link com.liftlogic.app.data.Backend}. */
    public static final String CODE_APP_CHECK = "app_check";

    private final Executor mainExecutor;
    private final BooleanSupplier online;
    private final Context context;

    public BuiltInAiProvider(Context context, BooleanSupplier online) {
        this.mainExecutor = ContextCompat.getMainExecutor(context.getApplicationContext());
        this.online = online;
        this.context = context.getApplicationContext();
    }

    @Override
    public AiProviderType type() {
        return AiProviderType.BUILT_IN;
    }

    @Override
    public Call stream(String model, AiRequest request, Listener listener) {
        boolean[] cancelled = {false};
        String modelName = BuiltInModel.current();
        ListenableFuture<GenerateContentResponse> future;
        try {
            GenerationConfig.Builder config = new GenerationConfig.Builder();
            config.maxOutputTokens = request.maxOutputTokens;
            ThinkingConfig.Builder thinking = new ThinkingConfig.Builder();
            thinking.setThinkingLevel(ThinkingLevel.LOW);
            config.thinkingConfig = thinking.build();
            Content system = new Content.Builder().addText(request.system).build();
            GenerativeModel firebaseModel = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                    .generativeModel(modelName, config.build(), null, null, null, system);
            List<Content> contents = new ArrayList<>();
            for (AiRequest.Turn turn : request.turns) {
                contents.add(new Content.Builder().setRole(turn.fromUser ? "user" : "model")
                        .addText(turn.text).build());
            }
            Content first = contents.remove(0);
            future = GenerativeModelFutures.from(firebaseModel)
                    .generateContent(first, contents.toArray(new Content[0]));
        } catch (RuntimeException notSetUp) {
            // No google-services.json in this build, or Firebase is not started.
            log("setup failed", notSetUp);
            AiError error = new AiError(AiError.Kind.UNAVAILABLE, "The built-in AI is not set up in this build");
            mainExecutor.execute(() -> listener.onError(error, ""));
            return () -> cancelled[0] = true;
        }

        Futures.addCallback(future, new FutureCallback<GenerateContentResponse>() {
            @Override
            public void onSuccess(GenerateContentResponse response) {
                if (cancelled[0]) {
                    return;
                }
                String text = response.getText();
                boolean truncated = finishedWith(response, FinishReason.MAX_TOKENS);
                if (text == null || text.trim().isEmpty()) {
                    listener.onError(new AiError(AiError.Kind.PROVIDER, "The AI gave an empty answer"), "");
                    return;
                }
                listener.onText(text);
                UsageMetadata usage = response.getUsageMetadata();
                Integer input = usage == null ? null : usage.getPromptTokenCount();
                Integer output = usage == null ? null : (usage.getCandidatesTokenCount() == null ? 0
                        : usage.getCandidatesTokenCount()) + usage.getThoughtsTokenCount();
                listener.onComplete(new AiResult(text.trim(), input, output, truncated, modelName));
            }

            @Override
            public void onFailure(@NonNull Throwable error) {
                if (!cancelled[0]) {
                    log("failed", error);
                    AiError known = classify(error, online.getAsBoolean());
                    if (known.kind == AiError.Kind.MODEL_UNAVAILABLE) {
                        BuiltInModel.reject(context, modelName);
                    }
                    listener.onError(known, "");
                }
            }
        }, mainExecutor);
        return () -> {
            cancelled[0] = true;
            future.cancel(true);
        };
    }

    /** A message of the server may repeat parts of the request, so a released app writes nothing. */
    private void log(String what, Throwable error) {
        if ((context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            Log.w("LiftLogicAI", "Built-in AI " + what + ": " + error);
        }
    }

    private static boolean finishedWith(GenerateContentResponse response, FinishReason reason) {
        List<Candidate> candidates = response.getCandidates();
        return candidates != null && !candidates.isEmpty() && candidates.get(0).getFinishReason() == reason;
    }

    /** Refusals that Firebase tells apart only by their words. Null when the text is none of them. */
    static AiError refusal(String message) {
        String text = message == null ? "" : message.toLowerCase(Locale.ROOT);
        if (text.contains("app check") || text.contains("appcheck")) {
            return new AiError(AiError.Kind.UNAVAILABLE, 403, CODE_APP_CHECK, message, 0);
        }
        if (text.contains("is not found for api version")) {
            return new AiError(AiError.Kind.MODEL_UNAVAILABLE, 404, null, message, 0);
        }
        if (text.contains("permission_denied") || text.contains("permission denied")
                || text.contains("deactivated in this project")) {
            return new AiError(AiError.Kind.UNAVAILABLE, 403, null, message, 0);
        }
        return null;
    }

    /** Firebase AI Logic's documented exception classes, mapped to the app's error classes. */
    static AiError classify(Throwable error, boolean online) {
        String message = String.valueOf(error.getMessage());
        AiError refusal = refusal(message);
        if (refusal != null) {
            return refusal;
        }
        if (error instanceof PromptBlockedException || error instanceof ContentBlockedException) {
            return new AiError(AiError.Kind.SAFETY, 0, "blocked", message, 0);
        }
        if (error instanceof ResponseStoppedException) {
            GenerateContentResponse response = ((ResponseStoppedException) error).getResponse();
            boolean safety = finishedWith(response, FinishReason.SAFETY)
                    || finishedWith(response, FinishReason.PROHIBITED_CONTENT)
                    || finishedWith(response, FinishReason.BLOCKLIST) || finishedWith(response, FinishReason.SPII);
            return new AiError(safety ? AiError.Kind.SAFETY : AiError.Kind.PROVIDER, message);
        }
        if (error instanceof QuotaExceededException) {
            // The shared quota of the app's Firebase project, not a quota of the user.
            return new AiError(AiError.Kind.RATE_LIMIT, 429, "firebase_quota", message, 60_000);
        }
        if (error instanceof RequestTimeoutException) {
            return new AiError(AiError.Kind.TIMEOUT, message);
        }
        if (error instanceof ServerException) {
            return new AiError(online ? AiError.Kind.PROVIDER : AiError.Kind.OFFLINE, message);
        }
        if (error instanceof InvalidAPIKeyException || error instanceof ServiceDisabledException
                || error instanceof APINotConfiguredException) {
            return new AiError(AiError.Kind.UNAVAILABLE, message);
        }
        if (error instanceof UnsupportedUserLocationException || error instanceof InvalidLocationException) {
            return new AiError(AiError.Kind.PERMISSION, message);
        }
        if (!online) {
            return new AiError(AiError.Kind.OFFLINE, "No internet connection");
        }
        return new AiError(AiError.Kind.UNKNOWN, message);
    }

    @Override
    public void listModels(ModelsCallback callback) {
        mainExecutor.execute(() -> callback.onModels(Collections.singletonList(BuiltInModel.current())));
    }
}
