package com.liftlogic.app.data.ai;

import java.util.List;

/**
 * An adapter for one AI service. The coach and the settings screen use only
 * this interface, so a new service is one new class.
 *
 * All callbacks arrive on the main thread. After {@link Call#cancel()} no
 * callback arrives any more.
 */
public interface AiProvider {

    /** Receives a streamed answer piece by piece. */
    interface Listener {
        void onText(String delta);

        void onComplete(AiResult result);

        /** The request failed. {@code partialText} is what had arrived before, maybe empty. */
        void onError(AiError error, String partialText);
    }

    /** A running request that can be stopped. */
    interface Call {
        void cancel();
    }

    /** Receives the models this key may use. */
    interface ModelsCallback {
        void onModels(List<String> models);

        void onError(AiError error);
    }

    AiProviderType type();

    Call stream(String model, AiRequest request, Listener listener);

    void listModels(ModelsCallback callback);
}
