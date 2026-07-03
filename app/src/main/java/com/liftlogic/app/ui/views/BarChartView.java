package com.liftlogic.app.ui.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;

import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.ui.Motion;

import java.util.ArrayList;
import java.util.List;

/**
 * Weekly or monthly bars. They always start at zero. The selected bar uses the
 * accent, and a period that is still running has an outline instead of a fill,
 * so it is not read as a finished, lower week.
 */
public class BarChartView extends SelectableChartView {

    /** One bar: its value in the unit on screen, a short axis label and the text for TalkBack. */
    public static final class Bar {
        final float value;
        final String label;
        final boolean toDate;
        final String description;

        public Bar(float value, String label, boolean toDate, String description) {
            this.value = value;
            this.label = label;
            this.toDate = toDate;
            this.description = description;
        }
    }

    /** Turns an axis value into a short label. */
    public interface ValueLabel {
        String of(float value);
    }

    private static final int MAX_AXIS_LABELS = 5;
    private static final long GROW_MILLIS = 180;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private final int colorBar;
    private final int colorSelected;

    private List<Bar> bars = new ArrayList<>();
    private float[] shown = new float[0];
    private ValueLabel valueLabel;
    private float top = 1;
    private ValueAnimator growth;

    public BarChartView(Context context) {
        this(context, null);
    }

    public BarChartView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        density = getResources().getDisplayMetrics().density;
        colorBar = context.getColor(R.color.chart_bar);
        colorSelected = context.getColor(R.color.volt);
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeWidth(1.5f * density);
        gridPaint.setColor(context.getColor(R.color.outline));
        gridPaint.setStrokeWidth(density);
        textPaint.setColor(context.getColor(R.color.text_secondary));
        float scaled = getResources().getDisplayMetrics().scaledDensity;
        textPaint.setTextSize(Math.min(12 * scaled, 16 * density));
        textPaint.setTypeface(ResourcesCompat.getFont(context, R.font.geist_regular));
        textPaint.setFontFeatureSettings("tnum");
    }

    /**
     * Sets the bars. With the same number of bars and the same unit they move
     * to their new height, otherwise they appear at once.
     */
    public void setData(List<Bar> newBars, ValueLabel label, int selectedIndex, boolean sameUnit) {
        boolean animate = sameUnit && newBars.size() == bars.size() && !bars.isEmpty()
                && Motion.enabled();
        final float[] from = shown;
        bars = new ArrayList<>(newBars);
        valueLabel = label;
        selected = selectedIndex;
        float max = 0;
        for (Bar bar : bars) {
            max = Math.max(max, bar.value);
        }
        top = niceCeiling(max);
        final float[] to = new float[bars.size()];
        for (int i = 0; i < to.length; i++) {
            to[i] = bars.get(i).value;
        }
        if (growth != null) {
            growth.cancel();
        }
        if (animate) {
            shown = from.clone();
            growth = ValueAnimator.ofFloat(0, 1);
            growth.setDuration(GROW_MILLIS);
            growth.addUpdateListener(animation -> {
                float share = (float) animation.getAnimatedValue();
                for (int i = 0; i < to.length; i++) {
                    shown[i] = from[i] + (to[i] - from[i]) * share;
                }
                invalidate();
            });
            growth.start();
        } else {
            shown = to;
        }
        dataChanged();
        invalidate();
    }

    private static float niceCeiling(float max) {
        if (max <= 0) {
            return 1;
        }
        double power = Math.pow(10, Math.floor(Math.log10(max)));
        for (double nice : new double[]{1, 2, 2.5, 5, 10}) {
            if (nice * power >= max) {
                return (float) (nice * power);
            }
        }
        return (float) (10 * power);
    }

    private float plotLeft() {
        float width = valueLabel == null ? 0 : textPaint.measureText(valueLabel.of(top));
        return getPaddingLeft() + width + 8 * density;
    }

    private float plotBottom() {
        return getHeight() - getPaddingBottom() - textPaint.getTextSize() - 10 * density;
    }

    private float slot() {
        return (getWidth() - getPaddingRight() - plotLeft()) / Math.max(1, bars.size());
    }

    @Override
    protected int itemCount() {
        return bars.size();
    }

    @Override
    protected float itemX(int index) {
        return plotLeft() + slot() * (index + 0.5f);
    }

    @Override
    protected String describeItem(int index) {
        return bars.get(index).description;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bars.isEmpty() || valueLabel == null) {
            return;
        }
        float left = plotLeft();
        float right = getWidth() - getPaddingRight();
        float bottom = plotBottom();
        float chartTop = getPaddingTop() + 8 * density;

        for (int i = 0; i <= 2; i++) {
            float value = top * i / 2;
            float y = bottom - (bottom - chartTop) * i / 2;
            canvas.drawLine(left, y, right, y, gridPaint);
            canvas.drawText(valueLabel.of(value), getPaddingLeft(), y + textPaint.getTextSize() / 3, textPaint);
        }

        float slot = slot();
        float width = Math.min(slot * 0.62f, 28 * density);
        int labelEvery = Math.max(1, (int) Math.ceil(bars.size() / (float) MAX_AXIS_LABELS));
        textPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            float center = itemX(i);
            float height = (bottom - chartTop) * (i < shown.length ? shown[i] : bar.value) / top;
            boolean isSelected = i == selected;
            int color = isSelected ? colorSelected : colorBar;
            if (bar.value > 0) {
                rect.set(center - width / 2, bottom - Math.max(height, 2 * density), center + width / 2, bottom);
                float corner = Math.min(4 * density, width / 2);
                if (bar.toDate) {
                    outlinePaint.setColor(isSelected ? colorSelected : colorBar);
                    rect.inset(outlinePaint.getStrokeWidth() / 2, outlinePaint.getStrokeWidth() / 2);
                    canvas.drawRoundRect(rect, corner, corner, outlinePaint);
                } else {
                    barPaint.setColor(color);
                    canvas.drawRoundRect(rect, corner, corner, barPaint);
                }
            } else {
                // A confirmed zero: a short tick on the baseline.
                barPaint.setColor(color);
                rect.set(center - width / 2, bottom - 1.5f * density, center + width / 2, bottom);
                canvas.drawRect(rect, barPaint);
            }
            boolean lastBar = i == bars.size() - 1;
            if ((bars.size() - 1 - i) % labelEvery == 0 || isSelected && labelEvery == 1 || lastBar) {
                float half = textPaint.measureText(bar.label) / 2;
                float labelX = Math.max(left + half, Math.min(right - half, center));
                canvas.drawText(bar.label, labelX, getHeight() - getPaddingBottom() - 2 * density, textPaint);
            }
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
    }
}
