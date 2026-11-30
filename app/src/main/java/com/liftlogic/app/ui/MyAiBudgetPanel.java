package com.liftlogic.app.ui;

import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.AiSession;
import com.liftlogic.app.data.ai.AiState;
import com.liftlogic.app.data.ai.ModelPricing;

import java.util.function.DoubleConsumer;

/** The limits, the prices and what this month has cost so far. */
final class MyAiBudgetPanel {
    private static final double MAX_NUMBER = 1_000_000_000;

    private final BaseActivity activity;
    private final AiSession session;
    private final AiState state;
    private final Runnable changed;

    MyAiBudgetPanel(BaseActivity activity, AiSession session, Runnable changed) {
        this.activity = activity;
        this.session = session;
        state = session.state();
        this.changed = changed;
    }

    void render(ViewGroup rows, TextView usageText) {
        String none = activity.getString(R.string.ai_budget_none);
        rows.removeAllViews();
        addRow(rows, R.string.ai_budget_usd, state.budgetUsd > 0 ? "$" + MyAiTexts.money(state.budgetUsd) : none,
                state.budgetUsd, true, value -> state.budgetUsd = value);
        addRow(rows, R.string.ai_budget_tokens,
                state.monthlyTokenLimit > 0 ? MyAiTexts.count(state.monthlyTokenLimit) : none,
                state.monthlyTokenLimit, false, value -> state.monthlyTokenLimit = Math.round(value));
        addRow(rows, R.string.ai_price_in, priceValue(state.priceInPerMillion, true),
                state.priceInPerMillion, true, value -> state.priceInPerMillion = value);
        addRow(rows, R.string.ai_price_out, priceValue(state.priceOutPerMillion, false),
                state.priceOutPerMillion, true, value -> state.priceOutPerMillion = value);
        MyAiTexts.hideLastDivider(rows);
        usageText.setText(usage());
    }

    private void addRow(ViewGroup rows, @StringRes int name, String shown, double current, boolean decimal,
            DoubleConsumer answer) {
        String title = activity.getString(name);
        MyAiTexts.addRow(rows, title, "", shown, row -> askNumber(title, current, decimal, answer));
    }

    private CharSequence usage() {
        StringBuilder usage = new StringBuilder(activity.getString(R.string.ai_usage_month, state.monthRequests,
                MyAiTexts.count(state.monthInputTokens), MyAiTexts.count(state.monthOutputTokens)));
        ModelPricing.Price price = ModelPricing.priceFor(state);
        usage.append('\n').append(price == null ? activity.getString(R.string.ai_usage_cost_unknown)
                : activity.getString(R.string.ai_usage_cost, AppLanguage.number("0.0000", state.monthCostUsd)));
        if (state.monthUnreportedRequests > 0) {
            usage.append('\n').append(activity.getString(R.string.ai_usage_unreported, state.monthUnreportedRequests));
        }
        if (state.lastModel != null) {
            usage.append('\n').append(activity.getString(R.string.ai_last_request,
                    tokens(state.lastInputTokens), tokens(state.lastOutputTokens), state.lastModel));
        }
        return usage;
    }

    private String tokens(Integer count) {
        return count == null ? activity.getString(R.string.ai_unknown) : MyAiTexts.count(count);
    }

    private String priceValue(double typed, boolean input) {
        if (typed > 0) {
            return "$" + MyAiTexts.money(typed);
        }
        ModelPricing.Price known = ModelPricing.knownPrice(state.provider, state.model);
        if (known != null) {
            return "$" + MyAiTexts.money(input ? known.inputPerMillion : known.outputPerMillion);
        }
        return activity.getString(R.string.ai_price_unknown);
    }

    /** An empty field or 0 means "no limit" / "unknown price". */
    private void askNumber(String title, double current, boolean decimal, DoubleConsumer answer) {
        View view = activity.getLayoutInflater().inflate(R.layout.dialog_text_input, null);
        TextInputLayout layout = FieldErrors.clearing(view.findViewById(R.id.inputLayout));
        EditText input = PageUi.decimal(view.findViewById(R.id.input));
        if (!decimal) {
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
        }
        input.setText(current > 0 ? (decimal ? MyAiTexts.money(current) : String.valueOf(Math.round(current))) : "");
        layout.setHelperText(activity.getString(R.string.number_empty_hint));
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String text = input.getText().toString().trim().replace(',', '.');
            double value = 0;
            if (!text.isEmpty()) {
                try {
                    value = Double.parseDouble(text);
                } catch (NumberFormatException wrong) {
                    value = -1;
                }
            }
            if (value < 0 || value > MAX_NUMBER) {
                layout.setError(activity.getString(R.string.error_number_range, "0", "1000000000"));
                return;
            }
            dialog.dismiss();
            answer.accept(value);
            session.save();
            changed.run();
        }));
        dialog.show();
    }
}
