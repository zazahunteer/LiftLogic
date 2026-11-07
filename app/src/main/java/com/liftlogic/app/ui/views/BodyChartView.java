package com.liftlogic.app.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;

import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import com.liftlogic.app.R;

import java.util.ArrayList;
import java.util.List;

/**
 * The body chart: one metric in one unit on a real time axis.
 *
 * <ul>
 * <li>Measured days are dots. They are not joined, because a line between two
 *     weigh-ins three weeks apart would claim values nobody measured.</li>
 * <li>The trend is drawn apart as a thinner line through the weekly means; it
 *     is joined only between neighbouring weeks that both qualify, so a gap
 *     stays visibly empty.</li>
 * <li>The axis covers the chosen period, not only the measured days, and it
 *     never starts at zero for body weight.</li>
 * </ul>
 * Tap or drag selects a dot; every dot is a TalkBack item with date and value.
 */
public class BodyChartView extends SelectableChartView {

    /** One measured day. */
    public static final class Dot {
        final long day;
        final float value;
        final String description;

        public Dot(long day, float value, String description) {
            this.day = day;
            this.value = value;
            this.description = description;
        }
    }

    /** One weekly mean; a null value is an empty week that breaks the trend line. */
    public static final class Mean {
        final long centerDay;
        final Float value;

        public Mean(long centerDay, Float value) {
            this.centerDay = centerDay;
            this.value = value;
        }
    }

    public interface Labels {
        String value(float value);

        String day(long day);
    }

    private static final float[] NICE_STEPS = {0.5f, 1, 2, 2.5f, 5, 10};

    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trendPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;

    private List<Dot> dots = new ArrayList<>();
    private List<Mean> means = new ArrayList<>();
    private Labels labels;
    private long fromDay;
    private long toDay;
    private float low;
    private float high;
    private float step = 1;

    public BodyChartView(Context context) {
        this(context, null);
    }

    public BodyChartView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        density = getResources().getDisplayMetrics().density;
        dotPaint.setColor(context.getColor(R.color.volt));
        trendPaint.setColor(context.getColor(R.color.text_secondary));
        trendPaint.setStyle(Paint.Style.STROKE);
        trendPaint.setStrokeWidth(2f * density);
        trendPaint.setStrokeCap(Paint.Cap.ROUND);
        gridPaint.setColor(context.getColor(R.color.outline));
        gridPaint.setStrokeWidth(density);
        markerPaint.setColor(context.getColor(R.color.text_secondary));
        markerPaint.setStrokeWidth(density);
        markerPaint.setPathEffect(new DashPathEffect(new float[]{4 * density, 4 * density}, 0));
        corePaint.setColor(context.getColor(R.color.surface));
        textPaint.setColor(context.getColor(R.color.text_secondary));
        float scaled = getResources().getDisplayMetrics().scaledDensity;
        textPaint.setTextSize(Math.min(12 * scaled, 16 * density));
        textPaint.setTypeface(ResourcesCompat.getFont(context, R.font.geist_regular));
        textPaint.setFontFeatureSettings("tnum");
    }

    /**
     * @param fromDay the first day of the period on the axis
     * @param toDay   the last day of the period (today)
     */
    public void setData(List<Dot> newDots, List<Mean> newMeans, long fromDay, long toDay, Labels newLabels) {
        dots = new ArrayList<>(newDots);
        means = new ArrayList<>(newMeans);
        labels = newLabels;
        this.fromDay = fromDay;
        this.toDay = Math.max(toDay, fromDay + 1);
        selected = dots.size() - 1;
        computeScale();
        dataChanged();
        invalidate();
    }

    private void computeScale() {
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (Dot dot : dots) {
            min = Math.min(min, dot.value);
            max = Math.max(max, dot.value);
        }
        for (Mean mean : means) {
            if (mean.value != null) {
                min = Math.min(min, mean.value);
                max = Math.max(max, mean.value);
            }
        }
        if (min == Float.MAX_VALUE) {
            low = 0;
            high = 1;
            return;
        }
        float range = max - min;
        if (range < 0.5f) {
            min -= 0.5f;
            max += 0.5f;
            range = max - min;
        }
        step = niceStep(range / 3);
        low = (float) Math.floor(min / step) * step;
        high = (float) Math.ceil(max / step) * step;
        if (high <= low) {
            high = low + step;
        }
    }

    private static float niceStep(float rough) {
        float power = (float) Math.pow(10, Math.floor(Math.log10(Math.max(rough, 0.0001f))));
        for (float nice : NICE_STEPS) {
            if (nice * power >= rough) {
                return nice * power;
            }
        }
        return 10 * power;
    }

    private float labelWidth() {
        if (labels == null) {
            return 0;
        }
        float width = 0;
        for (float value = low; value <= high + step / 2; value += step) {
            width = Math.max(width, textPaint.measureText(labels.value(value)));
        }
        return width;
    }

    private float left() {
        return getPaddingLeft() + labelWidth() + 8 * density;
    }

    private float right() {
        return getWidth() - getPaddingRight() - 8 * density;
    }

    private float top() {
        return getPaddingTop() + 8 * density;
    }

    private float bottom() {
        return getHeight() - getPaddingBottom() - textPaint.getTextSize() - 10 * density;
    }

    private float xOf(long day) {
        return left() + (day - fromDay) * (right() - left()) / (float) (toDay - fromDay);
    }

    private float yOf(float value) {
        return bottom() - (value - low) / (high - low) * (bottom() - top());
    }

    @Override
    protected int itemCount() {
        return dots.size();
    }

    @Override
    protected float itemX(int index) {
        return xOf(dots.get(index).day);
    }

    @Override
    protected String describeItem(int index) {
        return dots.get(index).description;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (labels == null) {
            return;
        }
        for (float value = low; value <= high + step / 2; value += step) {
            float y = yOf(value);
            canvas.drawLine(left(), y, right(), y, gridPaint);
            canvas.drawText(labels.value(value), getPaddingLeft(), y + textPaint.getTextSize() / 3, textPaint);
        }
        float textY = getHeight() - getPaddingBottom() - 2 * density;
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(labels.day(fromDay), left(), textY, textPaint);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(labels.day(toDay), right(), textY, textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        // The trend: joined only between neighbouring weeks that both have a mean.
        path.reset();
        boolean open = false;
        for (Mean mean : means) {
            if (mean.value == null) {
                open = false;
                continue;
            }
            float x = xOf(mean.centerDay);
            float y = yOf(mean.value);
            if (open) {
                path.lineTo(x, y);
            } else {
                path.moveTo(x, y);
                canvas.drawCircle(x, y, 1.5f * density, trendPaint);
            }
            open = true;
        }
        canvas.drawPath(path, trendPaint);

        for (Dot dot : dots) {
            canvas.drawCircle(xOf(dot.day), yOf(dot.value), 3.5f * density, dotPaint);
        }
        if (selected >= 0 && selected < dots.size()) {
            Dot dot = dots.get(selected);
            float x = xOf(dot.day);
            float y = yOf(dot.value);
            canvas.drawLine(x, top(), x, bottom(), markerPaint);
            canvas.drawCircle(x, y, 7f * density, dotPaint);
            canvas.drawCircle(x, y, 3.5f * density, corePaint);
        }
    }
}
