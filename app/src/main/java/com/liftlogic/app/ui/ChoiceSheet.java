package com.liftlogic.app.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.TextAppearanceSpan;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.liftlogic.app.R;

import java.util.function.IntConsumer;

/** Radio semantics, one tap target per choice. Only a confirmed change reaches the editor. */
final class ChoiceSheet {
    static void show(Context context, String title, String note, String[] options, String[] details,
                     int current, int confirmLabel, IntConsumer commit) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        NestedScrollView scroll = new NestedScrollView(context);
        LinearLayout body = PageUi.column(context);
        int margin = PageUi.dp(context, 18);
        body.setPadding(margin, margin, margin, margin);
        body.addView(PageUi.text(context, title, R.style.Text_Section));
        if (note != null) body.addView(PageUi.text(context, note, R.style.Text_Secondary));
        RadioGroup group = options(context, options, details, current, confirmLabel != 0 ? null
                : choice -> close(dialog, choice == current ? null : () -> commit.accept(choice)));
        body.addView(group);
        if (confirmLabel != 0) {
            MaterialButton confirm = PageUi.action(context, context.getString(confirmLabel), true, () -> {
                int selected = group.indexOfChild(group.findViewById(group.getCheckedRadioButtonId()));
                if (selected >= 0 && selected != current) {
                    close(dialog, () -> commit.accept(selected));
                }
            });
            confirm.setEnabled(false);
            group.setOnCheckedChangeListener((g, id) -> confirm.setEnabled(g.indexOfChild(g.findViewById(id)) != current));
            body.addView(confirm);
        }
        scroll.addView(body);
        SystemBars.padBottom(body);
        Sheets.fill(dialog, scroll);
        dialog.getBehavior().setMaxWidth(PageUi.dp(context, 600));
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.show();
    }

    /**
     * The choice counts when the sheet is gone: another language builds the screen under it again.
     *
     * @param then null when nothing was changed
     */
    private static void close(BottomSheetDialog dialog, @Nullable Runnable then) {
        if (then != null) {
            dialog.setOnDismissListener(gone -> then.run());
        }
        dialog.dismiss();
    }

    /**
     * The choices alone, for a sheet or for a page.
     *
     * @param details an explanation under each choice, or null
     * @param tapped  gets the place of the tapped choice, or null when a button confirms it later
     */
    static RadioGroup options(Context context, String[] options, String[] details, int current, IntConsumer tapped) {
        RadioGroup group = new RadioGroup(context);
        int padding = PageUi.dp(context, 9);
        for (int i = 0; i < options.length; i++) {
            RadioButton row = new RadioButton(context);
            row.setId(View.generateViewId());
            row.setText(details == null ? options[i] : withDetails(context, options[i], details[i]));
            row.setTextAppearance(R.style.Text_Body);
            row.setMinHeight(PageUi.dp(context, 52));
            // By the page and not by the word: a Hebrew name stays next to its button in an English list.
            row.setTextDirection(View.TEXT_DIRECTION_LOCALE);
            row.setPadding(padding, padding, padding, padding);
            group.addView(row, -1, -2);
            row.setOnCheckedChangeListener((view, selected) -> row.setBackgroundColor(
                    selected ? context.getColor(R.color.surface) : Color.TRANSPARENT));
            row.setChecked(i == current);
            final int choice = i;
            if (tapped != null) {
                row.setOnClickListener(view -> tapped.accept(choice));
            }
        }
        return group;
    }

    /** The explanation is quieter than the choice, so the choices can be read alone. */
    private static CharSequence withDetails(Context context, String option, String details) {
        SpannableString text = new SpannableString(option + "\n" + details);
        text.setSpan(new TextAppearanceSpan(context, R.style.Text_Secondary), option.length(), text.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }
}
