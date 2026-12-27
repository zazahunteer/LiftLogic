package com.liftlogic.app.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.activity.BackEventCompat;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.liftlogic.app.R;

/**
 * A tall window that grows out of the round control it was opened with and goes back into it. One number,
 * from 0 (the circle) to 1 (the open window), decides everything on the screen. A spring moves this number,
 * a finger can take it over at any moment, and then nothing jumps.
 */
final class ZoomWindow implements ZoomLayer.Hand {
    /** What is inside the window. */
    interface Page {
        CharSequence title();

        /** The content under the title. It scrolls when it is longer than the window. */
        View create(ViewGroup parent);

        /** The view inside the content that the circle flies to. */
        View place();

        /** A copy of the circle that is seen on the way. It is laid out at the size of {@link #place}. */
        View circle(ViewGroup parent);

        /** Draws the values again, for example after a change on another screen. */
        void refresh();
    }

    static final int CORNER_DP = 28;
    /** The spring: about 400 ms to open with almost no bounce, a little faster and without one to close. */
    private static final float OPEN_STIFFNESS = 260;
    private static final float OPEN_DAMPING = .85f;
    private static final float CLOSE_STIFFNESS = 360;
    /** A pull over this share of the height would close the window completely. */
    private static final float PULL_RANGE = .7f;
    private static final float LET_GO_BELOW = .78f;
    private static final float FLING = 1.6f;
    private static final float SMALLEST_BY_HAND = .15f;
    private static final float BACK_SHRINKS = .22f;
    private static final int BACK_MOVES_DP = 24;

    private final BaseActivity activity;
    private final View opener;
    private final Page page;
    private final View behind;
    private final ZoomLayer layer;
    private final NestedScrollView scroll;
    private final TextView heading;
    private final ZoomPicture picture;
    private final SpringAnimation spring;
    private final OnBackPressedCallback back = new BackGesture();

    /** 0 is the circle, 1 is the open window. */
    private float at;
    private boolean wanted = true;
    /** False again when the window is completely back in the circle. */
    private boolean there;
    private boolean moving = true;
    /** How far the hand has moved the window from its way. It goes back to 0 together with the spring. */
    private float handX;
    private float handY;
    private float handAt = 1;
    private float handStartX;
    private float handStartY;
    private float pullX;
    private float pullY;
    private float pullAt;
    private float pullStartY;
    private int widthNow;

    private ZoomWindow(BaseActivity activity, View opener, View start, Page page) {
        this.activity = activity;
        this.opener = opener;
        this.page = page;
        behind = activity.findViewById(android.R.id.content);
        layer = new ZoomLayer(activity, PageUi.dp(activity, CORNER_DP), this);
        View frame = activity.getLayoutInflater().inflate(R.layout.view_zoom_window, layer.shell, false);
        // The layer counts places on the screen, the content reads in the direction of the language.
        frame.setLayoutDirection(activity.getResources().getConfiguration().getLayoutDirection());
        layer.shell.addView(frame);
        heading = frame.findViewById(R.id.zoomTitle);
        heading.setText(page.title());
        scroll = frame.findViewById(R.id.zoomScroll);
        scroll.addView(page.create(scroll));
        frame.findViewById(R.id.zoomClose).setOnClickListener(view -> close());
        ViewCompat.setAccessibilityPaneTitle(layer.shell, page.title());
        View circle = page.circle(layer);
        layer.addView(circle);
        picture = new ZoomPicture(activity, start, page.place(), circle, layer, frame);
        spring = new SpringAnimation(new FloatValueHolder(0));
        spring.setSpring(new SpringForce(1)).setMinValue(0).setMinimumVisibleChange(.001f);
        spring.addUpdateListener((animation, value, velocity) -> draw(value));
        spring.addEndListener((animation, canceled, value, velocity) -> {
            if (!canceled) {
                rest();
            }
        });
    }

    /**
     * @param opener the control that was tapped. It is away while the window is open and gets the focus back.
     * @param start  the round picture inside it
     * @param still  true shows the window at once, for example after the screen was made again
     */
    static ZoomWindow open(BaseActivity activity, View opener, View start, Page page, boolean still) {
        ZoomWindow window = new ZoomWindow(activity, opener, start, page);
        window.show(still);
        return window;
    }

    /** Where a message has to go to be seen, or null when this screen has no such window. */
    @Nullable
    static View front(Activity activity) {
        ZoomLayer layer = activity.getWindow().getDecorView().findViewById(R.id.zoomLayer);
        return layer != null && layer.isWanted() ? layer : null;
    }

    private void show(boolean still) {
        there = true;
        View focused = activity.getCurrentFocus();
        if (focused != null) {
            WindowCompat.getInsetsController(activity.getWindow(), focused).hide(WindowInsetsCompat.Type.ime());
            focused.clearFocus();
        }
        layer.setVisibility(View.INVISIBLE);
        ((ViewGroup) activity.getWindow().getDecorView()).addView(layer, new ViewGroup.LayoutParams(-1, -1));
        ViewCompat.requestApplyInsets(layer);
        // Until its first picture the layer is not seen and gets no touches, and the page stays as it was.
        OneShotPreDrawListener.add(layer, () -> {
            if (!there) {
                return;
            }
            if (!picture.isReady()) {
                leave();
                return;
            }
            behind.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            ((ViewGroup) behind).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            // With the screen as the owner this one stays in front of the other handlers after every return.
            activity.getOnBackPressedDispatcher().addCallback(activity, back);
            startMoving();
            draw(0);
            layer.setVisibility(View.VISIBLE);
            if (still) {
                draw(1);
                rest();
            } else {
                go(true, 0);
            }
        });
    }

    boolean isOpen(boolean orLeaving) {
        return there && (wanted || orLeaving);
    }

    /** Draws the content again. The window stays where it is. */
    void refresh() {
        page.refresh();
    }

    void close() {
        go(false, 0);
    }

    private void startMoving() {
        if (!moving) {
            picture.leaves();
            scroll.smoothScrollTo(0, 0);
        }
        moving = true;
        picture.showCircle(true);
        opener.setAlpha(0);
    }

    /** @param velocity of the number, a second */
    private void go(boolean toOpen, float velocity) {
        startMoving();
        wanted = toOpen;
        back.setEnabled(toOpen);
        handAt = at;
        handStartX = handX;
        handStartY = handY;
        if (!Motion.enabled()) {
            spring.cancel();
            draw(toOpen ? 1 : 0);
            rest();
            return;
        }
        spring.getSpring().setStiffness(toOpen ? OPEN_STIFFNESS : CLOSE_STIFFNESS)
                .setDampingRatio(toOpen ? OPEN_DAMPING : SpringForce.DAMPING_RATIO_NO_BOUNCY);
        if (!spring.isRunning()) {
            spring.setStartValue(at).setStartVelocity(velocity);
        }
        spring.animateToFinalPosition(toOpen ? 1 : 0);
    }

    /** The number has arrived. */
    private void rest() {
        handX = 0;
        handY = 0;
        if (!wanted) {
            remove();
            return;
        }
        draw(1);
        moving = false;
        picture.showCircle(false);
        speakFrom(heading);
    }

    private void remove() {
        draw(0);
        back.remove();
        opener.setAlpha(1);
        behind.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        ((ViewGroup) behind).setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        leave();
        speakFrom(opener);
    }

    /** Takes the layer off the screen. The page under it gets every touch again. */
    private void leave() {
        ((ViewGroup) activity.getWindow().getDecorView()).removeView(layer);
        there = false;
    }

    /** This is a layer and no system window, so nobody else moves the screen reader into it and back. */
    @SuppressLint("AccessibilityFocus")
    private static void speakFrom(View view) {
        view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
    }

    /** The screen goes away together with the window. */
    void forget() {
        spring.cancel();
        there = false;
    }

    private void draw(float value) {
        at = value;
        if (spring.isRunning()) {
            // What the hand has moved goes home together with the number.
            float shown = ZoomPicture.clamp(value);
            float way = wanted ? (1 - shown) / Math.max(.001f, 1 - handAt) : shown / Math.max(.001f, handAt);
            handX = handStartX * ZoomPicture.clamp(way);
            handY = handStartY * ZoomPicture.clamp(way);
        }
        picture.draw(value, handX, handY);
    }

    @Override
    public boolean isOpen() {
        return wanted;
    }

    @Override
    public boolean isMoving() {
        // The last moment of the spring is not seen any more, so the rows already answer.
        return moving && (!wanted || at < .97f);
    }

    @Override
    public boolean canPull() {
        return !scroll.canScrollVertically(-1);
    }

    @Override
    public void pullStarted(float x, float y) {
        spring.cancel();
        startMoving();
        wanted = true;
        pullAt = at;
        pullStartY = y;
        // The point of the window under the finger. It stays there.
        pullX = (x - layer.shell.getTranslationX()) / layer.shell.getScaleX();
        pullY = (y - layer.shell.getTranslationY()) / layer.shell.getScaleX();
    }

    @Override
    public void pulled(float x, float y) {
        float range = layer.getHeight() * PULL_RANGE;
        float down = Math.max(0, y - pullStartY);
        float value = Math.max(SMALLEST_BY_HAND, Math.min(1, pullAt) - down / range);
        float scale = picture.scale(value);
        float held = Math.min(1, down / PageUi.dp(activity, 48));
        handX = (x - pullX * scale - picture.x(value)) * held;
        handY = pullStartY + down - pullY * scale - picture.y(value);
        draw(value);
    }

    @Override
    public void pullEnded(float velocity) {
        float speed = -velocity / (layer.getHeight() * PULL_RANGE);
        go(at >= LET_GO_BELOW && speed > -FLING, speed);
    }

    @Override
    public void turnAround() {
        go(!wanted, 0);
    }

    @Override
    public void resized() {
        int bottom = layer.below + layer.bottomBar();
        if (scroll.getPaddingBottom() != bottom) {
            scroll.setPadding(0, 0, 0, bottom);
        }
        if (widthNow != 0 && widthNow != layer.getWidth()) {
            // The screen was turned: names and values may need other places.
            layer.post(page::refresh);
        }
        widthNow = layer.getWidth();
        layer.post(() -> {
            if (there) {
                draw(moving ? at : 1);
            }
        });
    }

    /** Back moves the window with the finger. A gesture that is taken back lets it return. */
    private final class BackGesture extends OnBackPressedCallback {
        private float startY;

        BackGesture() {
            super(true);
        }

        @Override
        public void handleOnBackStarted(@NonNull BackEventCompat event) {
            startY = event.getTouchY();
            spring.cancel();
            startMoving();
        }

        @Override
        public void handleOnBackProgressed(@NonNull BackEventCompat event) {
            float progress = event.getProgress();
            int side = event.getSwipeEdge() == BackEventCompat.EDGE_LEFT ? 1 : -1;
            float value = 1 - BACK_SHRINKS * progress;
            float small = layer.shell.getWidth() * (1 - value) / 2;
            // It shrinks around its own middle, a little towards the finger, and not towards the circle yet.
            handX = layer.restX() + small + side * progress * PageUi.dp(activity, BACK_MOVES_DP) - picture.x(value);
            handY = layer.restY() + (event.getTouchY() - startY) * .1f * progress - picture.y(value);
            draw(value);
        }

        @Override
        public void handleOnBackCancelled() {
            go(true, 0);
        }

        @Override
        public void handleOnBackPressed() {
            go(false, 0);
        }
    }
}
