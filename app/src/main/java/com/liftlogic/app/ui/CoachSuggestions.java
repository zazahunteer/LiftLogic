package com.liftlogic.app.ui;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PlanChange;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ai.AiStateStore;
import com.liftlogic.app.data.ai.CoachReport;

import java.util.List;

/**
 * The suggestions of the AI under its review. The AI only names a muscle and a number of sets. What this
 * means for the plan is worked out and checked by the app, shown, and done only when the user accepts it.
 */
final class CoachSuggestions {
    private final CoachFragment coach;
    private final AiStateStore store;
    private final ViewGroup rows;

    CoachSuggestions(CoachFragment coach, AiStateStore store, ViewGroup rows) {
        this.coach = coach;
        this.store = store;
        this.rows = rows;
    }

    void clear() {
        rows.removeAllViews();
    }

    void show(List<CoachReport.Suggestion> suggestions) {
        clear();
        for (int i = 0; i < suggestions.size(); i++) {
            rows.addView(row(suggestions, i));
        }
    }

    private View row(List<CoachReport.Suggestion> suggestions, int index) {
        CoachReport.Suggestion suggestion = suggestions.get(index);
        BaseActivity activity = (BaseActivity) coach.requireActivity();
        View row = coach.getLayoutInflater().inflate(R.layout.item_suggestion, rows, false);
        TextView text = row.findViewById(R.id.suggestionText);
        String change = (suggestion.setsChange > 0 ? "+" : "") + suggestion.setsChange;
        text.setText(activity.getString(R.string.coach_suggestion, Labels.of(activity, suggestion.muscle), change,
                suggestion.reason));
        Button look = row.findViewById(R.id.accept);
        AiStateStore.Decision decided = store.decision(index);
        if (decided != AiStateStore.Decision.OPEN) {
            look.setText(decided == AiStateStore.Decision.ACCEPTED ? R.string.accepted : R.string.pch_declined);
            look.setEnabled(false);
            return row;
        }
        PlanChange proposal = AppData.get().plans().propose(suggestion.muscle, suggestion.setsChange);
        String refusal = PlanChangeSheet.refusal(activity, proposal);
        if (refusal != null) {
            look.setVisibility(View.GONE);
            text.append("\n" + refusal);
            return row;
        }
        look.setOnClickListener(button -> PlanChangeSheet.show(activity,
                // Worked out again: the plan may have changed since the review was drawn.
                AppData.get().plans().propose(suggestion.muscle, suggestion.setsChange),
                activity.getString(R.string.pch_from_ai, suggestion.reason), new PlanChangeSheet.Decision() {
                    @Override
                    public void accepted(boolean yes) {
                        decide(yes ? AiStateStore.Decision.ACCEPTED : AiStateStore.Decision.DECLINED);
                    }

                    @Override
                    public void undone() {
                        decide(AiStateStore.Decision.OPEN);
                    }

                    private void decide(AiStateStore.Decision decision) {
                        store.decide(index, decision);
                        if (coach.getView() != null) {
                            show(suggestions);
                        }
                    }
                }));
        return row;
    }
}
