package com.liftlogic.app.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liftlogic.app.R;

/** What a screen shows when there is nothing yet: a quiet icon, one sentence and the one thing to do. */
final class EmptyState {
    private static final int ICON_DP = 32;

    private EmptyState() {
    }

    /**
     * @param text   the second line, or null
     * @param action the label of the button, or 0 for none
     */
    static View add(ViewGroup parent, int icon, CharSequence title, CharSequence text, int action, Runnable run) {
        Context context = parent.getContext();
        LinearLayout box = PageUi.column(context);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int side = context.getResources().getDimensionPixelSize(R.dimen.space_xl);
        box.setPadding(side, side, side, side);

        FrameLayout disc = new FrameLayout(context);
        disc.setBackgroundResource(R.drawable.bg_circle_surface);
        ImageView picture = new ImageView(context);
        picture.setImageResource(icon);
        picture.setColorFilter(context.getColor(R.color.text_secondary));
        picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int small = PageUi.dp(context, ICON_DP);
        disc.addView(picture, new FrameLayout.LayoutParams(small, small, Gravity.CENTER));
        int size = context.getResources().getDimensionPixelSize(R.dimen.empty_icon);
        box.addView(disc, new LinearLayout.LayoutParams(size, size));

        TextView heading = PageUi.text(context, title, R.style.Text_CardTitle);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(0, PageUi.dp(context, 16), 0, 0);
        box.addView(heading);
        if (text != null) {
            TextView line = PageUi.text(context, text, R.style.Text_Secondary);
            line.setGravity(Gravity.CENTER);
            line.setPadding(0, PageUi.dp(context, 4), 0, 0);
            box.addView(line);
        }
        if (action != 0) {
            View button = PageUi.action(context, context.getString(action), true, run);
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-1, -2);
            place.topMargin = PageUi.dp(context, 20);
            box.addView(button, place);
        }
        parent.addView(box, new ViewGroup.LayoutParams(-1, -2));
        return box;
    }
}
