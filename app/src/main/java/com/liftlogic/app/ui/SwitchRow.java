package com.liftlogic.app.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;

import androidx.annotation.Nullable;

import com.liftlogic.app.R;

import java.util.function.Consumer;

/** One setting that is on or off, as a row of a group made by {@link Rows}. */
final class SwitchRow {
    private static final int HEIGHT_DP = 56;

    private SwitchRow() {
    }

    /** @param note one line under the switch, or null */
    static Switch add(ViewGroup group, CharSequence title, @Nullable CharSequence note, boolean on,
            Consumer<Boolean> change) {
        Context context = group.getContext();
        LinearLayout row = PageUi.column(context);
        Switch view = new Switch(context);
        view.setText(title);
        view.setMinHeight(PageUi.dp(context, HEIGHT_DP));
        view.setPaddingRelative(PageUi.dp(context, 16), 0, PageUi.dp(context, 12), 0);
        view.setChecked(on);
        view.setOnCheckedChangeListener((button, now) -> change.accept(now));
        row.addView(view, new LinearLayout.LayoutParams(-1, -2));
        if (note != null) {
            View line = PageUi.text(context, note, R.style.Text_Secondary);
            line.setPaddingRelative(PageUi.dp(context, 16), 0, PageUi.dp(context, 16), PageUi.dp(context, 12));
            row.addView(line);
        }
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }
}
