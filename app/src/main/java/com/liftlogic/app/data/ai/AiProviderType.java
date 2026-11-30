package com.liftlogic.app.data.ai;

/**
 * The AI services the coach can talk to.
 *
 * Only services whose protocol was checked against their official
 * documentation are listed. "OpenAI-compatible" means the
 * service implements OpenAI's Chat Completions endpoint; many services claim
 * this, but the app can only promise it after a successful "Test connection".
 */
public enum AiProviderType {
    /** LiftLogic's own free AI: Gemini through Firebase AI Logic. No key on the phone. */
    BUILT_IN("LiftLogic AI", null, false),
    /** platform.openai.com, Chat Completions API. */
    OPENAI("OpenAI", "https://api.openai.com/v1", false),
    /** console.anthropic.com, Messages API. */
    ANTHROPIC("Anthropic (Claude)", "https://api.anthropic.com/v1", false),
    /** aistudio.google.com, Gemini API (generateContent). */
    GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta", false),
    /** openrouter.ai: OpenAI-compatible, and it has an official sign-in (OAuth PKCE) for apps. */
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", false),
    /** Any other service with an OpenAI-compatible Chat Completions endpoint. */
    CUSTOM("OpenAI-compatible (custom)", null, true);

    public final String label;
    /** The fixed endpoint, or null when the user enters it. */
    public final String defaultBaseUrl;
    /** True when the user enters the endpoint (advanced setting). */
    public final boolean customEndpoint;

    AiProviderType(String label, String defaultBaseUrl, boolean customEndpoint) {
        this.label = label;
        this.defaultBaseUrl = defaultBaseUrl;
        this.customEndpoint = customEndpoint;
    }

    /** The user's own providers, in the order they are offered. */
    public static AiProviderType[] userProviders() {
        return new AiProviderType[]{OPENAI, ANTHROPIC, GEMINI, OPENROUTER, CUSTOM};
    }

    public static AiProviderType fromName(String name) {
        if (name == null) {
            return null;
        }
        try {
            return valueOf(name);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }
}
