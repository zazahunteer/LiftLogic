package com.liftlogic.app.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.liftlogic.app.R;

import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * One value with minus and plus, like "Sets  − 3 +". The same row changes the sets of a plan day,
 * the usual rest and the exercises of a workout. A long press goes on stepping.
 */
final class StepRow {
    private static final int REPEAT_MILLIS = 110;

    final View view;
    private final TextView value;
    private final View minus;
    private final View plus;
    private final Supplier<CharSequence> shown;
    private Supplier<CharSequence> spoken;

    /**
     * @param shown the value as the row shows it
     * @param step  gets -1 or 1 and changes the value; the row reads it again after that
     */
    StepRow(ViewGroup parent, CharSequence title, Supplier<CharSequence> shown, IntConsumer step) {
        Context context = parent.getContext();
        this.shown = shown;
        spoken = shown;
        view = LayoutInflater.from(context).inflate(R.layout.item_step_row, parent, false);
        value = view.findViewById(R.id.stepValue);
        minus = view.findViewById(R.id.stepMinus);
        plus = view.findViewById(R.id.stepPlus);
        ((TextView) view.findViewById(R.id.stepTitle)).setText(title);
        minus.setContentDescription(context.getString(R.string.ux_step_less, title));
        plus.setContentDescription(context.getString(R.string.ux_step_more, title));
        repeat(minus, () -> change(step, -1));
        repeat(plus, () -> change(step, 1));
        if (Rows.isCompact(context)) {
            LinearLayout line = (LinearLayout) view;
            line.setOrientation(LinearLayout.VERTICAL);
            line.setGravity(Gravity.START);
            view.findViewById(R.id.stepText).setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        }
        refresh();
        parent.addView(view);
    }

    /** A quiet line under the name, or null for none. */
    StepRow hint(CharSequence text) {
        TextView hint = view.findViewById(R.id.stepHint);
        hint.setText(text);
        hint.setVisibility(text == null ? View.GONE : View.VISIBLE);
        return this;
    }

    /** What TalkBack says for the value, when the short text on the screen is not clear. */
    StepRow say(Supplier<CharSequence> words) {
        spoken = words;
        refresh();
        return this;
    }

    /** A tap on the value itself, for typing an exact number. */
    StepRow onValue(int label, Runnable run) {
        value.setBackgroundResource(PageUi.ripple(view.getContext()));
        value.setOnClickListener(tapped -> run.run());
        Spoken.clickLabel(value, label);
        return this;
    }

    void refresh() {
        value.setText(shown.get());
        value.setContentDescription(spoken.get());
        ViewCompat.setStateDescription(minus, spoken.get());
        ViewCompat.setStateDescription(plus, spoken.get());
    }

    private void change(IntConsumer step, int direction) {
        step.accept(direction);
        refresh();
    }

    /** One step for a tap, and one after another while the button is held. */
    static void repeat(View button, Runnable step) {
        button.setOnClickListener(tapped -> step.run());
        button.setOnLongClickListener(held -> {
            button.post(new Runnable() {
                @Override
                public void run() {
                    if (button.isPressed() && button.isAttachedToWindow()) {
                        step.run();
                        button.postDelayed(this, REPEAT_MILLIS);
                    }
                }
            });
            return true;
        });
    }
}
