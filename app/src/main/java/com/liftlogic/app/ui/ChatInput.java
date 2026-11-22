package com.liftlogic.app.ui;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.CoachPrompts;

/** The line under the chat: the draft, Send or Stop, and a few questions for an empty chat. */
final class ChatInput implements TextWatcher {
    private static final float DISABLED_ALPHA = 0.38f;

    private static final int[] QUESTIONS = {R.string.coach_starter_week, R.string.coach_starter_stuck,
            R.string.coach_starter_next};
    private static final int[] FIRST_QUESTIONS = {R.string.coach_first_weight, R.string.coach_first_reserve,
            R.string.coach_first_warm_up};

    private final CoachFragment coach;
    private final View starters;
    private final LinearLayout starterRows;
    private final EditText input;
    private final Button send;
    private final Button stop;
    private boolean busy;

    ChatInput(CoachFragment coach, View root, Runnable onSend, Runnable onStop) {
        this.coach = coach;
        starters = root.findViewById(R.id.starters);
        input = root.findViewById(R.id.messageInput);
        send = root.findViewById(R.id.send);
        stop = root.findViewById(R.id.stop);
        send.setOnClickListener(button -> onSend.run());
        stop.setOnClickListener(button -> onStop.run());
        input.addTextChangedListener(this);
        starterRows = root.findViewById(R.id.starterRows);
        starterRows.setClipToOutline(true);
    }

    /** A tap only fills the draft; sending stays the user's choice. */
    private void buildStarters(boolean beforeFirstWorkout) {
        starterRows.removeAllViews();
        for (int text : beforeFirstWorkout ? FIRST_QUESTIONS : QUESTIONS) {
            Rows.add(starterRows, 0, coach.getString(text), null, null, () -> {
                input.setText(text);
                input.setSelection(input.length());
                input.requestFocus();
                InputMethodManager keyboard = keyboard();
                if (keyboard != null) {
                    keyboard.showSoftInput(input, 0);
                }
            });
        }
    }

    /** @param beforeFirstWorkout true offers questions that make sense without any history */
    void showStarters(boolean show, boolean beforeFirstWorkout) {
        starters.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            buildStarters(beforeFirstWorkout);
        }
    }

    private InputMethodManager keyboard() {
        return (InputMethodManager) coach.requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
    }

    void focus() {
        input.requestFocus();
    }

    void hideKeyboard() {
        InputMethodManager keyboard = keyboard();
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
        }
        input.clearFocus();
    }

    /** The question as it would be sent, or an empty text. */
    String draft() {
        String text = input.getText().toString().trim();
        return text.length() > CoachPrompts.MAX_QUESTION_CHARS
                ? text.substring(0, CoachPrompts.MAX_QUESTION_CHARS) : text;
    }

    void clear() {
        input.setText("");
    }

    @Override
    public void beforeTextChanged(CharSequence text, int start, int count, int after) {
    }

    @Override
    public void onTextChanged(CharSequence text, int start, int before, int count) {
    }

    @Override
    public void afterTextChanged(Editable text) {
        update();
    }

    /** While an answer is written, Stop takes the place of Send. */
    void setBusy(boolean busy) {
        this.busy = busy;
        send.setVisibility(busy ? View.GONE : View.VISIBLE);
        stop.setVisibility(busy ? View.VISIBLE : View.GONE);
        update();
    }

    /** Send looks and works enabled only for a real draft that the AI can answer now. */
    void update() {
        boolean canAnswer = coach.canAnswer();
        boolean enabled = canAnswer && !busy && !draft().isEmpty();
        send.setEnabled(enabled);
        send.setAlpha(enabled ? 1f : DISABLED_ALPHA);
        send.setContentDescription(coach.getString(canAnswer ? R.string.send : R.string.coach_send_unavailable));
    }
}
