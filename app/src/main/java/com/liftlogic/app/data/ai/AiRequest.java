package com.liftlogic.app.data.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One request to an AI model, in a form every provider adapter can translate:
 * a stable system prompt, a short list of turns and an output limit.
 */
public final class AiRequest {

    /** One message of the conversation that is sent to the model. */
    public static final class Turn {
        public final boolean fromUser;
        public final String text;

        public Turn(boolean fromUser, String text) {
            this.fromUser = fromUser;
            this.text = text;
        }
    }

    public final String system;
    /** Alternating user / assistant turns. The last one is always the user's. */
    public final List<Turn> turns;
    public final int maxOutputTokens;
    /** True for the short connection test: the adapters skip extras such as reasoning settings. */
    public final boolean connectionTest;

    public AiRequest(String system, List<Turn> turns, int maxOutputTokens, boolean connectionTest) {
        this.system = system;
        this.turns = Collections.unmodifiableList(new ArrayList<>(turns));
        this.maxOutputTokens = maxOutputTokens;
        this.connectionTest = connectionTest;
    }

    /** The smallest real request: a few input tokens and a very short answer. */
    public static AiRequest connectionTest() {
        List<Turn> turns = new ArrayList<>();
        turns.add(new Turn(true, "Reply with the single word OK."));
        return new AiRequest("You are a connection test.", turns, 16, true);
    }

    /** All text that is sent, for the request size limit. */
    public int totalChars() {
        int total = system == null ? 0 : system.length();
        for (Turn turn : turns) {
            total += turn.text.length();
        }
        return total;
    }
}
