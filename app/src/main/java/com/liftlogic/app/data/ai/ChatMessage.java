package com.liftlogic.app.data.ai;

import org.json.JSONObject;

/**
 * One message in the chat with the coach.
 *
 * Every answer remembers which provider and model wrote it and whether it
 * came from the fallback, so answers of different models are never mixed in
 * one bubble. A notice ("Switched to LiftLogic's built-in AI") is a message
 * of its own and is never sent to a model.
 */
public class ChatMessage {

    public enum Role { USER, ASSISTANT, NOTICE }

    public enum Status {
        COMPLETE,
        /** The answer is still arriving. */
        STREAMING,
        /** The answer stopped at the output limit. */
        TRUNCATED,
        /** The connection broke in the middle; only the beginning arrived. */
        INTERRUPTED,
        /** The user pressed "Stop". */
        STOPPED,
        /** A question that got no answer (no internet, error). It can be sent again. */
        UNANSWERED
    }

    private final long id;
    private final Role role;
    private String text;
    private Status status;
    private String retryDetail;
    private final String providerLabel;
    private final String model;
    private final boolean fallback;
    private final long timeMillis;

    public ChatMessage(long id, Role role, String text, Status status, String providerLabel, String model,
                       boolean fallback, long timeMillis) {
        this.id = id;
        this.role = role;
        this.text = text;
        this.status = status;
        this.providerLabel = providerLabel;
        this.model = model;
        this.fallback = fallback;
        this.timeMillis = timeMillis;
    }

    public static ChatMessage user(long id, String text, long timeMillis) {
        return new ChatMessage(id, Role.USER, text, Status.COMPLETE, null, null, false, timeMillis);
    }

    public static ChatMessage notice(long id, String text, long timeMillis) {
        return new ChatMessage(id, Role.NOTICE, text, Status.COMPLETE, null, null, false, timeMillis);
    }

    public long getId() {
        return id;
    }

    public Role getRole() {
        return role;
    }

    public boolean isFromUser() {
        return role == Role.USER;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public String getRetryDetail() {
        return retryDetail;
    }

    public void setRetryDetail(String detail) {
        retryDetail = detail;
    }

    public String getProviderLabel() {
        return providerLabel;
    }

    public String getModel() {
        return model;
    }

    public boolean isFallback() {
        return fallback;
    }

    public long getTimeMillis() {
        return timeMillis;
    }

    /** True for answers that may be sent back to a model as conversation history. */
    public boolean usableAsHistory() {
        return role != Role.NOTICE && (status == Status.COMPLETE || status == Status.TRUNCATED)
                && text != null && !text.trim().isEmpty();
    }

    JSONObject toJson() throws Exception {
        return new JSONObject().put("id", id).put("role", role.name()).put("text", text)
                .put("status", status.name())
                .put("provider", providerLabel == null ? JSONObject.NULL : providerLabel)
                .put("model", model == null ? JSONObject.NULL : model)
                .put("fallback", fallback).put("time", timeMillis).put("retryDetail", retryDetail);
    }

    static ChatMessage fromJson(JSONObject json) {
        Status status;
        try {
            status = Status.valueOf(json.optString("status", "COMPLETE"));
        } catch (IllegalArgumentException unknown) {
            status = Status.COMPLETE;
        }
        // An answer that was still arriving when the app closed did not finish.
        if (status == Status.STREAMING) {
            status = Status.INTERRUPTED;
        }
        Role role;
        try {
            role = Role.valueOf(json.optString("role", "NOTICE"));
        } catch (IllegalArgumentException unknown) {
            role = Role.NOTICE;
        }
        ChatMessage message = new ChatMessage(json.optLong("id"), role, json.optString("text", ""), status,
                json.isNull("provider") ? null : json.optString("provider", null),
                json.isNull("model") ? null : json.optString("model", null),
                json.optBoolean("fallback"), json.optLong("time"));
        message.retryDetail = json.isNull("retryDetail") ? null : json.optString("retryDetail");
        return message;
    }
}
