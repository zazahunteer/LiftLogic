package com.liftlogic.app.data.ai;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Prices per million tokens, used only to estimate the cost of answers.
 *
 * The app knows prices only where they were checked: Anthropic's first-party
 * API prices for the current Claude models (Anthropic's model table). For every other model the cost is "unknown" unless the user
 * types the prices from their provider's price page. No price is guessed.
 */
public final class ModelPricing {

    /** US dollars per million input and output tokens. */
    public static final class Price {
        public final double inputPerMillion;
        public final double outputPerMillion;
        /** True when the user typed it, false when it is the app's checked list. */
        public final boolean userEntered;

        public Price(double inputPerMillion, double outputPerMillion, boolean userEntered) {
            this.inputPerMillion = inputPerMillion;
            this.outputPerMillion = outputPerMillion;
            this.userEntered = userEntered;
        }

        public double cost(long inputTokens, long outputTokens) {
            return inputTokens * inputPerMillion / 1_000_000.0 + outputTokens * outputPerMillion / 1_000_000.0;
        }
    }

    private static final Map<String, double[]> ANTHROPIC = new HashMap<>();

    static {
        ANTHROPIC.put("claude-fable-5-2", new double[]{8, 40});
        ANTHROPIC.put("claude-fable-5-1", new double[]{10, 50});
        ANTHROPIC.put("claude-fable-5", new double[]{10, 50});
        ANTHROPIC.put("claude-opus-5-5", new double[]{4, 20});
        ANTHROPIC.put("claude-opus-5", new double[]{5, 25});
        ANTHROPIC.put("claude-opus-4-8", new double[]{5, 25});
        ANTHROPIC.put("claude-opus-4-7", new double[]{5, 25});
        ANTHROPIC.put("claude-opus-4-6", new double[]{5, 25});
        ANTHROPIC.put("claude-sonnet-5-5", new double[]{2, 10});
        ANTHROPIC.put("claude-sonnet-5", new double[]{2, 10});
        ANTHROPIC.put("claude-sonnet-4-6", new double[]{3, 15});
        // Haiku 5.5: this price holds for prompts up to 100K tokens; the coach's prompts are far smaller.
        ANTHROPIC.put("claude-haiku-5-5", new double[]{0.10, 0.50});
        ANTHROPIC.put("claude-haiku-4-5", new double[]{1, 5});
    }

    private ModelPricing() {
    }

    /** The price to use, or null when it is unknown. */
    public static Price priceFor(AiState state) {
        if (state.priceInPerMillion > 0 || state.priceOutPerMillion > 0) {
            return new Price(state.priceInPerMillion, state.priceOutPerMillion, true);
        }
        return knownPrice(state.provider, state.model);
    }

    public static Price knownPrice(AiProviderType provider, String model) {
        if (provider != AiProviderType.ANTHROPIC || model == null) {
            return null;
        }
        double[] price = ANTHROPIC.get(model.toLowerCase(Locale.US));
        return price == null ? null : new Price(price[0], price[1], false);
    }
}
