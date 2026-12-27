package com.liftlogic.app.ui;

import android.app.Activity;
import android.app.Dialog;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDragHandleView;
import com.liftlogic.app.R;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * Opens content as a bottom sheet. A swipe, a visible control and the system
 * Back all close it the same way, and the focus returns to what opened it.
 */
public final class Sheets {

    private static final int MAX_WIDTH_DP = 600;

    /** The sheets on screen, the front one first. A closed sheet leaves in its dismiss listener. */
    private static final Deque<BottomSheetDialog> OPEN = new ArrayDeque<>();

    private Sheets() {
    }

    /** Where a message has to go to be seen: the front sheet or window of this screen, or null when none is open. */
    @Nullable
    static View front(Activity activity) {
        for (BottomSheetDialog sheet : OPEN) {
            if (sheet.isShowing() && sheet.getOwnerActivity() == activity) {
                return sheet.findViewById(android.R.id.content);
            }
        }
        return ZoomWindow.front(activity);
    }

    /** About 90 % of the screen for a tall sheet, leaving a slim sliver of the page above it. */
    private static final float TALL = .9f;
    private static final int BLUR_DP = 20;

    /** Puts the content into a sheet and tells TalkBack what the sheet is called. */
    static void fill(BottomSheetDialog sheet, View content) {
        sheet.setContentView(content);
        Spoken.name(sheet, content);
    }

    /** @param opener the control that opened the sheet, or null */
    public static BottomSheetDialog show(BaseActivity activity, View content, @Nullable View opener) {
        return show(activity, content, opener, false);
    }

    /** The buttons stay in sight under content that scrolls, so nobody has to look for them. */
    static BottomSheetDialog showWithButtons(BaseActivity activity, View content, View buttons) {
        LinearLayout whole = PageUi.column(activity);
        whole.addView(scrolling(activity, content), new LinearLayout.LayoutParams(-1, -2, 1));
        whole.addView(buttons, new LinearLayout.LayoutParams(-1, -2));
        return show(activity, new BottomSheetDialog(activity), whole, null);
    }

    private static NestedScrollView scrolling(BaseActivity activity, View content) {
        LinearLayout column = PageUi.column(activity);
        column.addView(new BottomSheetDragHandleView(activity), new LinearLayout.LayoutParams(-1, -2));
        liftFirst(content);
        column.addView(content, new LinearLayout.LayoutParams(-1, -2));
        NestedScrollView scroll = new NestedScrollView(activity);
        scroll.addView(column);
        return scroll;
    }

    /** The first heading needs no gap above it: the handle of the sheet has one already. */
    private static void liftFirst(View content) {
        View first = content instanceof LinearLayout ? ((LinearLayout) content).getChildAt(0) : null;
        if (first != null) {
            ((LinearLayout.LayoutParams) first.getLayoutParams()).topMargin = 0;
        }
    }

    /**
     * @param tall opens at about 90 % of the screen height in the glass-like shell (one static
     *             surface with a light edge). Where the device supports and allows window blur
     *             (Android 12+, not in battery saver or reduced effects) the page behind is
     *             blurred; otherwise it is dimmed as usual. Longer content still scrolls.
     */
    public static BottomSheetDialog show(BaseActivity activity, View content, @Nullable View opener, boolean tall) {
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        NestedScrollView scroll = scrolling(activity, content);
        if (tall) {
            makeTall(activity, dialog, scroll.getChildAt(0));
        }
        return show(activity, dialog, scroll, opener);
    }

    private static BottomSheetDialog show(BaseActivity activity, BottomSheetDialog dialog, View whole,
                                          @Nullable View opener) {
        fill(dialog, whole);
        BottomSheetBehavior<?> behavior = dialog.getBehavior();
        behavior.setMaxWidth(PageUi.dp(activity, MAX_WIDTH_DP));
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);

        LifecycleEventObserver observer = (source, event) -> {
            if (event == Lifecycle.Event.ON_DESTROY) {
                dialog.dismiss();
            }
        };
        activity.getLifecycle().addObserver(observer);
        dialog.setOnDismissListener(closed -> {
            OPEN.remove(dialog);
            activity.getLifecycle().removeObserver(observer);
            if (opener != null && opener.isAttachedToWindow()) {
                opener.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED);
            }
        });
        dialog.setOwnerActivity(activity);
        OPEN.push(dialog);
        dialog.show();
        return dialog;
    }

    /** Puts the cursor into a field of an open sheet or dialog. The keyboard comes as soon as it can be taken. */
    static void type(Dialog dialog, EditText field) {
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        field.requestFocus();
        Runnable keyboard = () -> WindowCompat.getInsetsController(window, field).show(WindowInsetsCompat.Type.ime());
        if (field.hasWindowFocus()) {
            keyboard.run();
            return;
        }
        ViewTreeObserver.OnWindowFocusChangeListener waiting = new ViewTreeObserver.OnWindowFocusChangeListener() {
            @Override
            public void onWindowFocusChanged(boolean focused) {
                if (focused) {
                    field.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
                    field.post(keyboard);
                }
            }
        };
        field.getViewTreeObserver().addOnWindowFocusChangeListener(waiting);
    }

    private static void makeTall(BaseActivity activity, BottomSheetDialog dialog, View column) {
        // At least and at most about 90 %: a short sheet still reads as one tall shell, and a
        // long one leaves a sliver of the page visible and scrolls inside.
        int tallHeight = Math.round(activity.getResources().getDisplayMetrics().heightPixels * TALL);
        column.setMinimumHeight(tallHeight);
        dialog.getBehavior().setMaxHeight(tallHeight);
        int blur = PageUi.dp(activity, BLUR_DP);
        dialog.setOnShowListener(shown -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundTintList(null);
                sheet.setBackgroundResource(R.drawable.bg_account_shell);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Blur.attach(dialog, blur);
            }
        });
    }

    /** Window blur behind a dialog, only where the system offers it (API 31+). */
    @RequiresApi(Build.VERSION_CODES.S)
    private static final class Blur {

        static void attach(BottomSheetDialog dialog, int radius) {
            Window window = dialog.getWindow();
            if (window == null) {
                return;
            }
            WindowManager manager = window.getWindowManager();
            // Blur can be switched off at any time (battery saver, reduced effects), so the
            // dim follows the live state: lighter with blur, the usual dim without it.
            Consumer<Boolean> apply = enabled -> {
                if (enabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    window.getAttributes().setBlurBehindRadius(radius);
                    window.setDimAmount(.35f);
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    window.setDimAmount(.6f);
                }
                window.setAttributes(window.getAttributes());
            };
            // The listener is called once at once with the current state.
            manager.addCrossWindowBlurEnabledListener(apply);
            window.getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View view) {
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View view) {
                    manager.removeCrossWindowBlurEnabledListener(apply);
                }
            });
        }
    }
}
