package com.liftlogic.app.ui;

import android.content.res.Configuration;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.liftlogic.app.R;

/** A phone on its side or a very small phone: what usually stays in place would leave no room for the page. */
final class LowScreen {

    /** Below this height the selectors of a page scroll with it. */
    private static final int SHORT_DP = 640;
    /** Below this height and above this width, a phone on its side, bars stand next to each other. */
    private static final int LOW_DP = 480;
    private static final int WIDE_DP = 560;

    private LowScreen() {
    }

    /** Puts a bar that is pinned above a list into the list while the screen is short, so it scrolls away. */
    static View unpin(View page, int barId, int scrollId) {
        View bar = page.findViewById(barId);
        ViewGroup list = (ViewGroup) ((ViewGroup) page.findViewById(scrollId)).getChildAt(0);
        onResize(page, () -> {
            ViewGroup place = page.getResources().getConfiguration().screenHeightDp < SHORT_DP ? list : (ViewGroup) page;
            if (bar.getParent() == place) {
                return;
            }
            ((ViewGroup) bar.getParent()).removeView(bar);
            // The list has the margins of the screen already.
            int side = place == list ? 0 : page.getResources().getDimensionPixelSize(R.dimen.screen_margin);
            bar.setPadding(side, bar.getPaddingTop(), side, bar.getPaddingBottom());
            bar.setBackgroundResource(place == list ? 0 : R.color.bg);
            place.addView(bar, 0);
        });
        return page;
    }

    /** The bars at the bottom, one above the other or, on a low screen, side by side. */
    static void dock(LinearLayout bars) {
        SystemBars.padBottom(bars);
        int gap = bars.getResources().getDimensionPixelSize(R.dimen.space_xs);
        onResize((View) bars.getParent(), () -> {
            Configuration screen = bars.getResources().getConfiguration();
            boolean low = screen.screenHeightDp < LOW_DP && screen.screenWidthDp >= WIDE_DP;
            bars.setOrientation(low ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            bars.setGravity(low ? Gravity.CENTER_VERTICAL : Gravity.NO_GRAVITY);
            for (int i = 0; i < bars.getChildCount(); i++) {
                View bar = bars.getChildAt(i);
                boolean last = i == bars.getChildCount() - 1;
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) bar.getLayoutParams();
                params.width = low ? 0 : LinearLayout.LayoutParams.MATCH_PARENT;
                params.weight = low ? i + 1 : 0;
                params.setMarginEnd(low && !last ? gap : 0);
                params.bottomMargin = low || last ? 0 : gap;
                bar.setLayoutParams(params);
            }
        });
    }

    /** Runs now and again when the phone is turned or the window gets another size. */
    private static void onResize(View root, Runnable arrange) {
        arrange.run();
        root.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top != oldBottom - oldTop) {
                v.post(arrange);
            }
        });
    }
}
