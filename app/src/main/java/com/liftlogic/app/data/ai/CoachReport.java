package com.liftlogic.app.data.ai;

import com.liftlogic.app.core.model.MuscleGroup;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The weekly review of the AI coach, read from its JSON answer.
 *
 * The app does not trust the model blindly: unknown muscles are dropped,
 * numbers are cut to a safe range, and an answer that is not JSON is shown
 * as plain text with no suggestions.
 */
public class CoachReport {

    /** One change the coach suggests: more or fewer weekly sets for a muscle. */
    public static final class Suggestion {
        public final MuscleGroup muscle;
        public final int setsChange;
        public final String reason;

        Suggestion(MuscleGroup muscle, int setsChange, String reason) {
            this.muscle = muscle;
            this.setsChange = setsChange;
            this.reason = reason;
        }
    }

    public static final int MAX_SUGGESTIONS = 3;
    public static final int MAX_CHANGE = 3;

    private final String summary;
    private final List<Suggestion> suggestions;

    private CoachReport(String summary, List<Suggestion> suggestions) {
        this.summary = summary;
        this.suggestions = Collections.unmodifiableList(suggestions);
    }

    /** Reads the answer of the model. Never fails: a broken answer becomes plain text. */
    public static CoachReport parse(String answer) {
        List<Suggestion> suggestions = new ArrayList<>();
        int start = answer.indexOf('{');
        int end = answer.lastIndexOf('}');
        if (start >= 0 && end > start) {
            try {
                JSONObject json = new JSONObject(answer.substring(start, end + 1));
                String summary = json.optString("summary", "").trim();
                JSONArray items = json.optJSONArray("suggestions");
                int count = items == null ? 0 : Math.min(items.length(), MAX_SUGGESTIONS);
                for (int i = 0; i < count; i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    MuscleGroup muscle = MuscleGroup.fromName(item.optString("muscle"));
                    int change = Math.max(-MAX_CHANGE, Math.min(MAX_CHANGE, item.optInt("setsChange", 0)));
                    if (muscle != null && change != 0) {
                        suggestions.add(new Suggestion(muscle, change, item.optString("reason", "").trim()));
                    }
                }
                if (!summary.isEmpty()) {
                    return new CoachReport(summary, suggestions);
                }
            } catch (JSONException error) {
                // Not valid JSON: fall through and show the text as it is.
            }
        }
        return new CoachReport(answer.trim(), new ArrayList<Suggestion>());
    }

    public String getSummary() {
        return summary;
    }

    public List<Suggestion> getSuggestions() {
        return suggestions;
    }
}
