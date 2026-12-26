package com.liftlogic.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import com.liftlogic.app.R;

/**
 * The surface of a {@link ZoomWindow}. It is laid out once at its full size. On the way it is only scaled and
 * cut to a rounded shape, so no text ever moves to another line.
 */
@SuppressLint("ViewConstructor")
final class ZoomShell extends FrameLayout {
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float edgeWidth;
    private float cutHeight;
    private float radius;

    ZoomShell(Context context) {
        super(context);
        edgeWidth = getResources().getDisplayMetrics().density;
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(context.getColor(R.color.glass_stroke));
        setBackgroundResource(R.drawable.bg_zoom_shell);
        setPivotX(0);
        setPivotY(0);
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, getWidth(), Math.round(cutHeight), radius);
            }
        });
    }

    /**
     * @param x      the left edge on the screen, whatever the reading direction is
     * @param scale  the shown width as a share of the full width
     * @param height the shown height on the screen
     * @param corner the corner on the screen
     */
    void place(float x, float y, float scale, float height, float corner) {
        setTranslationX(x);
        setTranslationY(y);
        setScaleX(scale);
        setScaleY(scale);
        cutHeight = height / scale;
        radius = corner / scale;
        edge.setStrokeWidth(edgeWidth / scale);
        invalidateOutline();
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        float half = edge.getStrokeWidth() / 2;
        canvas.drawRoundRect(half, half, getWidth() - half, cutHeight - half, radius - half, radius - half, edge);
    }

    /** True when this point of the screen is on the part of the surface that is shown. */
    boolean covers(float x, float y) {
        float left = getTranslationX();
        float top = getTranslationY();
        return x >= left && x <= left + getWidth() * getScaleX() && y >= top && y <= top + cutHeight * getScaleY();
    }
}
