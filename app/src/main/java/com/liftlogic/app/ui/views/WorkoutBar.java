package com.liftlogic.app.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;

import com.liftlogic.app.R;

/** One piece for every exercise of the workout. It fills with the sets that are done. */
public final class WorkoutBar extends View {
    private static final int HEIGHT_DP = 4;
    private static final int GAP_DP = 4;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float[] shares = new float[0];

    public WorkoutBar(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    /** @param shares for every exercise the part that is done, from 0 to 1 */
    public void show(float[] shares) {
        this.shares = shares.clone();
        invalidate();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Math.round(dp(HEIGHT_DP)));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (shares.length == 0) {
            return;
        }
        float gap = dp(GAP_DP);
        float piece = (getWidth() - gap * (shares.length - 1)) / shares.length;
        boolean mirrored = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < shares.length; i++) {
            float start = (mirrored ? shares.length - 1 - i : i) * (piece + gap);
            draw(canvas, start, piece, R.color.surface_higher);
            float done = piece * Math.max(0, Math.min(1, shares[i]));
            if (done > 0) {
                draw(canvas, mirrored ? start + piece - done : start, done, R.color.text);
            }
        }
    }

    private void draw(Canvas canvas, float start, float width, int color) {
        paint.setColor(getContext().getColor(color));
        float radius = getHeight() / 2f;
        canvas.drawRoundRect(start, 0, start + width, getHeight(), radius, radius, paint);
    }
}
