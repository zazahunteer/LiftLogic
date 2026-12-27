package com.liftlogic.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.liftlogic.app.R;

/** The layer above the page that holds a {@link ZoomWindow}: the shade, the surface, and what the finger does. */
@SuppressLint("ViewConstructor")
final class ZoomLayer extends FrameLayout {
    /** What the window does with the finger. All points are in this layer. */
    interface Hand {
        /** False while the window goes away: then the page under it is free again. */
        boolean isOpen();

        boolean isMoving();

        /** True when the content is at its top, so a pull down belongs to the window. */
        boolean canPull();

        void pullStarted(float x, float y);

        void pulled(float x, float y);

        /** @param velocity pixels a second, positive is down */
        void pullEnded(float velocity);

        /** A tap on the window on its way back, or next to the window. */
        void turnAround();

        /** The layer has a new size or new system bars. */
        void resized();
    }

    private static final int MAX_WIDTH_DP = 600;
    private static final float HEIGHT = .9f;

    final View shade;
    final ZoomShell shell;
    /** The part of the surface under the edge of the screen: there its lower corners are not seen. */
    final int below;
    private final Hand hand;
    private final int slop;
    private Insets bars = Insets.NONE;
    private VelocityTracker tracker;
    private float downX;
    private float downY;
    private boolean pulling;
    private boolean caught;

    ZoomLayer(Context context, int below, Hand hand) {
        super(context);
        setId(R.id.zoomLayer);
        this.below = below;
        this.hand = hand;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        // The numbers of the layer are places on the screen, so it does not mirror. The content inside does.
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        shade = new View(context);
        shade.setBackgroundColor(Color.BLACK);
        addView(shade, new LayoutParams(-1, -1));
        shell = new ZoomShell(context);
        addView(shell, new LayoutParams(0, 0));
        ViewCompat.setOnApplyWindowInsetsListener(this, (view, insets) -> {
            bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            requestLayout();
            return insets;
        });
    }

    /** False while the window goes away: nothing new belongs on it. */
    boolean isWanted() {
        return hand.isOpen();
    }

    int bottomBar() {
        return bars.bottom;
    }

    /** The left edge of the open window. */
    float restX() {
        return bars.left + (getWidth() - bars.left - bars.right - shell.getWidth()) / 2f;
    }

    /** The top edge of the open window. */
    float restY() {
        return getHeight() + below - shell.getHeight();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = MeasureSpec.getSize(heightSpec);
        shell.getLayoutParams().width = Math.min(width - bars.left - bars.right, PageUi.dp(getContext(), MAX_WIDTH_DP));
        shell.getLayoutParams().height = Math.min(Math.round(height * HEIGHT), height - bars.top) + below;
        super.onMeasure(widthSpec, heightSpec);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        hand.resized();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean leaving = !hand.isOpen() && !caught;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && leaving && !shell.covers(event.getX(), event.getY())) {
            return false;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                pulling = false;
                track(event, true);
                // Rows can not be tapped on the way, and a tap next to the window is for the window.
                caught = hand.isMoving() || !shell.covers(downX, downY);
                return caught;
            case MotionEvent.ACTION_MOVE:
                track(event, false);
                return startsPull(event) && hand.canPull();
            default:
                return false;
        }
    }

    private boolean startsPull(MotionEvent event) {
        float down = event.getY() - downY;
        return down > slop && down > Math.abs(event.getX() - downX);
    }

    @SuppressLint("ClickableViewAccessibility") // The close button and Back do the same for everybody.
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        track(event, false);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (!pulling && shell.covers(downX, downY) && (startsPull(event) || !caught)) {
                    pulling = true;
                    hand.pullStarted(event.getX(), event.getY());
                } else if (pulling) {
                    hand.pulled(event.getX(), event.getY());
                }
                return true;
            case MotionEvent.ACTION_UP:
                tap(event);
                endPull(speed());
                return true;
            case MotionEvent.ACTION_CANCEL:
                endPull(0);
                return true;
            default:
                return true;
        }
    }

    private void tap(MotionEvent event) {
        boolean still = Math.abs(event.getX() - downX) <= slop && Math.abs(event.getY() - downY) <= slop;
        boolean onWindow = shell.covers(downX, downY);
        // Next to the window it closes. On the window a tap matters only while it goes away: it comes back.
        if (!pulling && still && onWindow != hand.isOpen()) {
            hand.turnAround();
        }
    }

    private void endPull(float velocity) {
        if (pulling) {
            pulling = false;
            hand.pullEnded(velocity);
        }
        caught = false;
        if (tracker != null) {
            tracker.recycle();
            tracker = null;
        }
    }

    private void track(MotionEvent event, boolean fresh) {
        if (fresh && tracker != null) {
            tracker.recycle();
            tracker = null;
        }
        if (tracker == null) {
            tracker = VelocityTracker.obtain();
        }
        tracker.addMovement(event);
    }

    private float speed() {
        if (tracker == null) {
            return 0;
        }
        tracker.computeCurrentVelocity(1000);
        return tracker.getYVelocity();
    }
}
