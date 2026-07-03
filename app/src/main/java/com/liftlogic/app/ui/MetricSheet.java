package com.liftlogic.app.ui;

import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liftlogic.app.R;

/**
 * A short explanation of a number in a bottom sheet, with an optional next action.
 * <p>
 */
public final class MetricSheet {
    public static void show(BaseActivity activity, String title, String body, String action, Runnable run) {
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        TextView heading = PageUi.text(activity, title, R.style.Text_Section);
        ViewCompat.setAccessibilityHeading(heading, true);
        content.addView(heading);
        content.addView(PageUi.text(activity, body, R.style.Text_Body));
        final BottomSheetDialog[] dialog = new BottomSheetDialog[1];
        if (action != null && run != null) {
            content.addView(PageUi.action(activity, action, true, () -> {
                dialog[0].dismiss();
                run.run();
            }));
        }
        content.addView(
                PageUi.action(activity, activity.getString(R.string.ux_close), false, () -> dialog[0].dismiss()));
        dialog[0] = Sheets.show(activity, content, null);
    }
}
