package com.liftlogic.app.ui;

import android.view.View;

import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ai.AiRequest;
import com.liftlogic.app.data.ai.AiSession;
import com.liftlogic.app.data.ai.ChatMessage;
import com.liftlogic.app.data.ai.CoachContext;
import com.liftlogic.app.data.ai.CoachPacket;
import com.liftlogic.app.data.ai.CoachPrompts;
import com.liftlogic.app.data.ai.CoachRouter;
import com.liftlogic.app.data.ai.QuestionTopics;

import java.util.ArrayList;
import java.util.List;

/**
 * The conversation with the coach. A question is saved before it is sent, so it survives
 * a lost connection and can be sent again without being duplicated.
 */
final class CoachChat {
    private final CoachFragment coach;
    private final AiSession session;
    private final List<ChatMessage> messages = new ArrayList<>();
    private final ChatRows rows;
    private final ChatInput input;
    private long nextId = 1;
    private CoachRouter.Handle handle;
    /** True from sending a question until its run ends (also when the run ends at once). */
    private boolean running;
    private ChatMessage currentQuestion;
    private ChatMessage currentAnswer;
    private SentData answered;

    CoachChat(CoachFragment coach, AiSession session, View root) {
        this.coach = coach;
        this.session = session;
        rows = new ChatRows(coach, this, root.findViewById(R.id.chatContainer));
        input = new ChatInput(coach, root, this::sendQuestion, this::stop);
    }

    /** Shows the conversation that is stored on the phone. */
    void load() {
        for (ChatMessage message : session.chat().load()) {
            messages.add(message);
            nextId = Math.max(nextId, message.getId() + 1);
            rows.add(message);
        }
    }

    void close() {
        if (handle != null) {
            stop();
        }
        rows.clear();
        messages.clear();
    }

    List<ChatMessage> messages() {
        return messages;
    }

    boolean isRunning() {
        return running;
    }

    boolean isCurrent(ChatMessage message) {
        return message == currentQuestion;
    }

    SentData answered() {
        return answered;
    }

    void forgetAnswered() {
        answered = null;
    }

    ChatInput input() {
        return input;
    }

    void updateStarters() {
        input.showStarters(messages.isEmpty() && !coach.notSetUp(), AppData.get().finishedWorkouts().isEmpty());
    }

    /** The status row changed: who can answer decides what can be sent again. */
    void refresh() {
        input.update();
        for (ChatMessage message : messages) {
            rows.refresh(message);
        }
    }

    /** What the draft would send to this recipient, or null without a draft. */
    SentData preview(String recipient) {
        String draft = input.draft();
        if (draft.isEmpty()) {
            return null;
        }
        CoachContext.Data data = session.data();
        SentData preview = new SentData();
        request(data, draft, messages, recipient, false, preview);
        return preview;
    }

    private void sendQuestion() {
        String question = input.draft();
        if (question.isEmpty() || running || !coach.canAnswer()) {
            return;
        }
        input.clear();
        ChatMessage message = ChatMessage.user(nextId++, question, System.currentTimeMillis());
        message.setStatus(ChatMessage.Status.UNANSWERED);
        add(message);
        coach.scrollDown(true);
        ask(message);
    }

    /** Sends a question that is already in the chat (new, or again after a failure). */
    void ask(ChatMessage question) {
        if (!coach.sharing().isDecided()) {
            question.setStatus(ChatMessage.Status.UNANSWERED);
            rows.refresh(question);
            session.chat().save(messages);
            coach.sharing().ask(() -> ask(question));
            return;
        }
        if (question.getStatus() == ChatMessage.Status.UNANSWERED) {
            removeOldNotices(question);
        }
        currentQuestion = question;
        question.setRetryDetail(null);
        question.setStatus(ChatMessage.Status.UNANSWERED);
        rows.refresh(question);
        input.setBusy(true);
        running = true;
        if (!running && currentQuestion == null) {
            rows.refresh(question);
        }
    }

    private AiRequest request(CoachContext.Data data, String question, List<ChatMessage> history, String recipient,
            boolean reduced, SentData sent) {
        QuestionTopics topics = QuestionTopics.of(question, CoachContext.knownExercises(data));
        sent.packet = session.packet(data, topics, CoachPacket.Mode.CHAT, question, recipient, reduced);
        AiRequest request = CoachPrompts.chat(sent.packet.text(), history, question, topics.detailed, reduced,
                session.state().sharingSince(recipient));
        sent.historyTurns = request.turns.size() - 1;
        sent.historySummary = !request.turns.isEmpty()
                && request.turns.get(request.turns.size() - 1).text.contains("\n<earlier_conversation>");
        return request;
    }

    /** Sent again: the notices of the earlier failed tries no longer apply. */
    private void removeOldNotices(ChatMessage question) {
        int first = messages.indexOf(question) + 1;
        while (first < messages.size() && messages.get(first).getRole() == ChatMessage.Role.NOTICE) {
            remove(messages.get(first));
        }
    }

    /** Ends the bubble that is being written. An empty bubble is removed, so nothing blank stays. */
    private void closeAnswer(ChatMessage.Status status) {
        if (currentAnswer == null) {
            return;
        }
        if (currentAnswer.getText().trim().isEmpty()) {
            remove(currentAnswer);
        } else {
            currentAnswer.setStatus(status);
            rows.refresh(currentAnswer);
        }
        currentAnswer = null;
        session.chat().save(messages);
    }

    private void stop() {
        if (handle == null) {
            return;
        }
        handle.stop();
        boolean hasText = currentAnswer != null && !currentAnswer.getText().trim().isEmpty();
        closeAnswer(ChatMessage.Status.STOPPED);
        if (currentQuestion != null) {
            currentQuestion.setStatus(hasText ? ChatMessage.Status.COMPLETE : ChatMessage.Status.UNANSWERED);
            rows.refresh(currentQuestion);
        }
        finishRun();
    }

    private void finishRun() {
        ChatMessage question = currentQuestion;
        running = false;
        handle = null;
        currentQuestion = null;
        if (question != null) {
            rows.refresh(question); // Shows "Retry" now that nothing is running.
        }
        session.chat().save(messages);
        if (coach.getView() != null) {
            input.setBusy(false);
            coach.updateStatus();
        }
    }

    private void add(ChatMessage message) {
        messages.add(message);
        rows.add(message);
        session.chat().save(messages);
        coach.scrollDown(false);
        updateStarters();
    }

    private void remove(ChatMessage message) {
        messages.remove(message);
        rows.remove(message);
        updateStarters();
    }
}
