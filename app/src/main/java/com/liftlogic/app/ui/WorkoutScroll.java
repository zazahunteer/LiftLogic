package com.liftlogic.app.ui;

import android.graphics.Rect;
import android.view.View;

import androidx.core.view.OneShotPreDrawListener;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import java.util.function.Supplier;

/** Moves the list of the workout, so the next set is always where the thumb is. */
final class WorkoutScroll {
    private static final int ROOM_DP = 8;

    private final RecyclerView list;

    WorkoutScroll(RecyclerView list) {
        this.list = list;
        list.setLayoutManager(new LinearLayoutManager(list.getContext()));
        ((SimpleItemAnimator) list.getItemAnimator()).setSupportsChangeAnimations(false);
    }

    /** Without a movement, for the first look at the screen. */
    void startAt(int position) {
        ((LinearLayoutManager) list.getLayoutManager()).scrollToPositionWithOffset(Math.max(0, position), 0);
    }

    void toTop(int position) {
        if (!Motion.enabled()) {
            startAt(position);
            return;
        }
        LinearSmoothScroller scroller = new LinearSmoothScroller(list.getContext()) {
            @Override
            protected int getVerticalSnapPreference() {
                return SNAP_TO_START;
            }
        };
        scroller.setTargetPosition(position);
        list.getLayoutManager().startSmoothScroll(scroller);
    }

    /** The rest timer takes room at the bottom. After the next layout this view stays above it. */
    void keepVisible(Supplier<View> row) {
        OneShotPreDrawListener.add(list, () -> {
            View next = row.get();
            if (next == null || !next.isAttachedToWindow()) {
                return;
            }
            Rect place = new Rect(0, 0, next.getWidth(), next.getHeight());
            list.offsetDescendantRectToMyCoords(next, place);
            int hidden = place.bottom + PageUi.dp(list.getContext(), ROOM_DP) - list.getHeight();
            if (hidden > 0) {
                list.post(() -> list.smoothScrollBy(0, hidden));
            }
        });
    }
}
