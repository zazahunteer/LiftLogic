package com.liftlogic.app.data.ai;

import java.time.ZoneId;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Decides who answers a question and what happens when that fails.
 *
 * Rules (each one is tested in CoachRouterTest):
 * <ul>
 * <li>The user's own provider is used only when its status is CONNECTED (a
 *     real test request passed), it is not paused and the user's monthly
 *     limit is not reached.</li>
 * <li>Rate limits, provider errors and timeouts: at most {@link #MAX_RETRIES}
 *     retries, waiting for Retry-After (when it is short) or 1 s / 3 s with a
 *     little randomness. A longer Retry-After pauses the provider instead.</li>
 * <li>Context too long: once more with a reduced context, then fallback.</li>
 * <li>Credits or quota used up: the provider is paused for
 *     {@link AiState#QUOTA_COOLDOWN_MILLIS}; it is not asked again on every
 *     message. "Check again" in the settings ends the pause after a test.</li>
 * <li>Invalid key, no permission, model gone: the status says what to repair.</li>
 * <li>A fallback to the built-in AI happens only when the user switched it on,
 *     only once per question, and its answer is a new message marked as a
 *     fallback. The built-in AI never falls back further, so there is no loop.</li>
 * <li>No internet: nothing is switched; the question is kept for "Retry".
 *     A safety refusal: nothing is switched either, so a refusal is never
 *     bypassed by asking another model.</li>
 * <li>A retry is never made after text has already arrived; the partial
 *     answer is kept and marked, and any fallback answer is separate.</li>
 * </ul>
 */
public class CoachRouter {
    public static final int MAX_RETRIES = 2;
    /** A Retry-After longer than this is not waited for in the chat. */
    public static final long MAX_WAIT_MILLIS = 20_000;
    static final long[] BACKOFF_MILLIS = {1_000, 3_000};
    static final int BUILT_IN_RETRIES = 1;

    /** Why the user's provider was not used or stopped being used. */
    public enum Reason { NOT_CONNECTED, PAUSED, BUDGET, QUOTA, INVALID_KEY, PERMISSION, MODEL, TEMPORARY, OTHER }

    /** Everything the chat screen is told while a question is answered. */
    public interface Listener {
        /** A new answer bubble starts: who writes it, and whether it is a fallback. */
        void onAttempt(String providerLabel, String model, boolean fallback);

        void onDelta(String text);

        /** The current attempt failed; {@code partial} is what it wrote before (maybe empty). */
        void onAttemptFailed(AiError error, String partial);

        /** A message for the user. {@code switched} is true when the built-in AI takes over. */
        void onNotice(Reason reason, boolean switched, AiError cause);

        void onRetrying(long delayMillis);

        void onContextReduced();

        void onDone(AiResult result);

        /** The question got no answer. */
        void onFailed(AiError error);
    }

    /** A running question; {@link #stop()} is the "Stop generation" button. */
    public interface Handle {
        void stop();
    }

    private final AiState state;
    private final Runnable saveState;
    private final AiProvider own;
    private final AiProvider builtIn;
    private final Poster poster;
    private final LongSupplier clock;
    private final ZoneId zone;
    private final Random random;

    public CoachRouter(AiState state, Runnable saveState, AiProvider own, AiProvider builtIn, Poster poster,
                       LongSupplier clock, ZoneId zone, Random random) {
        this.state = state;
        this.saveState = saveState;
        this.own = own;
        this.builtIn = builtIn;
        this.poster = poster;
        this.clock = clock;
        this.zone = zone;
        this.random = random;
    }

    /** Label of who answers next, for the line at the top of the chat. */
    public String activeLabel() {
        long now = clock.getAsLong();
        String builtInLabel = AiProviderType.BUILT_IN.label + " · " + BuiltInModel.current();
        if (state.mode != AiState.Mode.OWN) {
            return builtInLabel;
        }
        if (own != null && state.ownUsable(now) && !state.budgetReached()) {
            return state.provider.label + " · " + state.model;
        }
        if (state.fallbackEnabled && state.fallbackConsented) {
            return builtInLabel + " (fallback)";
        }
        // The user's provider can not answer now and there is no fallback: say so instead of naming another AI.
        return (state.provider == null ? "My AI" : state.provider.label) + " · not available (see My AI)";
    }

    /**
     * Why no AI can answer a question right now, or null when one can be sent.
     * The Coach screen shows this one cause before anything is sent, instead
     * of letting a request fail. With a consented fallback the built-in AI
     * answers, so the user's provider being blocked is not a block.
     */
    public Reason unavailableReason() {
        if (state.mode != AiState.Mode.OWN) {
            return null;
        }
        Reason blocked = blockReasonAt(clock.getAsLong());
        if (blocked == null || (state.fallbackEnabled && state.fallbackConsented)) {
            return null;
        }
        return blocked;
    }

    private Reason blockReasonAt(long now) {
        if (own == null || state.provider == null || state.model == null) {
            return Reason.NOT_CONNECTED;
        }
        switch (state.status) {
            case CONNECTED:
                break;
            case QUOTA_PAUSED:
                if (now < state.pausedUntilMillis) {
                    return Reason.QUOTA;
                }
                // The cooldown is over: one real request decides (it is a single request, not a loop).
                break;
            case INVALID_KEY:
                return Reason.INVALID_KEY;
            case NO_PERMISSION:
                return Reason.PERMISSION;
            case MODEL_UNAVAILABLE:
                return Reason.MODEL;
            default:
                return Reason.NOT_CONNECTED;
        }
        if (now < state.pausedUntilMillis) {
            return Reason.PAUSED;
        }
        if (state.budgetReached()) {
            return Reason.BUDGET;
        }
        return null;
    }

    /**
     * Answers one question.
     *
     * @param request the full request
     * @param reduced builds a smaller request (less history and data); used once on a context overflow
     */
    public Handle send(AiRequest request, Supplier<AiRequest> reduced, Listener listener) {
        Run run = new Run(request, reduced, listener);
        run.start();
        return run;
    }

    /** Builds the request for one recipient: what may be in it depends on who receives it. */
    public interface Requests {
        /**
         * @param recipient {@link SharePolicy#recipientKey} of the provider that will receive it
         * @param reduced   the smaller request after a context overflow
         */
        AiRequest build(String recipient, boolean reduced);
    }

    /**
     * Answers one question with a request built per recipient. A fallback to
     * the built-in AI gets a request built for the built-in AI, with only the
     * categories approved for it, never the first provider's packet.
     */
    public Handle send(Requests requests, Listener listener) {
        String first = state.mode == AiState.Mode.OWN ? SharePolicy.recipientKey(state.provider, state.baseUrl)
                : SharePolicy.builtInKey();
        String[] recipient = {first};
        Run run = new Run(requests.build(first, false), () -> requests.build(recipient[0], true), listener);
        run.requests = requests;
        run.recipient = recipient;
        run.start();
        return run;
    }

    /** One question from start to end. */
    private final class Run implements Handle {
        private final AiRequest request;
        private final Supplier<AiRequest> reducedSupplier;
        private final Listener listener;
        /** Set by the per-recipient send: the builder, and the recipient of the current attempt. */
        Requests requests;
        String[] recipient;
        private AiRequest reducedRequest;
        private AiProvider.Call call;
        private Runnable pendingRetry;
        private boolean stopped;
        private boolean finished;

        Run(AiRequest request, Supplier<AiRequest> reducedSupplier, Listener listener) {
            this.request = request;
            this.reducedSupplier = reducedSupplier;
            this.listener = listener;
        }

        void start() {
            long now = clock.getAsLong();
            state.rollOver(now, zone);
            if (state.mode != AiState.Mode.OWN) {
                builtIn(request, false, 0, false);
                return;
            }
            Reason blocked = blockReason(now);
            if (blocked == null) {
                own(request, 0, false);
            } else {
                AiError cause = new AiError(AiError.Kind.UNAVAILABLE, blocked.name());
                giveUpOnOwn(blocked, cause, request);
            }
        }

        private Reason blockReason(long now) {
            return blockReasonAt(now);
        }

        private void own(AiRequest current, int retries, boolean reduced) {
            if (stopped) {
                return;
            }
            listener.onAttempt(state.provider.label, state.model, false);
            StringBuilder partial = new StringBuilder();
            call = own.stream(state.model, current, new AiProvider.Listener() {
                @Override
                public void onText(String delta) {
                    partial.append(delta);
                    listener.onDelta(delta);
                }

                @Override
                public void onComplete(AiResult result) {
                    state.recordOwnUsage(result, ModelPricing.priceFor(state));
                    if (state.status == AiState.Status.QUOTA_PAUSED) {
                        // The cooldown ended and a real request passed: the provider works again.
                        state.setStatus(AiState.Status.CONNECTED, null, clock.getAsLong());
                        state.pausedUntilMillis = 0;
                    }
                    saveState.run();
                    finish();
                    listener.onDone(result);
                }

                @Override
                public void onError(AiError error, String text) {
                    if (stopped) {
                        return;
                    }
                    ownFailed(error, text, current, retries, reduced);
                }
            });
        }

        private void ownFailed(AiError error, String partial, AiRequest current, int retries, boolean reduced) {
            boolean hadText = !partial.isEmpty();
            long now = clock.getAsLong();
            switch (error.kind) {
                case CANCELLED:
                    return;
                case SAFETY:
                case OFFLINE:
                    // Never switch providers here: a refusal stays a refusal, and offline nothing works.
                    listener.onAttemptFailed(error, partial);
                    fail(error);
                    return;
                case CONTEXT_OVERFLOW:
                    if (!reduced && !hadText && reducedSupplier != null) {
                        listener.onAttemptFailed(error, partial);
                        listener.onContextReduced();
                        own(reduced(), retries, true);
                        return;
                    }
                    listener.onAttemptFailed(error, partial);
                    giveUpOnOwn(Reason.OTHER, error, reduced ? reduced() : current);
                    return;
                case RATE_LIMIT:
                case PROVIDER:
                case TIMEOUT: {
                    listener.onAttemptFailed(error, partial);
                    long wait = waitBefore(error, retries);
                    if (!hadText && retries < MAX_RETRIES && wait <= MAX_WAIT_MILLIS) {
                        listener.onRetrying(wait);
                        pendingRetry = () -> {
                            pendingRetry = null;
                            own(current, retries + 1, reduced);
                        };
                        poster.postDelayed(pendingRetry, wait);
                        return;
                    }
                    if (error.kind == AiError.Kind.RATE_LIMIT && error.retryAfterMillis > MAX_WAIT_MILLIS) {
                        // The provider asked for a long pause: respect it for the next messages too.
                        state.pausedUntilMillis = now + error.retryAfterMillis;
                        saveState.run();
                    }
                    giveUpOnOwn(Reason.TEMPORARY, error, current);
                    return;
                }
                case QUOTA:
                    state.setStatus(AiState.Status.QUOTA_PAUSED, error.getMessage(), now);
                    state.pausedUntilMillis = now + AiState.QUOTA_COOLDOWN_MILLIS;
                    saveState.run();
                    listener.onAttemptFailed(error, partial);
                    giveUpOnOwn(Reason.QUOTA, error, current);
                    return;
                case INVALID_CREDENTIALS:
                    state.setStatus(AiState.Status.INVALID_KEY, error.getMessage(), now);
                    saveState.run();
                    listener.onAttemptFailed(error, partial);
                    giveUpOnOwn(Reason.INVALID_KEY, error, current);
                    return;
                case PERMISSION:
                    state.setStatus(AiState.Status.NO_PERMISSION, error.getMessage(), now);
                    saveState.run();
                    listener.onAttemptFailed(error, partial);
                    giveUpOnOwn(Reason.PERMISSION, error, current);
                    return;
                case MODEL_UNAVAILABLE:
                    state.setStatus(AiState.Status.MODEL_UNAVAILABLE, error.getMessage(), now);
                    saveState.run();
                    listener.onAttemptFailed(error, partial);
                    giveUpOnOwn(Reason.MODEL, error, current);
                    return;
                default:
                    listener.onAttemptFailed(error, partial);
                    giveUpOnOwn(Reason.OTHER, error, current);
            }
        }

        /** The user's provider can not answer this question: fall back if allowed, else stop. */
        private void giveUpOnOwn(Reason reason, AiError cause, AiRequest current) {
            boolean switching = state.fallbackEnabled && state.fallbackConsented;
            listener.onNotice(reason, switching, cause);
            if (switching) {
                boolean wasReduced = current != request;
                AiRequest next = current;
                if (requests != null) {
                    // Another recipient: its own request, with only what it may receive.
                    recipient[0] = SharePolicy.builtInKey();
                    reducedRequest = null;
                    next = requests.build(recipient[0], wasReduced);
                }
                builtIn(next, true, 0, wasReduced);
            } else {
                fail(cause);
            }
        }

        private void builtIn(AiRequest current, boolean fallback, int retries, boolean reduced) {
            if (stopped) {
                return;
            }
            state.rollOver(clock.getAsLong(), zone);
            if (state.builtInCount >= AiState.BUILT_IN_DAILY_LIMIT) {
                fail(new AiError(AiError.Kind.BUILT_IN_LIMIT, "The built-in AI's daily limit is reached"));
                return;
            }
            state.builtInCount++;
            saveState.run();
            listener.onAttempt(AiProviderType.BUILT_IN.label, BuiltInModel.current(), fallback);
            StringBuilder partial = new StringBuilder();
            call = builtIn.stream(BuiltInModel.current(), current, new AiProvider.Listener() {
                @Override
                public void onText(String delta) {
                    partial.append(delta);
                    listener.onDelta(delta);
                }

                @Override
                public void onComplete(AiResult result) {
                    state.lastModel = result.model;
                    state.lastInputTokens = result.inputTokens;
                    state.lastOutputTokens = result.outputTokens;
                    saveState.run();
                    finish();
                    listener.onDone(result);
                }

                @Override
                public void onError(AiError error, String text) {
                    if (stopped || error.kind == AiError.Kind.CANCELLED) {
                        return;
                    }
                    listener.onAttemptFailed(error, text);
                    boolean noText = text.isEmpty();
                    if (error.kind == AiError.Kind.CONTEXT_OVERFLOW && !reduced && noText && reducedSupplier != null) {
                        listener.onContextReduced();
                        builtIn(reduced(), fallback, retries, true);
                    } else if ((error.kind == AiError.Kind.PROVIDER || error.kind == AiError.Kind.TIMEOUT)
                            && noText && retries < BUILT_IN_RETRIES) {
                        long wait = waitBefore(error, retries);
                        listener.onRetrying(wait);
                        pendingRetry = () -> {
                            pendingRetry = null;
                            builtIn(current, fallback, retries + 1, reduced);
                        };
                        poster.postDelayed(pendingRetry, wait);
                    } else {
                        fail(error);
                    }
                }
            });
        }

        private AiRequest reduced() {
            if (reducedRequest == null) {
                reducedRequest = reducedSupplier.get();
            }
            return reducedRequest;
        }

        private long waitBefore(AiError error, int retries) {
            if (error.retryAfterMillis > 0) {
                return error.retryAfterMillis;
            }
            long base = BACKOFF_MILLIS[Math.min(retries, BACKOFF_MILLIS.length - 1)];
            return base + random.nextInt(500);
        }

        private void fail(AiError error) {
            if (finished) {
                return;
            }
            finish();
            listener.onFailed(error);
        }

        private void finish() {
            finished = true;
            call = null;
        }

        @Override
        public void stop() {
            if (stopped || finished) {
                return;
            }
            stopped = true;
            finished = true;
            if (pendingRetry != null) {
                poster.cancel(pendingRetry);
                pendingRetry = null;
            }
            if (call != null) {
                call.cancel();
                call = null;
            }
        }
    }

    /** Receives the result of "Test connection". */
    public interface TestCallback {
        void onResult(AiState.Status status, AiError error);
    }

    /**
     * Sends the smallest real request to the user's provider and sets the
     * status from what really happened. This is the only way to CONNECTED.
     */
    public static AiProvider.Call testConnection(AiState state, Runnable saveState, AiProvider provider,
                                                 LongSupplier clock, TestCallback callback) {
        return provider.stream(state.model, AiRequest.connectionTest(), new AiProvider.Listener() {
            @Override
            public void onText(String delta) {
            }

            @Override
            public void onComplete(AiResult result) {
                long now = clock.getAsLong();
                state.setStatus(AiState.Status.CONNECTED, null, now);
                state.pausedUntilMillis = 0;
                state.recordOwnUsage(result, ModelPricing.priceFor(state));
                saveState.run();
                callback.onResult(AiState.Status.CONNECTED, null);
            }

            @Override
            public void onError(AiError error, String partial) {
                long now = clock.getAsLong();
                AiState.Status status;
                switch (error.kind) {
                    case INVALID_CREDENTIALS:
                        status = AiState.Status.INVALID_KEY;
                        break;
                    case PERMISSION:
                        status = AiState.Status.NO_PERMISSION;
                        break;
                    case QUOTA:
                        status = AiState.Status.QUOTA_PAUSED;
                        state.pausedUntilMillis = now + AiState.QUOTA_COOLDOWN_MILLIS;
                        break;
                    case MODEL_UNAVAILABLE:
                        status = AiState.Status.MODEL_UNAVAILABLE;
                        break;
                    default:
                        status = AiState.Status.TEST_FAILED;
                }
                state.setStatus(status, error.getMessage(), now);
                saveState.run();
                callback.onResult(status, error);
            }
        });
    }
}
