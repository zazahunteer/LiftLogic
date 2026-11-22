package com.liftlogic.app.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.ChatMessage;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws the messages of the chat: the user on the right, the coach on the left, notices in the middle. */
final class ChatRows {
    private final CoachFragment coach;
    private final CoachChat chat;
    private final ViewGroup container;
    private final Map<Long, View> rows = new HashMap<>();

    ChatRows(CoachFragment coach, CoachChat chat, ViewGroup container) {
        this.coach = coach;
        this.chat = chat;
        this.container = container;
    }

    void add(ChatMessage message) {
        View row = coach.getLayoutInflater().inflate(R.layout.item_chat, container, false);
        rows.put(message.getId(), row);
        container.addView(row);
        refresh(message);
    }

    void remove(ChatMessage message) {
        View row = rows.remove(message.getId());
        if (row != null) {
            container.removeView(row);
        }
    }

    void clear() {
        rows.clear();
    }

    void refresh(ChatMessage message) {
        View row = rows.get(message.getId());
        if (row == null || coach.getContext() == null) {
            return;
        }
        TextView meta = row.findViewById(R.id.chatMeta);
        TextView status = row.findViewById(R.id.chatStatus);
        Button retry = row.findViewById(R.id.chatRetry);
        showText(row, message);
        showMeta(meta, message);
        String state = state(message);
        status.setVisibility(state == null ? View.GONE : View.VISIBLE);
        status.setText(state);
        boolean canRetry = message.getStatus() == ChatMessage.Status.UNANSWERED && !chat.isRunning()
                && coach.canAnswer() && !chat.isCurrent(message);
        row.setVisibility(isExplainedByStatus(message) ? View.GONE : View.VISIBLE);
        retry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
        retry.setOnClickListener(button -> {
            if (!chat.isRunning()) {
                chat.ask(message);
            }
        });
        row.requestLayout();
    }

    private void showText(View row, ChatMessage message) {
        TextView bubble = row.findViewById(R.id.chatText);
        int gravity;
        String author;
        int background;
        int color = R.color.text;
        switch (message.getRole()) {
            case USER:
                gravity = Gravity.END;
                author = coach.getString(R.string.coach_you);
                background = R.drawable.bg_bubble_user;
                break;
            case ASSISTANT:
                gravity = Gravity.START;
                author = coach.getString(R.string.coach_author);
                background = R.drawable.bg_bubble_coach;
                break;
            default:
                gravity = Gravity.CENTER_HORIZONTAL;
                author = null;
                background = R.drawable.bg_surface_rounded;
                color = R.color.text_secondary;
        }
        String text = message.getText().isEmpty() && message.getStatus() == ChatMessage.Status.STREAMING
                ? "…" : message.getText();
        bubble.setBackgroundResource(background);
        bubble.setTextColor(coach.requireContext().getColor(color));
        bubble.setText(text);
        // TalkBack reads who wrote the message before its text.
        bubble.setContentDescription(author == null ? null : author + ": " + text);
        for (int id : new int[]{R.id.chatMeta, R.id.chatText, R.id.chatStatus, R.id.chatRetry}) {
            ((LinearLayout.LayoutParams) row.findViewById(id).getLayoutParams()).gravity = gravity;
        }
    }

    private void showMeta(TextView meta, ChatMessage message) {
        if (message.getRole() != ChatMessage.Role.ASSISTANT) {
            meta.setVisibility(View.GONE);
            return;
        }
        Context context = coach.requireContext();
        meta.setVisibility(View.VISIBLE);
        meta.setText(context.getString(message.isFallback() ? R.string.coach_meta_fallback : R.string.coach_meta,
                message.getProviderLabel(), message.getModel()));
        meta.setTextColor(context.getColor(message.isFallback() ? R.color.volt : R.color.text_muted));
    }

    /** What went wrong with the message, or null. */
    private String state(ChatMessage message) {
        switch (message.getStatus()) {
            case INTERRUPTED:
                return coach.getString(R.string.coach_partial);
            case STOPPED:
                return coach.getString(R.string.coach_stopped);
            case TRUNCATED:
                return coach.getString(R.string.coach_truncated);
            case UNANSWERED:
                if (!coach.canAnswer() || chat.isCurrent(message)) {
                    return null;
                }
                return message.getRetryDetail() == null ? coach.getString(R.string.coach_unanswered)
                        : message.getRetryDetail();
            default:
                return null;
        }
    }

    /**
     * A notice that only explained why the question before it got no answer,
     * while the status row shows that same cause. It is kept in the history
     * and shown again as soon as the AI can answer.
     */
    private boolean isExplainedByStatus(ChatMessage message) {
        if (message.getRole() != ChatMessage.Role.NOTICE || coach.canAnswer()) {
            return false;
        }
        List<ChatMessage> messages = chat.messages();
        for (int i = messages.indexOf(message) - 1; i >= 0; i--) {
            ChatMessage before = messages.get(i);
            if (before.getRole() != ChatMessage.Role.NOTICE) {
                return before.getRole() == ChatMessage.Role.USER
                        && before.getStatus() == ChatMessage.Status.UNANSWERED;
            }
        }
        return false;
    }
}
