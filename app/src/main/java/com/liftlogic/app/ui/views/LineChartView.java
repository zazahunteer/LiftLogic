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
 * A line chart drawn by hand on a Canvas. It shows how one number of one
 * exercise changes over real time: points sit at their true dates, a long
 * pause leaves a gap in the line, and one record is a single point.
 */
public class LineChartView extends SelectableChartView {

    /** One point: the day, the value in the unit on screen, and whether it joins the previous one. */
    public static final class Point {
        final long day;
        final float value;
        final boolean connected;
        final String description;
        final long firstRecord;
        final long lastRecord;

        /**
         * @param day         where the point sits on the time axis
         * @param firstRecord the first real workout day inside this point
         * @param lastRecord  the last real workout day inside this point
         */
        public Point(long day, long firstRecord, long lastRecord, float value, boolean connected,
                     String description) {
            this.day = day;
            this.firstRecord = firstRecord;
            this.lastRecord = lastRecord;
            this.value = value;
            this.connected = connected;
            this.description = description;
        }
    }

    /** Turns an axis value or a day into a short label. */
    public interface Labels {
        String value(float value);

        String day(long day);
    }

    private static final int DOTS_UP_TO = 24;
    private static final float[] NICE_STEPS = {1, 2, 2.5f, 5, 10};

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coreP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;

    private List<Point> points = new ArrayList<>();
    private Labels labels;
    private float low;
    private float high;
    private float step = 1;

    public LineChartView(Context context) {
        this(context, null);
    }

    public LineChartView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        density = getResources().getDisplayMetrics().density;
        int accent = context.getColor(R.color.volt);

        linePaint.setColor(accent);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.25f * density);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        pointPaint.setColor(accent);
        coreP.setColor(context.getColor(R.color.surface));
        gridPaint.setColor(context.getColor(R.color.outline));
        gridPaint.setStrokeWidth(density);
        markerPaint.setColor(context.getColor(R.color.text_secondary));
        markerPaint.setStrokeWidth(density);
        markerPaint.setPathEffect(new DashPathEffect(new float[]{4 * density, 4 * density}, 0));
        textPaint.setColor(context.getColor(R.color.text_secondary));
        float scaled = getResources().getDisplayMetrics().scaledDensity;
        textPaint.setTextSize(Math.min(12 * scaled, 16 * density));
        textPaint.setTypeface(ResourcesCompat.getFont(context, R.font.geist_regular));
        textPaint.setFontFeatureSettings("tnum");
    }

    /** Sets the points, oldest first, and selects the newest one. */
    public void setData(List<Point> newPoints, Labels newLabels) {
        points = new ArrayList<>(newPoints);
        labels = newLabels;
        selected = points.size() - 1;
        computeScale();
        dataChanged();
        invalidate();
    }

    /** An axis in round numbers that shows the real change. It does not have to start at zero. */
    private void computeScale() {
        if (points.isEmpty()) {
            return;
        }
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (Point point : points) {
            min = Math.min(min, point.value);
            max = Math.max(max, point.value);
        }
        float range = max - min;
        if (range < 0.001f) {
            range = Math.max(Math.abs(max) * 0.1f, 1);
            min -= range / 2;
            max += range / 2;
        }
        step = niceStep(range / 2);
        low = (float) Math.floor(min / step) * step;
        high = (float) Math.ceil(max / step) * step;
        if (low < 0 && min >= 0) {
            low = 0;
        }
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

    private float plotLeft() {
        return getPaddingLeft() + labelWidth() + 8 * density;
    }

    private float plotRight() {
        return getWidth() - getPaddingRight() - 8 * density;
    }

    private float plotTop() {
        return getPaddingTop() + 8 * density;
    }

    private float plotBottom() {
        return getHeight() - getPaddingBottom() - textPaint.getTextSize() - 10 * density;
    }

    @Override
    protected int itemCount() {
        return points.size();
    }

    @Override
    protected float itemX(int index) {
        float left = plotLeft();
        float right = plotRight();
        int count = points.size();
        if (count == 1) {
            return (left + right) / 2;
        }
        long first = points.get(0).day;
        long last = points.get(count - 1).day;
        return left + (points.get(index).day - first) * (right - left) / Math.max(1, last - first);
    }

    private float yOf(float value) {
        float top = plotTop();
        float bottom = plotBottom();
        return bottom - (value - low) / (high - low) * (bottom - top);
    }

    @Override
    protected String describeItem(int index) {
        return points.get(index).description;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (points.isEmpty() || labels == null) {
            return;
        }
        float left = plotLeft();
        float right = plotRight();
        float bottom = plotBottom();

        // A sparse grid with the value of each line on the left.
        for (float value = low; value <= high + step / 2; value += step) {
            float y = yOf(value);
            canvas.drawLine(left, y, right, y, gridPaint);
            canvas.drawText(labels.value(value), getPaddingLeft(), y + textPaint.getTextSize() / 3, textPaint);
        }

        // Date labels at both ends, so the real range is always readable.
        float textY = getHeight() - getPaddingBottom() - 2 * density;
        int count = points.size();
        textPaint.setTextAlign(Paint.Align.LEFT);
        String firstLabel = labels.day(points.get(0).firstRecord);
        if (count == 1) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(firstLabel, itemX(0), textY, textPaint);
        } else {
            canvas.drawText(firstLabel, left, textY, textPaint);
            textPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(labels.day(points.get(count - 1).lastRecord), right, textY, textPaint);
        }
        textPaint.setTextAlign(Paint.Align.LEFT);

        // The line. A point that is not connected starts a new piece after a long pause.
        path.reset();
        for (int i = 0; i < count; i++) {
            float x = itemX(i);
            float y = yOf(points.get(i).value);
            if (i == 0 || !points.get(i).connected) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        canvas.drawPath(path, linePaint);

        boolean dots = count <= DOTS_UP_TO;
        for (int i = 0; i < count; i++) {
            boolean alone = !points.get(i).connected && (i == count - 1 || !points.get(i + 1).connected);
            if (dots || alone) {
                canvas.drawCircle(itemX(i), yOf(points.get(i).value), 3.25f * density, pointPaint);
            }
        }

        if (selected >= 0 && selected < count) {
            float x = itemX(selected);
            float y = yOf(points.get(selected).value);
            canvas.drawLine(x, plotTop(), x, bottom, markerPaint);
            canvas.drawCircle(x, y, 6.5f * density, pointPaint);
            canvas.drawCircle(x, y, 3.25f * density, coreP);
        }
    }
}
