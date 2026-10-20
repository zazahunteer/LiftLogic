package com.liftlogic.app.ui;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Edge to edge: the app draws behind the status bar and the navigation bar,
 * and the few views that touch them get the bar height as extra padding.
 */
public final class SystemBars {

    /** Longer lines are hard to read, so on a wide screen the page stays in the middle. */
    private static final int MAX_WIDTH_DP = 720;

    private SystemBars() {
    }

    /** Lets the window draw behind the system bars. Call before setContentView. */
    public static void enable(Activity activity) {
        WindowCompat.setDecorFitsSystemWindows(activity.getWindow(), false);
        ViewCompat.setOnApplyWindowInsetsListener(activity.findViewById(android.R.id.content), (v, windowInsets) -> {
            padSides(v, windowInsets);
            return windowInsets;
        });
    }

    /** Keeps the page away from a camera or a navigation bar at the side, and not wider than it reads well. */
    private static void padSides(View content, WindowInsetsCompat windowInsets) {
        Insets bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
        DisplayMetrics screen = content.getResources().getDisplayMetrics();
        int margin = Math.max(0, (screen.widthPixels - Math.round(MAX_WIDTH_DP * screen.density)) / 2);
        int left = Math.max(bars.left, margin);
        int right = Math.max(bars.right, margin);
        content.setPadding(left, content.getPaddingTop(), right, content.getPaddingBottom());
        View page = ((ViewGroup) content).getChildAt(0);
        if (left + right > 0 && page != null && page.getBackground() != null) {
            // The background of the page fills the sides too.
            Drawable background = page.getBackground();
            page.setBackground(null);
            content.setBackground(background);
        }
    }

    /** Adds the status bar height to the top padding of the view. */
    public static void padTop(View view) {
        apply(view, true, false, false);
    }

    /** Adds the navigation bar height to the bottom padding of the view. */
    public static void padBottom(View view) {
        apply(view, false, true, false);
    }

    /** Like padBottom, and when the keyboard is open the keyboard height is used instead. */
    public static void padBottomWithKeyboard(View view) {
        apply(view, false, true, true);
    }

    public static void padTopAndBottom(View view) {
        apply(view, true, true, false);
    }

    /**
     * For a scrolling screen with text fields: status bar on top, navigation bar or keyboard below.
     * The keyboard makes the view shorter and does not pad it: a scroll view brings the focused
     * field into its height, and would leave it behind the keyboard.
     */
    public static void padScreen(View view) {
        apply(view, true, true, false);
        View content = (View) view.getParent();
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, windowInsets) -> {
            if (v.getId() == android.R.id.content) {
                padSides(v, windowInsets);
            }
            int keyboard = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), keyboard);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(content);
    }

    private static void apply(View view, boolean top, boolean bottom, boolean keyboard) {
        final int start = view.getPaddingStart();
        final int startTop = view.getPaddingTop();
        final int end = view.getPaddingEnd();
        final int startBottom = view.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int bottomInset = bars.bottom;
            if (keyboard) {
                bottomInset = Math.max(bottomInset, windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            }
            // Relative: the reading direction is not known yet when the numbers are taken.
            v.setPaddingRelative(start, startTop + (top ? bars.top : 0), end, startBottom + (bottom ? bottomInset : 0));
            // Not consumed: the other views of the screen need the same numbers.
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(view);
    }
}
