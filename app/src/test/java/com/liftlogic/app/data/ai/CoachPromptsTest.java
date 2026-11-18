package com.liftlogic.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Conversation history: only recent, finished messages are sent, they
 * alternate, the current question is never sent twice, and the system prompt
 * never changes.
 */
public class CoachPromptsTest {

    private long id = 1;

    private ChatMessage user(String text) {
        return ChatMessage.user(id++, text, 0);
    }

    private ChatMessage answer(String text, ChatMessage.Status status, boolean fallback) {
        return new ChatMessage(id++, ChatMessage.Role.ASSISTANT, text, status, "P", "m", fallback, 0);
    }

    @Test
    public void windowSkipsNoticesPartialsAndUnanswered() {
        List<ChatMessage> history = new ArrayList<>();
        history.add(user("Q1"));
        history.add(answer("Half", ChatMessage.Status.INTERRUPTED, false));
        history.add(ChatMessage.notice(id++, "Switched to built-in", 0));
        history.add(answer("Full from fallback", ChatMessage.Status.COMPLETE, true));
        ChatMessage unanswered = user("Q2");
        unanswered.setStatus(ChatMessage.Status.UNANSWERED);
        history.add(unanswered);

        List<AiRequest.Turn> turns = CoachPrompts.window(history);
        assertEquals(2, turns.size());
        assertTrue(turns.get(0).fromUser);
        assertEquals("Q1", turns.get(0).text);
        assertEquals("Full from fallback", turns.get(1).text);
    }

    @Test
    public void retriedQuestionIsNotDuplicated() {
        List<ChatMessage> history = new ArrayList<>();
        history.add(user("Q1"));
        history.add(answer("A1", ChatMessage.Status.COMPLETE, false));
        AiRequest request = CoachPrompts.chat("ctx", history, "Q2", false, false);
        int count = 0;
        for (AiRequest.Turn turn : request.turns) {
            count += turn.text.contains("Q2") ? 1 : 0;
        }
        assertEquals(1, count);
        assertTrue(request.turns.get(request.turns.size() - 1).fromUser);
    }

    @Test
    public void onlyRecentMessagesAndASummaryOfOlderOnes() {
        List<ChatMessage> history = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            history.add(user("Question number " + i));
            history.add(answer("Answer " + i, ChatMessage.Status.COMPLETE, false));
        }
        List<AiRequest.Turn> turns = CoachPrompts.window(history);
        assertEquals(CoachPrompts.HISTORY_MESSAGES, turns.size());
        assertEquals("Question number 8", turns.get(0).text);
        String summary = CoachPrompts.summary(history);
        assertTrue(summary.contains("Question number 7"));
        assertFalse(summary.contains("Question number 8"));
        assertNull(CoachPrompts.summary(new ArrayList<ChatMessage>()));
    }

    @Test
    public void reducedRequestHasNoHistory() {
        List<ChatMessage> history = new ArrayList<>();
        history.add(user("Q1"));
        history.add(answer("A1", ChatMessage.Status.COMPLETE, false));
        AiRequest reduced = CoachPrompts.chat("ctx", history, "Q2", false, true);
        assertEquals(1, reduced.turns.size());
    }

    @Test
    public void systemPromptIsStableAndDataIsSeparate() {
        AiRequest a = CoachPrompts.chat("data A", new ArrayList<ChatMessage>(), "x", false, false);
        AiRequest b = CoachPrompts.chat("data B", new ArrayList<ChatMessage>(), "y", true, false);
        assertEquals(a.system, b.system);
        assertFalse(a.system.contains("data A"));
        assertTrue(a.turns.get(0).text.contains("<context_packet"));
        assertEquals(CoachPrompts.OUTPUT_TOKENS, a.maxOutputTokens);
        assertEquals(CoachPrompts.OUTPUT_TOKENS_DETAILED, b.maxOutputTokens);
        System.out.println("system prompt chars: " + a.system.length());
    }

    @Test
    public void requestSizeLimitDropsOldHistoryFirst() {
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            big.append("long text ");
        }
        List<ChatMessage> history = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            history.add(user(big.toString()));
            history.add(answer(big.toString(), ChatMessage.Status.COMPLETE, false));
        }
        AiRequest request = CoachPrompts.chat("ctx", history, "Q", false, false);
        assertTrue(request.totalChars() <= CoachPrompts.MAX_REQUEST_CHARS);
        assertTrue(request.turns.get(0).fromUser);
        assertTrue(request.turns.get(request.turns.size() - 1).text.contains("Question: Q"));
    }

    @Test
    public void longQuestionIsCut() {
        StringBuilder longQuestion = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            longQuestion.append('a');
        }
        AiRequest request = CoachPrompts.chat("ctx", new ArrayList<ChatMessage>(), longQuestion.toString(), false,
                false);
        assertTrue(request.turns.get(0).text.length() < CoachPrompts.MAX_QUESTION_CHARS + 400);
    }
}
