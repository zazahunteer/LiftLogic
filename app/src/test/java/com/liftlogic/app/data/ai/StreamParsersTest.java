package com.liftlogic.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Streamed answers in the documented formats of the three APIs.
 */
public class StreamParsersTest {

    @Test
    public void openAiTextUsageAndLength() throws Exception {
        StreamParsers.State state = new StreamParsers.State();
        StreamParsers.openAi(AiProviderType.OPENAI, "{\"model\":\"gpt-x\",\"choices\":[{\"index\":0,\"delta\":"
                + "{\"role\":\"assistant\",\"content\":\"\"},\"finish_reason\":null}]}", state);
        assertEquals("Hel", StreamParsers.openAi(AiProviderType.OPENAI,
                "{\"choices\":[{\"index\":0,\"delta\":{\"content\":\"Hel\"},\"finish_reason\":null}]}", state));
        StreamParsers.openAi(AiProviderType.OPENAI,
                "{\"choices\":[{\"index\":0,\"delta\":{\"content\":\"lo\"},\"finish_reason\":\"length\"}]}", state);
        StreamParsers.openAi(AiProviderType.OPENAI, "{\"choices\":[],\"usage\":{\"prompt_tokens\":812,"
                + "\"completion_tokens\":95,\"total_tokens\":907}}", state);
        AiResult result = state.toResult("fallback");
        assertEquals("Hello", result.text);
        assertEquals(Integer.valueOf(812), result.inputTokens);
        assertEquals(Integer.valueOf(95), result.outputTokens);
        assertTrue(result.truncated);
        assertEquals("gpt-x", result.model);
    }

    @Test
    public void openAiContentFilterIsSafety() throws Exception {
        StreamParsers.State state = new StreamParsers.State();
        StreamParsers.openAi(AiProviderType.OPENAI,
                "{\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"content_filter\"}]}", state);
        assertEquals(AiError.Kind.SAFETY, state.error.kind);
    }

    @Test
    public void openRouterErrorInsideTheStream() throws Exception {
        StreamParsers.State state = new StreamParsers.State();
        StreamParsers.openAi(AiProviderType.OPENROUTER,
                "{\"error\":{\"code\":402,\"message\":\"Insufficient credits\"}}", state);
        assertEquals(AiError.Kind.QUOTA, state.error.kind);
    }

    @Test
    public void anthropicStreamIgnoresThinkingAndReadsUsage() throws Exception {
        StreamParsers.State state = new StreamParsers.State();
        StreamParsers.anthropic("{\"type\":\"message_start\",\"message\":{\"id\":\"msg_1\",\"model\":"
                + "\"claude-opus-5-5\",\"usage\":{\"input_tokens\":640,\"output_tokens\":1}}}", state);
        StreamParsers.anthropic("{\"type\":\"content_block_start\",\"index\":0,\"content_block\":{\"type\":"
                + "\"thinking\",\"thinking\":\"\"}}", state);
        assertNull(StreamParsers.anthropic("{\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":"
                + "\"thinking_delta\",\"thinking\":\"secret\"}}", state));
        assertEquals("Do", StreamParsers.anthropic("{\"type\":\"content_block_delta\",\"index\":1,\"delta\":"
                + "{\"type\":\"text_delta\",\"text\":\"Do\"}}", state));
        StreamParsers.anthropic("{\"type\":\"content_block_delta\",\"index\":1,\"delta\":{\"type\":\"text_delta\","
                + "\"text\":\" 3 sets.\"}}", state);
        StreamParsers.anthropic("{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\"},"
                + "\"usage\":{\"output_tokens\":42}}", state);
        AiResult result = state.toResult("x");
        assertEquals("Do 3 sets.", result.text);
        assertEquals(Integer.valueOf(640), result.inputTokens);
        assertEquals(Integer.valueOf(42), result.outputTokens);
        assertEquals("claude-opus-5-5", result.model);
        assertNull(state.error);
    }

    @Test
    public void anthropicRefusalAndStreamError() throws Exception {
        StreamParsers.State refused = new StreamParsers.State();
        StreamParsers.anthropic("{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"refusal\"},"
                + "\"usage\":{\"output_tokens\":0}}", refused);
        assertEquals(AiError.Kind.SAFETY, refused.error.kind);

        StreamParsers.State overloaded = new StreamParsers.State();
        StreamParsers.anthropic("{\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":"
                + "\"Overloaded\"}}", overloaded);
        assertEquals(AiError.Kind.PROVIDER, overloaded.error.kind);
    }

    @Test
    public void geminiSkipsThoughtsAndCountsThemAsOutput() throws Exception {
        StreamParsers.State state = new StreamParsers.State();
        StreamParsers.gemini("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"plan\",\"thought\":true},"
                + "{\"text\":\"Sleep \"}],\"role\":\"model\"}}],\"modelVersion\":\"gemini-3.5-flash\"}", state);
        StreamParsers.gemini("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"more.\"}],\"role\":\"model\"},"
                + "\"finishReason\":\"MAX_TOKENS\"}],\"usageMetadata\":{\"promptTokenCount\":700,"
                + "\"candidatesTokenCount\":50,\"thoughtsTokenCount\":30}}", state);
        AiResult result = state.toResult("x");
        assertEquals("Sleep more.", result.text);
        assertEquals(Integer.valueOf(700), result.inputTokens);
        assertEquals(Integer.valueOf(80), result.outputTokens);
        assertTrue(result.truncated);
    }

    @Test
    public void geminiSafetyStops() throws Exception {
        StreamParsers.State blocked = new StreamParsers.State();
        StreamParsers.gemini("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}", blocked);
        assertEquals(AiError.Kind.SAFETY, blocked.error.kind);

        StreamParsers.State stopped = new StreamParsers.State();
        StreamParsers.gemini("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Part\"}]},"
                + "\"finishReason\":\"PROHIBITED_CONTENT\"}]}", stopped);
        assertEquals(AiError.Kind.SAFETY, stopped.error.kind);
        assertEquals("Part", stopped.text.toString());
    }
}
