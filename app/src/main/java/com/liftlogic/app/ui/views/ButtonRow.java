package com.liftlogic.app.ui.views;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

/** Buttons side by side, or one under the other when their full words do not fit (large text, small screen). */
public class ButtonRow extends LinearLayout {
    private static final int GAP_DP = 8;

    /** The margins of the layout file: start and top of every child. They come back when the row fits again. */
    private int[] starts = {};
    private int[] tops = {};

    public ButtonRow(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        starts = new int[getChildCount()];
        tops = new int[getChildCount()];
        for (int i = 0; i < getChildCount(); i++) {
            LayoutParams params = (LayoutParams) getChildAt(i).getLayoutParams();
            starts[i] = params.getMarginStart();
            tops[i] = params.topMargin;
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int wanted = getPaddingLeft() + getPaddingRight();
        int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            LayoutParams params = (LayoutParams) child.getLayoutParams();
            if (child.getVisibility() != GONE && params.weight == 0) {
                child.measure(free, free);
                // Always the margins of the file: those of the stacked row are smaller and the row would flip back.
                int start = i < starts.length ? starts[i] : params.getMarginStart();
                wanted += child.getMeasuredWidth() + start + params.getMarginEnd();
            }
        }
        boolean stacked = MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED
                && wanted > MeasureSpec.getSize(widthSpec);
        setOrientation(stacked ? VERTICAL : HORIZONTAL);
        setGravity(stacked ? Gravity.START : Gravity.CENTER_VERTICAL);
        placeChildren(stacked);
        super.onMeasure(widthSpec, heightSpec);
    }

    /** One under the other the buttons begin at one line and do not touch. */
    private void placeChildren(boolean stacked) {
        boolean first = true;
        for (int i = 0; i < Math.min(getChildCount(), starts.length); i++) {
            View child = getChildAt(i);
            LayoutParams params = (LayoutParams) child.getLayoutParams();
            boolean button = child.getVisibility() != GONE && params.weight == 0;
            // A text button is moved out by its padding on the side where it stands: here that is the start.
            params.setMarginStart(stacked ? Math.min(starts[i], params.getMarginEnd()) : starts[i]);
            params.topMargin = stacked && button && !first
                    ? Math.round(GAP_DP * getResources().getDisplayMetrics().density) : tops[i];
            params.resolveLayoutDirection(getLayoutDirection());
            first &= !button;
        }
    }
}
