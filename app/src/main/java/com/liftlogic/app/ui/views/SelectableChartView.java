package com.liftlogic.app.ui.views;

import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import java.util.List;

/**
 * What the line chart and the bar chart share: tap or drag sideways to select
 * a point, while a vertical drag still scrolls the page. Every point is also a
 * separate item for TalkBack, with its date and value.
 */
public abstract class SelectableChartView extends View {

    public interface Listener {
        /** @param index the selected point */
        void onPointSelected(int index);
    }

    private final int touchSlop;
    private final PointsHelper helper;
    private Listener listener;
    private float downX;
    private float downY;
    private boolean dragging;

    protected int selected = -1;

    protected SelectableChartView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        helper = new PointsHelper(this);
        ViewCompat.setAccessibilityDelegate(this, helper);
        setFocusable(true);
    }

    protected abstract int itemCount();

    /** The horizontal center of a point, in view pixels. */
    protected abstract float itemX(int index);

    /** What TalkBack reads for a point. */
    protected abstract String describeItem(int index);

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public int getSelectedIndex() {
        return selected;
    }

    /** Call after the data changed, so TalkBack sees the new points. */
    protected void dataChanged() {
        helper.invalidateRoot();
    }

    private void choose(int index, boolean haptic) {
        if (index < 0 || index == selected) {
            return;
        }
        selected = index;
        if (haptic) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        invalidate();
        helper.invalidateRoot();
        if (listener != null) {
            listener.onPointSelected(index);
        }
    }

    private int nearest(float x) {
        int best = -1;
        float distance = Float.MAX_VALUE;
        for (int i = 0; i < itemCount(); i++) {
            float current = Math.abs(itemX(i) - x);
            if (current < distance) {
                distance = current;
                best = i;
            }
        }
        return best;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (itemCount() == 0) {
            return super.onTouchEvent(event);
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(event.getX() - downX);
                float dy = Math.abs(event.getY() - downY);
                if (!dragging && dx > touchSlop && dx > dy) {
                    // A sideways drag belongs to the chart. A vertical one stays with the page.
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) {
                    choose(nearest(event.getX()), true);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging) {
                    choose(nearest(event.getX()), false);
                    performClick();
                }
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    protected boolean dispatchHoverEvent(MotionEvent event) {
        return helper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return helper.dispatchKeyEvent(event) || super.dispatchKeyEvent(event);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, @Nullable Rect previous) {
        super.onFocusChanged(gainFocus, direction, previous);
        helper.onFocusChanged(gainFocus, direction, previous);
    }

    /** Gives TalkBack one item per point. */
    private final class PointsHelper extends ExploreByTouchHelper {

        PointsHelper(@NonNull View host) {
            super(host);
        }

        @Override
        protected int getVirtualViewAt(float x, float y) {
            int index = nearest(x);
            return index < 0 ? INVALID_ID : index;
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < itemCount(); i++) {
                ids.add(i);
            }
        }

        @Override
        protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat node) {
            if (id >= itemCount()) {
                node.setContentDescription("");
                node.setBoundsInParent(new Rect(0, 0, 1, 1));
                return;
            }
            float half = Math.max(getWidth() / (float) Math.max(1, itemCount()) / 2, 12);
            int center = Math.round(itemX(id));
            int left = Math.max(0, Math.round(center - half));
            int right = Math.min(getWidth(), Math.round(center + half));
            node.setContentDescription(describeItem(id));
            node.setBoundsInParent(new Rect(left, 0, Math.max(left + 1, right), Math.max(1, getHeight())));
            node.setSelected(id == selected);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle arguments) {
            if (action == AccessibilityNodeInfoCompat.ACTION_CLICK && id < itemCount()) {
                choose(id, false);
                return true;
            }
            return false;
        }
    }
}
