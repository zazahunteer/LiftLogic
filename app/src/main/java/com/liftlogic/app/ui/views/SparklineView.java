package com.liftlogic.app.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.liftlogic.app.R;

import java.util.ArrayList;
import java.util.List;

/**
 * A tiny line without axes for a list row. The value is always written next
 * to it, so TalkBack skips the drawing.
 */
public class SparklineView extends View {

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;
    private List<Float> values = new ArrayList<>();

    public SparklineView(Context context) {
        this(context, null);
    }

    public SparklineView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        density = getResources().getDisplayMetrics().density;
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(1.5f * density);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setColor(context.getColor(R.color.text_secondary));
        dotPaint.setColor(context.getColor(R.color.volt));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setValues(List<Float> newValues) {
        values = new ArrayList<>(newValues);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int count = values.size();
        if (count < 2) {
            return;
        }
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (float value : values) {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        float inset = 3 * density;
        float width = getWidth() - 2 * inset;
        float height = getHeight() - 2 * inset;
        float range = max - min;
        path.reset();
        float x = 0;
        float y = 0;
        for (int i = 0; i < count; i++) {
            x = inset + width * i / (count - 1);
            y = range <= 0 ? getHeight() / 2f : inset + height - (values.get(i) - min) / range * height;
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        canvas.drawPath(path, linePaint);
        canvas.drawCircle(x, y, 2.5f * density, dotPaint);
    }
}
