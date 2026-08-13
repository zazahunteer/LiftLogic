package com.liftlogic.app.ui;

import android.content.Context;
import android.content.ContextWrapper;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import com.google.android.material.button.MaterialButton;

import com.liftlogic.app.R;

/**
 * Small builders shared by the nested settings-style screens.
 * <p>
 */
public final class PageUi {
    /** A value this short sits on the right of its row. A longer one becomes a line under the title. */
    private static final int DIALOG_SIDE_DP = 20;

    public static String goal(Context c, String goal) {
        int id = "STRENGTH".equals(goal) ? R.string.ux_goal_strength : "GENERAL".equals(goal) ? R.string.ux_goal_general
                : "MUSCULAR_ENDURANCE".equals(goal) ? R.string.ux_goal_endurance : R.string.ux_goal_muscle;
        return c.getString(id);
    }

    public static BaseActivity host(Context context) {
        while (context instanceof ContextWrapper && !(context instanceof BaseActivity)) {
            context = ((ContextWrapper) context).getBaseContext();
        }
        return context instanceof BaseActivity ? (BaseActivity) context : null;
    }

    /**
     * Gives a large title its own line height (1.25 x the text size). Without it a wrapped
     * title keeps Body's 22 sp spacing from the default TextView style and its lines overlap.
     * Body-sized text is left alone.
     */
    public static void fitLineHeight(TextView t) {
        float sp = t.getTextSize() / t.getResources().getDisplayMetrics().scaledDensity;
        if (sp >= 18) {
            TextViewCompat.setLineHeight(t, Math.round(t.getTextSize() * 1.25f));
        }
    }

    /** The theme's ripple background, for a custom row that can be tapped. */
    public static int ripple(Context c) {
        TypedValue v = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, v, true);
        return v.resourceId;
    }

    public static int dp(Context c, int n) {
        return Math.round(n * c.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static TextView text(Context c, CharSequence s, int appearance) {
        TextView t = new TextView(c);
        t.setTextAppearance(appearance);
        fitLineHeight(t);
        t.setText(s);
        t.setPadding(0, dp(c, 8), 0, dp(c, 8));
        return t;
    }

    /** The quiet "More" under the few things most people need. */
    static View more(ViewGroup parent, Runnable run) {
        View button = LayoutInflater.from(parent.getContext()).inflate(R.layout.view_more, parent, false);
        button.setOnClickListener(tapped -> run.run());
        parent.addView(button);
        return button;
    }

    public static MaterialButton action(Context c, CharSequence title, boolean primary, Runnable run) {
        MaterialButton b = new MaterialButton(
                new ContextThemeWrapper(c, primary ? R.style.Button_Primary : R.style.Button_Secondary));
        ButtonStyles.setPrimary(b, primary);
        b.setCornerRadius(dp(c, 12));
        b.setInsetTop(0);
        b.setInsetBottom(0);
        b.setText(title);
        b.setMinHeight(dp(c, 48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(c, 4);
        lp.bottomMargin = dp(c, 4);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> run.run());
        return b;
    }

    /** A field for a number with a fraction. Android itself drops a typed comma; here both marks are kept. */
    static <T extends TextView> T decimal(T field) {
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setKeyListener(DigitsKeyListener.getInstance("0123456789.,"));
        return field;
    }

    /** A bare field gets the side margins of a dialog. */
    static View inDialog(View field) {
        FrameLayout frame = new FrameLayout(field.getContext());
        int side = dp(field.getContext(), DIALOG_SIDE_DP);
        frame.setPadding(side, 0, side, 0);
        frame.addView(field);
        return frame;
    }
}
