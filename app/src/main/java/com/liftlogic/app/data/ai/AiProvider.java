package com.liftlogic.app.data.ai;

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

    AiProviderType type();

    Call stream(String model, AiRequest request, Listener listener);
}
