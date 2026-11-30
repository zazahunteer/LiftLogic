package com.liftlogic.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.ZoneId;

/**
 * Saved AI settings, monthly usage, prices and per-user separation.
 */
public class AiStateTest {

    @Test
    public void jsonRoundTripKeepsEverythingButNoKey() {
        AiState state = new AiState();
        state.mode = AiState.Mode.OWN;
        state.provider = AiProviderType.CUSTOM;
        state.model = "my-model";
        state.baseUrl = "https://api.example.com/v1";
        state.fallbackConsented = true;
        state.fallbackEnabled = true;
        state.status = AiState.Status.QUOTA_PAUSED;
        state.pausedUntilMillis = 123;
        state.budgetUsd = 5;
        state.monthInputTokens = 1000;
        state.lastInputTokens = 10;
        String json = state.toJson();
        assertFalse(json.toLowerCase().contains("key\""));
        AiState back = AiState.fromJson(json);
        assertEquals(AiState.Mode.OWN, back.mode);
        assertEquals(AiProviderType.CUSTOM, back.provider);
        assertEquals("https://api.example.com/v1", back.baseUrl);
        assertTrue(back.fallbackEnabled);
        assertEquals(AiState.Status.QUOTA_PAUSED, back.status);
        assertEquals(123, back.pausedUntilMillis);
        assertEquals(5, back.budgetUsd, 0);
        assertEquals(Integer.valueOf(10), back.lastInputTokens);
        assertNull(back.lastOutputTokens);
    }

    @Test
    public void fallbackNeedsConsent() {
        AiState state = new AiState();
        state.fallbackEnabled = true;
        state.fallbackConsented = false;
        assertFalse(AiState.fromJson(state.toJson()).fallbackEnabled);
    }

    @Test
    public void brokenJsonGivesSafeDefaults() {
        AiState state = AiState.fromJson("{not json");
        assertEquals(AiState.Mode.BUILT_IN, state.mode);
        assertEquals(AiState.Status.NOT_SET_UP, state.status);
    }

    @Test
    public void newMonthAndNewDayResetCounters() {
        AiState state = new AiState();
        ZoneId utc = ZoneId.of("UTC");
        long november = 1_763_200_000_000L; // 2025-11-15
        state.rollOver(november, utc);
        state.monthInputTokens = 500;
        state.builtInCount = 7;
        state.rollOver(november + 3600_000, utc);
        assertEquals(500, state.monthInputTokens);
        assertEquals(7, state.builtInCount);
        state.rollOver(november + 20L * 24 * 3600_000, utc);
        assertEquals(0, state.monthInputTokens);
        assertEquals(0, state.builtInCount);
    }

    @Test
    public void usageWithUnknownPriceOrUnknownTokens() {
        AiState state = new AiState();
        state.recordOwnUsage(new AiResult("x", 100, 50, false, "m"), null);
        assertEquals(1, state.monthUnpricedRequests);
        assertEquals(0, state.monthCostUsd, 0);
        state.recordOwnUsage(new AiResult("x", null, null, false, "m"), null);
        assertEquals(1, state.monthUnreportedRequests);
        assertEquals(150, state.monthInputTokens + state.monthOutputTokens);
    }

    @Test
    public void pricesOnlyWhereKnownOrTyped() {
        AiState state = new AiState();
        state.provider = AiProviderType.OPENAI;
        state.model = "gpt-something";
        assertNull(ModelPricing.priceFor(state));
        state.priceInPerMillion = 1.5;
        state.priceOutPerMillion = 6;
        assertTrue(ModelPricing.priceFor(state).userEntered);
        assertEquals(1.5e-6 * 1000 + 6e-6 * 100, ModelPricing.priceFor(state).cost(1000, 100), 1e-12);
        assertEquals(4, ModelPricing.knownPrice(AiProviderType.ANTHROPIC, "claude-opus-5-5").inputPerMillion, 0);
        assertNull(ModelPricing.knownPrice(AiProviderType.ANTHROPIC, "claude-unknown"));
    }

    @Test
    public void usersGetSeparateScopes() {
        assertNotEquals(UserScope.of("user-a"), UserScope.of("user-b"));
        assertEquals(UserScope.of("user-a"), UserScope.of("user-a"));
        assertFalse(UserScope.of("user-a").contains("user-a"));
    }

    @Test
    public void openRouterPkceChallengeMatchesTheStandardExample() throws Exception {
        // RFC 7636, appendix B.
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
                OpenRouterAuth.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
    }

    @Test
    public void adapterDetails() {
        assertTrue(AnthropicProvider.supportsEffort("claude-opus-5-5"));
        assertTrue(AnthropicProvider.supportsEffort("claude-sonnet-4-6"));
        assertFalse(AnthropicProvider.supportsEffort("claude-haiku-4-5"));
        assertTrue(OpenAiCompatibleProvider.openAiChatModel("gpt-5"));
        assertFalse(OpenAiCompatibleProvider.openAiChatModel("gpt-4o-realtime-preview"));
        assertFalse(OpenAiCompatibleProvider.openAiChatModel("text-embedding-3-small"));
        assertTrue(OpenAiCompatibleProvider.reasoningModel("o4-mini"));
        assertFalse(OpenAiCompatibleProvider.reasoningModel("gpt-4.1"));
    }
}
