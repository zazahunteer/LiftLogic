package com.liftlogic.app.ui;

import android.app.Activity;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.RequiresApi;

import com.liftlogic.app.R;

/**
 * How a {@link ZoomWindow} looks at one moment of its way: the surface, the circle, the page behind and the
 * shade. It keeps no state of the movement, so the same number always gives the same picture.
 */
final class ZoomPicture {
    private static final int BLUR_DP = 14;
    private static final float PAGE_SHRINKS = .05f;
    private static final float SHADE_WITH_BLUR = .4f;
    private static final float SHADE = .6f;
    /** The content comes in after the first quarter of the way. */
    private static final float CONTENT_FROM = .25f;
    private static final float CONTENT_TAKES = .45f;
    /** The circle is at its place in the window after half of the way and then stays on it. */
    private static final float CIRCLE_TAKES = .5f;

    private final Activity activity;
    /** The round picture in the header: the window starts exactly on it. */
    private final View start;
    /** The place of the same picture in the content. */
    private final View place;
    private final View circle;
    private final ZoomLayer layer;
    private final View content;
    private final View behind;
    private boolean placeWasSeen = true;
    private int blurNow;

    ZoomPicture(Activity activity, View start, View place, View circle, ZoomLayer layer, View content) {
        this.activity = activity;
        this.start = start;
        this.place = place;
        this.circle = circle;
        this.layer = layer;
        this.content = content;
        behind = activity.findViewById(android.R.id.content);
    }

    /** False when one of the parts has no size: such a window could not be seen, and nothing would close it. */
    boolean isReady() {
        return start.getWidth() > 0 && layer.shell.getWidth() > 0 && layer.shell.getHeight() > 0;
    }

    /** The window begins to leave its rest: is the picture in sight, or was the list scrolled past it? */
    void leaves() {
        placeWasSeen = place.getLocalVisibleRect(new Rect());
    }

    /** There is always one circle: the moving one on the way, the one in the content at rest. */
    void showCircle(boolean moving) {
        place.setAlpha(moving ? 0 : 1);
        circle.setVisibility(moving ? View.VISIBLE : View.INVISIBLE);
    }

    /** The left edge of the window on its way, before the hand moves it. */
    float x(float value) {
        return mix(startOnLayer().left, layer.restX(), value);
    }

    float y(float value) {
        return mix(startOnLayer().top, layer.restY(), value);
    }

    float scale(float value) {
        return Math.max(1, mix(start.getWidth(), layer.shell.getWidth(), value)) / layer.shell.getWidth();
    }

    void draw(float value, float handX, float handY) {
        if (!isReady()) {
            return;
        }
        float shown = clamp(value);
        float x = x(value) + handX;
        float y = y(value) + handY;
        float scale = scale(value);
        float height = Math.max(1, mix(start.getHeight(), layer.shell.getHeight(), value));
        layer.shell.place(x, y, scale, height,
                mix(start.getWidth() / 2f, PageUi.dp(activity, ZoomWindow.CORNER_DP), shown));
        content.setAlpha(clamp((value - CONTENT_FROM) / CONTENT_TAKES));
        drawCircle(handX, handY, scale, value);
        drawBehind(shown);
    }

    private void drawCircle(float handX, float handY, float scale, float value) {
        Rect from = startOnLayer();
        Rect to = new Rect(0, 0, place.getWidth(), place.getHeight());
        layer.shell.offsetDescendantRectToMyCoords(place, to);
        if (!placeWasSeen) {
            // The list is still on its way back to the top: fly from where the picture will be.
            to.offset(0, content.findViewById(R.id.zoomScroll).getScrollY());
        }
        float way = clamp(value / CIRCLE_TAKES);
        float size = mix(from.width(), to.width() * scale, way) / Math.max(1, circle.getWidth());
        circle.setPivotX(0);
        circle.setPivotY(0);
        circle.setScaleX(size);
        circle.setScaleY(size);
        // The hand moves both ends of the way, so the circle never leaves the window.
        circle.setTranslationX(mix(from.left, x(value) + to.left * scale, way) + handX);
        circle.setTranslationY(mix(from.top, y(value) + to.top * scale, way) + handY);
        // Only when the list was scrolled past the picture there is no circle to continue from.
        circle.setAlpha(placeWasSeen ? 1 : clamp((1 - value) / CIRCLE_TAKES));
    }

    private void drawBehind(float shown) {
        behind.setPivotX(behind.getWidth() / 2f);
        behind.setPivotY(behind.getHeight() * .45f);
        behind.setScaleX(1 - PAGE_SHRINKS * shown);
        behind.setScaleY(1 - PAGE_SHRINKS * shown);
        boolean blurs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
        layer.shade.setAlpha((blurs ? SHADE_WITH_BLUR : SHADE) * shown);
        int blur = Math.round(PageUi.dp(activity, BLUR_DP) * shown);
        if (blurs && blur != blurNow) {
            blurNow = blur;
            Blur.set(behind, blur);
        }
    }

    /** The bounds of the round picture, without the shrinking of the page. */
    private Rect startOnLayer() {
        Rect bounds = new Rect(0, 0, start.getWidth(), start.getHeight());
        ((ViewGroup) activity.getWindow().getDecorView()).offsetDescendantRectToMyCoords(start, bounds);
        return bounds;
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private static final class Blur {
        static void set(View view, int radius) {
            view.setRenderEffect(radius <= 0 ? null
                    : RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        }
    }

    static float mix(float from, float to, float share) {
        return from + (to - from) * share;
    }

    static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }
}
