package com.liftlogic.app.data.ai;

/**
 * A finished answer and what it really cost in tokens.
 *
 * Token numbers are the provider's own count. When a provider did not send
 * them, they stay null ("unknown"), they are never estimated here.
 */
public final class AiResult {

    public final String text;
    public final Integer inputTokens;
    public final Integer outputTokens;
    /** True when the answer stopped at the output limit. */
    public final boolean truncated;
    /** The model that answered, as the provider named it. */
    public final String model;

    public AiResult(String text, Integer inputTokens, Integer outputTokens, boolean truncated, String model) {
        this.text = text;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.truncated = truncated;
        this.model = model;
    }

    public boolean usageKnown() {
        return inputTokens != null && outputTokens != null;
    }
}
