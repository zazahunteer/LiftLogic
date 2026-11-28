package com.liftlogic.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * The fallback and retry rules of {@link CoachRouter}, with scripted fake
 * providers: quota, rate limits with Retry-After, invalid keys, context
 * overflow, no internet, safety refusals, interrupted streams, "Stop", the
 * budget, the built-in daily limit and the connection test.
 */
public class CoachRouterTest {

    /** Runs posted code at once; delayed code waits until the test runs it. */
    static final class FakePoster implements Poster {
        final List<Runnable> delayed = new ArrayList<>();
        final List<Long> delays = new ArrayList<>();

        @Override
        public void post(Runnable task) {
            task.run();
        }

        @Override
        public void postDelayed(Runnable task, long delayMillis) {
            delayed.add(task);
            delays.add(delayMillis);
        }

        @Override
        public void cancel(Runnable task) {
            delayed.remove(task);
        }

        void runDelayed() {
            while (!delayed.isEmpty()) {
                delayed.remove(0).run();
            }
        }
    }

    /** A provider that answers from a script, one step per request. */
    static final class FakeProvider implements AiProvider {
        final AiProviderType type;
        final Deque<Consumer<Listener>> script = new ArrayDeque<>();
        final List<AiRequest> requests = new ArrayList<>();
        int cancelled;

        FakeProvider(AiProviderType type) {
            this.type = type;
        }

        FakeProvider answers(String text, int in, int out) {
            script.add(listener -> {
                listener.onText(text);
                listener.onComplete(new AiResult(text, in, out, false, type == AiProviderType.BUILT_IN
                        ? BuiltInModel.DEFAULT : "claude-opus-5-5"));
            });
            return this;
        }

        FakeProvider fails(AiError error) {
            script.add(listener -> listener.onError(error, ""));
            return this;
        }

        FakeProvider failsAfter(String partial, AiError error) {
            script.add(listener -> {
                listener.onText(partial);
                listener.onError(error, partial);
            });
            return this;
        }

        FakeProvider hangs() {
            script.add(listener -> { });
            return this;
        }

        @Override
        public AiProviderType type() {
            return type;
        }

        @Override
        public Call stream(String model, AiRequest request, Listener listener) {
            requests.add(request);
            Consumer<Listener> step = script.poll();
            if (step == null) {
                throw new AssertionError("Unexpected request to " + type);
            }
            step.accept(listener);
            return () -> cancelled++;
        }

        @Override
        public void listModels(ModelsCallback callback) {
            callback.onModels(Collections.singletonList("m"));
        }
    }

    /** Remembers everything the chat screen would be told. */
    static final class Recorder implements CoachRouter.Listener {
        final List<String> events = new ArrayList<>();
        final List<Boolean> attemptsFallback = new ArrayList<>();
        final List<CoachRouter.Reason> notices = new ArrayList<>();
        final List<Boolean> switched = new ArrayList<>();
        AiResult done;
        AiError failed;
        final StringBuilder text = new StringBuilder();

        @Override
        public void onAttempt(String providerLabel, String model, boolean fallback) {
            events.add("attempt:" + providerLabel + (fallback ? ":fallback" : ""));
            attemptsFallback.add(fallback);
        }

        @Override
        public void onDelta(String delta) {
            text.append(delta);
        }

        @Override
        public void onAttemptFailed(AiError error, String partial) {
            events.add("failed:" + error.kind + (partial.isEmpty() ? "" : ":partial"));
        }

        @Override
        public void onNotice(CoachRouter.Reason reason, boolean switchedNow, AiError cause) {
            events.add("notice:" + reason + (switchedNow ? ":switched" : ""));
            notices.add(reason);
            switched.add(switchedNow);
        }

        @Override
        public void onRetrying(long delayMillis) {
            events.add("retry:" + delayMillis);
        }

        @Override
        public void onContextReduced() {
            events.add("reduced");
        }

        @Override
        public void onDone(AiResult result) {
            done = result;
            events.add("done");
        }

        @Override
        public void onFailed(AiError error) {
            failed = error;
            events.add("final:" + error.kind);
        }
    }

    private AiState state;
    private FakeProvider own;
    private FakeProvider builtIn;
    private FakePoster poster;
    private long now;
    private int saves;
    private AiRequest request;
    private AiRequest reduced;

    @Before
    public void setUp() {
        state = new AiState();
        state.mode = AiState.Mode.OWN;
        state.provider = AiProviderType.ANTHROPIC;
        state.model = "claude-opus-5-5";
        state.status = AiState.Status.CONNECTED;
        own = new FakeProvider(AiProviderType.ANTHROPIC);
        builtIn = new FakeProvider(AiProviderType.BUILT_IN);
        poster = new FakePoster();
        now = 1_763_200_000_000L;
        List<AiRequest.Turn> turns = new ArrayList<>();
        turns.add(new AiRequest.Turn(true, "Long question with data"));
        request = new AiRequest("system", turns, 600, false);
        List<AiRequest.Turn> small = new ArrayList<>();
        small.add(new AiRequest.Turn(true, "Short"));
        reduced = new AiRequest("system", small, 600, false);
    }

    private CoachRouter router() {
        return new CoachRouter(state, () -> saves++, own, builtIn, poster, () -> now, ZoneId.of("UTC"),
                new Random(1));
    }

    private Recorder send() {
        Recorder recorder = new Recorder();
        router().send(request, () -> reduced, recorder);
        return recorder;
    }

    private void enableFallback() {
        state.fallbackEnabled = true;
        state.fallbackConsented = true;
    }

    private static AiError error(AiError.Kind kind) {
        return new AiError(kind, "test");
    }

    @Test
    public void builtInModeNeverTouchesTheOwnProvider() {
        state.mode = AiState.Mode.BUILT_IN;
        builtIn.answers("Hi", 10, 5);
        Recorder recorder = send();
        assertEquals("Hi", recorder.done.text);
        assertEquals(0, own.requests.size());
        assertEquals(1, state.builtInCount);
    }

    @Test
    public void connectedProviderAnswersAndUsageIsCounted() {
        own.answers("Bench 3x5", 1000, 100);
        Recorder recorder = send();
        assertEquals("Bench 3x5", recorder.done.text);
        assertEquals(0, builtIn.requests.size());
        assertEquals(1000, state.monthInputTokens);
        assertEquals(100, state.monthOutputTokens);
        // Claude Opus 5.5: $4 / $20 per million tokens.
        assertEquals(1000 * 4e-6 + 100 * 20e-6, state.monthCostUsd, 1e-9);
    }

    @Test
    public void quotaWithFallbackSwitchesAndPausesTheProvider() {
        enableFallback();
        own.fails(new AiError(AiError.Kind.QUOTA, 429, "insufficient_quota", "quota", 0));
        builtIn.answers("Built-in answer", 10, 5).answers("Second", 10, 5);
        Recorder first = send();
        assertEquals(CoachRouter.Reason.QUOTA, first.notices.get(0));
        assertTrue(first.switched.get(0));
        assertEquals("Built-in answer", first.done.text);
        assertEquals(Boolean.TRUE, first.attemptsFallback.get(1));
        assertEquals(AiState.Status.QUOTA_PAUSED, state.status);
        assertEquals(now + AiState.QUOTA_COOLDOWN_MILLIS, state.pausedUntilMillis);

        // The next message does not ask the paid provider again.
        Recorder second = send();
        assertEquals(1, own.requests.size());
        assertEquals("Second", second.done.text);
        assertEquals(CoachRouter.Reason.QUOTA, second.notices.get(0));
    }

    @Test
    public void quotaWithoutFallbackStopsWithoutBuiltIn() {
        own.fails(error(AiError.Kind.QUOTA));
        Recorder recorder = send();
        assertEquals(AiError.Kind.QUOTA, recorder.failed.kind);
        assertFalse(recorder.switched.get(0));
        assertEquals(0, builtIn.requests.size());
    }

    @Test
    public void afterTheCooldownOneRealRequestDecides() {
        state.status = AiState.Status.QUOTA_PAUSED;
        state.pausedUntilMillis = now - 1;
        own.answers("Works again", 10, 5);
        Recorder recorder = send();
        assertEquals("Works again", recorder.done.text);
        assertEquals(AiState.Status.CONNECTED, state.status);
        assertEquals(0, state.pausedUntilMillis);
    }

    @Test
    public void rateLimitRetriesWithRetryAfterThenSucceeds() {
        AiError limited = new AiError(AiError.Kind.RATE_LIMIT, 429, "rate_limit_error", "slow", 2000);
        own.fails(limited).fails(limited).answers("Finally", 10, 5);
        Recorder recorder = send();
        assertNull(recorder.done);
        poster.runDelayed();
        assertEquals("Finally", recorder.done.text);
        assertEquals(3, own.requests.size());
        assertEquals(Arrays.asList(2000L, 2000L), poster.delays);
    }

    @Test
    public void retriesAreBoundedThenFallback() {
        enableFallback();
        AiError busy = new AiError(AiError.Kind.PROVIDER, 529, "overloaded_error", "busy", 0);
        own.fails(busy).fails(busy).fails(busy);
        builtIn.answers("Fallback", 1, 1);
        Recorder recorder = send();
        poster.runDelayed();
        assertEquals(1 + CoachRouter.MAX_RETRIES, own.requests.size());
        assertEquals("Fallback", recorder.done.text);
        assertTrue(recorder.events.contains("notice:TEMPORARY:switched"));
        // Exponential backoff with a little randomness: 1 s then 3 s, plus less than 0.5 s.
        assertTrue(poster.delays.get(0) >= 1000 && poster.delays.get(0) < 1500);
        assertTrue(poster.delays.get(1) >= 3000 && poster.delays.get(1) < 3500);
    }

    @Test
    public void longRetryAfterIsNotWaitedButRespected() {
        enableFallback();
        own.fails(new AiError(AiError.Kind.RATE_LIMIT, 429, null, "wait", 60_000));
        builtIn.answers("Now", 1, 1).answers("Again", 1, 1);
        send();
        assertTrue(poster.delays.isEmpty());
        assertEquals(now + 60_000, state.pausedUntilMillis);
        Recorder next = send();
        assertEquals(1, own.requests.size());
        assertEquals(CoachRouter.Reason.PAUSED, next.notices.get(0));
    }

    @Test
    public void invalidKeyIsRememberedAndNotRetried() {
        enableFallback();
        own.fails(error(AiError.Kind.INVALID_CREDENTIALS));
        builtIn.answers("A", 1, 1).answers("B", 1, 1);
        Recorder first = send();
        assertEquals(AiState.Status.INVALID_KEY, state.status);
        assertEquals(CoachRouter.Reason.INVALID_KEY, first.notices.get(0));
        send();
        assertEquals(1, own.requests.size());
    }

    @Test
    public void contextOverflowIsRetriedOnceWithLessContext() {
        own.fails(error(AiError.Kind.CONTEXT_OVERFLOW)).answers("Short answer", 1, 1);
        Recorder recorder = send();
        assertEquals("Short answer", recorder.done.text);
        assertTrue(recorder.events.contains("reduced"));
        assertEquals("Short", own.requests.get(1).turns.get(0).text);
    }

    @Test
    public void contextOverflowTwiceFallsBackWithTheSmallRequest() {
        enableFallback();
        own.fails(error(AiError.Kind.CONTEXT_OVERFLOW)).fails(error(AiError.Kind.CONTEXT_OVERFLOW));
        builtIn.answers("Built-in", 1, 1);
        Recorder recorder = send();
        assertEquals("Built-in", recorder.done.text);
        assertEquals(2, own.requests.size());
        assertEquals("Short", builtIn.requests.get(0).turns.get(0).text);
    }

    @Test
    public void offlineNeverFallsBack() {
        enableFallback();
        own.fails(error(AiError.Kind.OFFLINE));
        Recorder recorder = send();
        assertEquals(AiError.Kind.OFFLINE, recorder.failed.kind);
        assertEquals(0, builtIn.requests.size());
        assertTrue(recorder.notices.isEmpty());
    }

    @Test
    public void safetyRefusalIsNeverBypassed() {
        enableFallback();
        own.fails(error(AiError.Kind.SAFETY));
        Recorder recorder = send();
        assertEquals(AiError.Kind.SAFETY, recorder.failed.kind);
        assertEquals(0, builtIn.requests.size());
    }

    @Test
    public void brokenStreamKeepsPartTextAndFallbackIsSeparate() {
        enableFallback();
        own.failsAfter("Half an ans", error(AiError.Kind.PROVIDER));
        builtIn.answers("Whole answer", 1, 1);
        Recorder recorder = send();
        // No retry after text arrived; the partial bubble is closed, the fallback starts a new one.
        assertEquals(1, own.requests.size());
        assertTrue(recorder.events.contains("failed:PROVIDER:partial"));
        assertEquals(Arrays.asList(false, true), recorder.attemptsFallback);
        assertEquals("Whole answer", recorder.done.text);
    }

    @Test
    public void stopCancelsTheCallAndAnyPendingRetry() {
        own.hangs();
        Recorder recorder = new Recorder();
        CoachRouter.Handle handle = router().send(request, () -> reduced, recorder);
        handle.stop();
        assertEquals(1, own.cancelled);

        own.fails(new AiError(AiError.Kind.RATE_LIMIT, 429, null, "slow", 1000));
        Recorder second = new Recorder();
        CoachRouter.Handle retrying = router().send(request, () -> reduced, second);
        retrying.stop();
        assertTrue(poster.delayed.isEmpty());
        assertNull(second.done);
        assertNull(second.failed);
    }

    @Test
    public void untestedKeyIsNotUsed() {
        state.status = AiState.Status.KEY_SAVED;
        enableFallback();
        builtIn.answers("Built-in", 1, 1);
        Recorder recorder = send();
        assertEquals(0, own.requests.size());
        assertEquals(CoachRouter.Reason.NOT_CONNECTED, recorder.notices.get(0));
    }

    @Test
    public void budgetStopsThePaidProvider() {
        state.monthlyTokenLimit = 1000;
        state.usageMonth = "2025-11";
        state.rollOver(now, ZoneId.of("UTC"));
        state.monthInputTokens = 900;
        state.monthOutputTokens = 200;
        Recorder recorder = send();
        assertEquals(0, own.requests.size());
        assertEquals(CoachRouter.Reason.BUDGET, recorder.notices.get(0));
        assertEquals(AiError.Kind.UNAVAILABLE, recorder.failed.kind);
    }

    @Test
    public void builtInDailyLimit() {
        state.mode = AiState.Mode.BUILT_IN;
        state.rollOver(now, ZoneId.of("UTC"));
        state.builtInCount = AiState.BUILT_IN_DAILY_LIMIT;
        Recorder recorder = send();
        assertEquals(AiError.Kind.BUILT_IN_LIMIT, recorder.failed.kind);
        assertEquals(0, builtIn.requests.size());
    }

    @Test
    public void unavailableBuiltInDuringFallbackEndsWithoutLoop() {
        enableFallback();
        own.fails(error(AiError.Kind.QUOTA));
        builtIn.fails(error(AiError.Kind.UNAVAILABLE));
        Recorder recorder = send();
        assertEquals(AiError.Kind.UNAVAILABLE, recorder.failed.kind);
        assertEquals(1, own.requests.size());
        assertEquals(1, builtIn.requests.size());
    }

    @Test
    public void builtInRetriesOnceOnAProviderError() {
        state.mode = AiState.Mode.BUILT_IN;
        builtIn.fails(error(AiError.Kind.PROVIDER)).answers("OK", 1, 1);
        Recorder recorder = send();
        poster.runDelayed();
        assertEquals("OK", recorder.done.text);
        assertEquals(2, builtIn.requests.size());
    }

    @Test
    public void connectionTestIsTheOnlyWayToConnected() {
        state.status = AiState.Status.KEY_SAVED;
        own.answers("OK", 12, 1);
        AiState.Status[] result = new AiState.Status[1];
        CoachRouter.testConnection(state, () -> saves++, own, () -> now, (status, error) -> result[0] = status);
        assertEquals(AiState.Status.CONNECTED, result[0]);
        assertEquals(AiState.Status.CONNECTED, state.status);
        assertTrue(own.requests.get(0).connectionTest);
        assertTrue(own.requests.get(0).maxOutputTokens <= 16);
    }

    @Test
    public void connectionTestFailuresSetTheRightStatus() {
        own.fails(error(AiError.Kind.INVALID_CREDENTIALS)).fails(error(AiError.Kind.QUOTA))
                .fails(error(AiError.Kind.MODEL_UNAVAILABLE)).fails(error(AiError.Kind.TIMEOUT));
        AiState.Status[] expected = {AiState.Status.INVALID_KEY, AiState.Status.QUOTA_PAUSED,
                AiState.Status.MODEL_UNAVAILABLE, AiState.Status.TEST_FAILED};
        for (AiState.Status status : expected) {
            CoachRouter.testConnection(state, () -> saves++, own, () -> now, (s, e) -> { });
            assertEquals(status, state.status);
        }
    }
}
