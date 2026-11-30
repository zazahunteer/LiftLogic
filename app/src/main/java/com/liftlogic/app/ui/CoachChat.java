package com.liftlogic.app.ui;

import android.view.View;

import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ai.AiError;
import com.liftlogic.app.data.ai.AiRequest;
import com.liftlogic.app.data.ai.AiResult;
import com.liftlogic.app.data.ai.AiSession;
import com.liftlogic.app.data.ai.ChatMessage;
import com.liftlogic.app.data.ai.CoachContext;
import com.liftlogic.app.data.ai.CoachPacket;
import com.liftlogic.app.data.ai.CoachPrompts;
import com.liftlogic.app.data.ai.CoachRouter;
import com.liftlogic.app.data.ai.EvidenceCheck;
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
    /** The failure a notice already explained; the same failure is not shown twice. */
    private String attemptProblem;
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
        attemptProblem = null;
        List<ChatMessage> history = new ArrayList<>(messages.subList(0, messages.indexOf(question)));
        CoachContext.Data data = session.data();
        SentData sent = new SentData();
        // Built for the recipient of each attempt, with only what it may receive and only
        // the conversation since its current sharing choice.
        CoachRouter.Requests requests = (recipient, reduced) -> {
            AiRequest request = request(data, question.getText(), history, recipient, reduced, sent);
            coach.sharing().capture(sent, sent.packet, recipient);
            return request;
        };
        input.setBusy(true);
        running = true;
        CoachRouter.Handle started = session.router().send(requests, new Answer(question, sent));
        // The router may finish at once (for example a known invalid key, with no request sent);
        // then the run is already over and must not look busy.
        handle = running ? started : null;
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

    /** Writes the answer into the chat while it arrives. */
    private final class Answer implements CoachRouter.Listener {
        private final ChatMessage question;
        private final SentData sent;

        Answer(ChatMessage question, SentData sent) {
            this.question = question;
            this.sent = sent;
        }

        @Override
        public void onAttempt(String providerLabel, String model, boolean fallback) {
            currentAnswer = new ChatMessage(nextId++, ChatMessage.Role.ASSISTANT, "",
                    ChatMessage.Status.STREAMING, providerLabel, model, fallback, System.currentTimeMillis());
            add(currentAnswer);
        }

        @Override
        public void onDelta(String text) {
            if (currentAnswer != null) {
                currentAnswer.setText(currentAnswer.getText() + text);
                rows.refresh(currentAnswer);
                coach.scrollDown(false);
            }
        }

        @Override
        public void onAttemptFailed(AiError error, String partial) {
            closeAnswer(ChatMessage.Status.INTERRUPTED);
        }

        @Override
        public void onNotice(CoachRouter.Reason reason, boolean switched, AiError cause) {
            String text = CoachTexts.notice(coach.requireContext(), reason, switched, cause);
            if (switched) {
                addNotice(text);
            } else {
                attemptProblem = text;
            }
        }

        @Override
        public void onRetrying(long delayMillis) {
            coach.message(coach.getString(R.string.notice_retrying, (int) Math.max(1, (delayMillis + 999) / 1000)));
        }

        @Override
        public void onContextReduced() {
            addNotice(coach.getString(R.string.notice_context_reduced));
        }

        @Override
        public void onDone(AiResult result) {
            question.setStatus(ChatMessage.Status.COMPLETE);
            answered = sent;
            if (currentAnswer != null) {
                showChecked(result, sent.packet);
            }
            finishRun();
        }

        @Override
        public void onFailed(AiError error) {
            question.setStatus(ChatMessage.Status.UNANSWERED);
            rows.refresh(question);
            question.setRetryDetail(attemptProblem == null ? CoachTexts.failure(coach.requireContext(), error)
                    : attemptProblem);
            finishRun();
        }
    }

    /**
     * The provider's final text is the answer; the streamed pieces were only the preview.
     * It is checked against the packet of this request: unknown evidence ids are removed.
     */
    private void showChecked(AiResult result, CoachPacket.Result packet) {
        ChatMessage.Status status = result.truncated ? ChatMessage.Status.TRUNCATED : ChatMessage.Status.COMPLETE;
        if (packet == null) {
            currentAnswer.setText(result.text);
            closeAnswer(status);
            return;
        }
        EvidenceCheck.Result checked = EvidenceCheck.check(result.text, packet.evidence);
        currentAnswer.setText(checked.text);
        closeAnswer(status);
        if (!checked.unknownIds.isEmpty()) {
            addNotice(coach.getString(R.string.bx_answer_unverified_ids));
        }
        if (!checked.unsupportedNumbers.isEmpty()) {
            addNotice(coach.getString(R.string.bx_answer_unverified_numbers,
                    String.join(", ", checked.unsupportedNumbers)));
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

    private void addNotice(String text) {
        add(ChatMessage.notice(nextId++, text, System.currentTimeMillis()));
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
