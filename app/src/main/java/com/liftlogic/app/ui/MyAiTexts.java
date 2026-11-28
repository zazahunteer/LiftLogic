package com.liftlogic.app.ui;

import android.content.Context;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.StringRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.AiProviderType;
import com.liftlogic.app.data.ai.AiState;

import java.util.function.Consumer;

/** Words, rows and the plain question that the parts of the My AI screen share. */
final class MyAiTexts {
    private static final int VALUE_WIDTH_DP = 140;

    private MyAiTexts() {
    }

    static String status(Context context, AiState state, boolean testing) {
        if (testing) {
            return context.getString(R.string.ai_status_testing);
        }
        switch (state.status) {
            case KEY_SAVED:
                return context.getString(R.string.ai_status_key_saved);
            case CONNECTED:
                return context.getString(R.string.ai_status_connected, Formats.dateTime(state.statusAtMillis));
            case INVALID_KEY:
                return context.getString(R.string.ai_status_invalid);
            case NO_PERMISSION:
                return context.getString(R.string.ai_status_permission);
            case QUOTA_PAUSED:
                return context.getString(R.string.ai_status_quota, Formats.dateTime(state.pausedUntilMillis));
            case MODEL_UNAVAILABLE:
                return context.getString(R.string.ai_status_model);
            case TEST_FAILED:
                return context.getString(R.string.ai_status_failed, state.statusDetail == null ? "" : state.statusDetail);
            default:
                return context.getString(R.string.ai_status_not_set_up);
        }
    }

    @StringRes
    static int access(AiProviderType provider) {
        switch (provider) {
            case OPENAI:
                return R.string.ai_access_openai;
            case ANTHROPIC:
                return R.string.ai_access_anthropic;
            case GEMINI:
                return R.string.ai_access_gemini;
            case OPENROUTER:
                return R.string.ai_access_openrouter;
            default:
                return R.string.ai_access_custom;
        }
    }

    static String money(double value) {
        return AppLanguage.number("0.####", value);
    }

    static String count(long value) {
        return AppLanguage.number("#,##0", value);
    }

    static void addRow(ViewGroup group, String name, String line, String value, View.OnClickListener click) {
        Context context = group.getContext();
        View row = LayoutInflater.from(context).inflate(R.layout.item_row, group, false);
        ((TextView) row.findViewById(R.id.rowTitle)).setText(name);
        TextView subtitle = row.findViewById(R.id.rowSubtitle);
        subtitle.setText(line);
        subtitle.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
        TextView trailing = row.findViewById(R.id.rowTrailing);
        trailing.setText(value);
        trailing.setMaxWidth(PageUi.dp(context, VALUE_WIDTH_DP));
        trailing.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);
        trailing.setTextColor(context.getColor(R.color.volt));
        row.findViewById(R.id.rowRoot).setOnClickListener(click);
        group.addView(row);
    }

    static void hideLastDivider(ViewGroup group) {
        if (group.getChildCount() > 0) {
            group.getChildAt(group.getChildCount() - 1).findViewById(R.id.rowDivider).setVisibility(View.GONE);
        }
    }

    /** @param title may be 0 */
    static void confirm(BaseActivity activity, @StringRes int title, String text, @StringRes int yes, Runnable run) {
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(activity).setMessage(text)
                .setPositiveButton(yes, (shown, which) -> run.run()).setNegativeButton(R.string.cancel, null);
        if (title != 0) {
            dialog.setTitle(title);
        }
        dialog.show();
    }

    static void ask(BaseActivity activity, String title, String current, Consumer<String> answer) {
        View view = activity.getLayoutInflater().inflate(R.layout.dialog_text_input, null);
        EditText input = view.findViewById(R.id.input);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(current == null ? "" : current);
        new MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setView(view)
                .setPositiveButton(R.string.save, (dialog, which) -> answer.accept(input.getText().toString()))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
