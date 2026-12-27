package com.liftlogic.app.ui;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.liftlogic.app.R;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** A number of a set. The first tap opens minus and plus around it, the second one or an empty field the keyboard. */
final class NumberCell {
    private final View cell;
    private final EditText value;
    private final View minus;
    private final View plus;
    private final String name;
    private final Supplier<String> shown;
    private final Consumer<String> typed;
    private boolean open;
    private boolean next;
    private boolean typing;

    /**
     * @param shown the number as text, "" when it is not known
     * @param step  gets -1 or 1
     * @param typed gets the text of the keyboard when typing ends
     */
    NumberCell(View cell, String name, Supplier<String> shown, IntConsumer step, Consumer<String> typed) {
        this.cell = cell;
        this.name = name;
        this.shown = shown;
        this.typed = typed;
        value = cell.findViewById(R.id.cellValue);
        minus = cell.findViewById(R.id.cellMinus);
        plus = cell.findViewById(R.id.cellPlus);
        Context context = cell.getContext();
        minus.setContentDescription(context.getString(R.string.ux_step_less, name));
        plus.setContentDescription(context.getString(R.string.ux_step_more, name));
        StepRow.repeat(minus, () -> change(step, -1));
        StepRow.repeat(plus, () -> change(step, 1));
        value.setOnFocusChangeListener((view, focused) -> {
            if (!focused) {
                finishTyping();
            }
        });
        Spoken.describe(value, () -> name + ", " + (value.length() == 0 ? context.getString(R.string.rd_not_set)
                : value.getText()));
        Spoken.clickLabel(value, R.string.set_change_spoken);
        value.setCursorVisible(false);
        close();
    }

    /** What an empty field says it needs. */
    void hint(String words) {
        value.setHint(words);
    }

    /** @param whole true for a count, false for a weight with a fraction */
    void keyboard(boolean whole, int imeAction, Runnable onImeAction) {
        if (whole) {
            value.setInputType(InputType.TYPE_CLASS_NUMBER);
        } else {
            PageUi.decimal(value);
        }
        value.setFocusable(false);
        value.setImeOptions(imeAction);
        value.setOnEditorActionListener((view, action, event) -> {
            if (action != imeAction) {
                return false;
            }
            onImeAction.run();
            return true;
        });
    }

    void onTap(Runnable run) {
        value.setOnClickListener(tapped -> {
            if (!typing) {
                run.run();
            }
        });
    }

    boolean isOpen() {
        return open;
    }

    boolean isEmpty() {
        return shown.get().isEmpty();
    }

    void open() {
        open = true;
        show();
    }

    void close() {
        finishTyping();
        open = false;
        show();
    }

    private void show() {
        minus.setVisibility(open ? View.VISIBLE : View.GONE);
        plus.setVisibility(open ? View.VISIBLE : View.GONE);
        cell.setActivated(open || next);
        refresh();
    }

    void refresh() {
        if (!typing) {
            value.setText(shown.get());
        }
        ViewCompat.setStateDescription(minus, value.getText());
        ViewCompat.setStateDescription(plus, value.getText());
    }

    private void change(IntConsumer step, int direction) {
        finishTyping();
        step.accept(direction);
        refresh();
    }

    void type() {
        if (typing) {
            return;
        }
        typing = true;
        value.setCursorVisible(true);
        value.setFocusableInTouchMode(true);
        value.requestFocus();
        value.selectAll();
        WindowInsetsControllerCompat window = keyboardOf(value);
        if (window != null) {
            window.show(WindowInsetsCompat.Type.ime());
        }
    }

    /** Hands the typed text over. Safe to call at any time. */
    void finishTyping() {
        if (!typing) {
            return;
        }
        typing = false;
        String text = value.getText().toString();
        value.setCursorVisible(false);
        value.setFocusable(false);
        typed.accept(text);
        refresh();
    }

    /** True while the keyboard covers the screen, for this number or for another one. */
    boolean keyboardShown() {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(value);
        return insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
    }

    void hideKeyboard() {
        WindowInsetsControllerCompat window = keyboardOf(value);
        if (window != null) {
            window.hide(WindowInsetsCompat.Type.ime());
        }
    }

    private static WindowInsetsControllerCompat keyboardOf(View view) {
        BaseActivity host = PageUi.host(view.getContext());
        return host == null ? null : WindowCompat.getInsetsController(host.getWindow(), view);
    }

    /** Large text leaves no room for two numbers while one of them is open. */
    void setHidden(boolean hidden) {
        cell.setVisibility(hidden ? View.GONE : View.VISIBLE);
    }

    /** A light edge around the numbers of the set that comes now. */
    void setNext(boolean next) {
        this.next = next;
        cell.setActivated(open || next);
    }

    void setQuiet(boolean quiet) {
        cell.setSelected(quiet);
        value.setTextColor(cell.getContext().getColor(quiet ? R.color.text_secondary : R.color.text));
    }

    void weight(float share) {
        ((LinearLayout.LayoutParams) cell.getLayoutParams()).weight = share;
        cell.requestLayout();
    }
}
