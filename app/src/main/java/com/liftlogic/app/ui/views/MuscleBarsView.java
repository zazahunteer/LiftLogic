package com.liftlogic.app.ui.views;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.liftlogic.app.R;
import com.liftlogic.app.ui.Formats;

import java.util.ArrayList;
import java.util.List;

/**
 * A custom view with one horizontal bar per muscle. The filled bar is the
 * number of sets done, the outlined box behind it is the weekly target range.
 * The color of the bar tells the status: below the range, inside it, or above it.
 */
public class MuscleBarsView extends View {

    /** The numbers of one bar. */
    public static class Bar {
        final String label;
        final float value;
        final int min;
        final int max;

        public Bar(String label, float value, int min, int max) {
            this.label = label;
            this.value = value;
            this.min = min;
            this.max = max;
        }
    }

    private static final int ROW_HEIGHT_DP = 48;
    private static final int LABEL_WIDTH_DP = 96;
    private static final int LABEL_GAP_DP = 12;
    private static final int VALUE_WIDTH_DP = 44;
    private static final int BAR_HEIGHT_DP = 12;
    /** The scale ends a little after the biggest number, so no bar touches the edge. */
    private static final float SCALE_HEADROOM = 1.1f;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rangePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private final int colorBelow;
    private final int colorInRange;
    private final int colorAbove;
    private final int colorMuted;
    private final int colorText;

    private List<Bar> bars = new ArrayList<>();

    public MuscleBarsView(Context context) {
        this(context, null);
    }

    public MuscleBarsView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        density = getResources().getDisplayMetrics().density;
        colorBelow = context.getColor(R.color.warning);
        colorInRange = context.getColor(R.color.success);
        colorAbove = context.getColor(R.color.danger);
        colorMuted = context.getColor(R.color.text_muted);
        colorText = context.getColor(R.color.text);

        Typeface medium = ResourcesCompat.getFont(context, R.font.geist_medium);
        Typeface semibold = ResourcesCompat.getFont(context, R.font.geist_semibold);

        trackPaint.setColor(context.getColor(R.color.surface_higher));
        rangePaint.setStyle(Paint.Style.STROKE);
        rangePaint.setStrokeWidth(1.5f * density);
        rangePaint.setColor(context.getColor(R.color.text_secondary));
        labelPaint.setColor(context.getColor(R.color.text_secondary));
        labelPaint.setTextSize(14 * getResources().getDisplayMetrics().scaledDensity);
        labelPaint.setTypeface(medium);
        valuePaint.setTextSize(14 * getResources().getDisplayMetrics().scaledDensity);
        valuePaint.setTypeface(semibold);
        valuePaint.setTextAlign(Paint.Align.RIGHT);
    }

    /** Sets the bars. The height of the view depends on their number, so it is measured again. */
    public void setBars(List<Bar> newBars) {
        bars = new ArrayList<>(newBars);
        rowsHelper.invalidateRoot();
        requestLayout();
        invalidate();
    }

    /** Called with the row the user tapped. */
    public interface RowListener {
        void onRowClicked(int index);
    }

    private RowListener rowListener;
    private float downY;
    private final RowsHelper rowsHelper = new RowsHelper(this);

    {
        ViewCompat.setAccessibilityDelegate(this, rowsHelper);
    }

    @Override
    protected boolean dispatchHoverEvent(MotionEvent event) {
        return rowsHelper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    private float rowHeight() {
        return ROW_HEIGHT_DP * density * Math.max(1f, getResources().getConfiguration().fontScale);
    }

    /** Each muscle is a separate item for TalkBack, with its value and target range. */
    private final class RowsHelper extends ExploreByTouchHelper {
        RowsHelper(View host) {
            super(host);
        }

        @Override
        protected int getVirtualViewAt(float x, float y) {
            int index = (int) ((y - getPaddingTop()) / rowHeight());
            return index >= 0 && index < bars.size() ? index : INVALID_ID;
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < bars.size(); i++) {
                ids.add(i);
            }
        }

        @Override
        protected void onPopulateNodeForVirtualView(int id,
                AccessibilityNodeInfoCompat node) {
            if (id >= bars.size()) {
                node.setContentDescription("");
                node.setBoundsInParent(new Rect(0, 0, 1, 1));
                return;
            }
            Bar bar = bars.get(id);
            String text = bar.label + ", " + Formats.weight(Math.round(bar.value * 10) / 10.0);
            if (bar.max > bar.min) {
                text += ", " + getContext().getString(R.string.rd_target_range, bar.min, bar.max);
            }
            node.setContentDescription(text);
            int top = Math.round(getPaddingTop() + id * rowHeight());
            node.setBoundsInParent(new Rect(0, top, Math.max(1, getWidth()), Math.round(top + rowHeight())));
            if (rowListener != null) {
                node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            }
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, Bundle arguments) {
            if (action == AccessibilityNodeInfoCompat.ACTION_CLICK
                    && rowListener != null && id < bars.size()) {
                rowListener.onRowClicked(id);
                return true;
            }
            return false;
        }
    }

    /**
     * Makes each row tappable. A measured value is then drawn in one neutral
     * accent: the target range is shown next to it, without a red or green verdict.
     */
    public void setRowListener(RowListener listener) {
        rowListener = listener;
        setClickable(listener != null);
    }

    /** TalkBack clicks a row through the virtual rows above, so a click of the whole view means nothing. */
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (rowListener != null && event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downY = event.getY();
        }
        if (rowListener != null && event.getActionMasked() == MotionEvent.ACTION_UP
                && Math.abs(event.getY() - downY) < 12 * density) {
            float rowHeight = ROW_HEIGHT_DP * density * Math.max(1f, getResources().getConfiguration().fontScale);
            int index = (int) ((event.getY() - getPaddingTop()) / rowHeight);
            if (index >= 0 && index < bars.size()) {
                rowListener.onRowClicked(index);
            }
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int wantedHeight = (int) (bars.size() * ROW_HEIGHT_DP * density * Math.max(1f,
                getResources().getConfiguration().fontScale)) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec),
                resolveSize(wantedHeight, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bars.isEmpty()) {
            return;
        }
        float scaleMax = 1;
        for (Bar bar : bars) {
            scaleMax = Math.max(scaleMax, Math.max(bar.value, bar.max));
        }
        scaleMax *= SCALE_HEADROOM;

        float rowHeight = ROW_HEIGHT_DP * density * Math.max(1f, getResources().getConfiguration().fontScale);
        boolean stacked = getResources().getConfiguration().fontScale > 1.3f;
        boolean mirrored = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        labelPaint.setTextAlign(mirrored ? Paint.Align.RIGHT : Paint.Align.LEFT);
        valuePaint.setTextAlign(mirrored ? Paint.Align.LEFT : Paint.Align.RIGHT);
        float labelX = mirrored ? getWidth() - getPaddingRight() : getPaddingLeft();
        float valueX = mirrored ? getPaddingLeft() : getWidth() - getPaddingRight();
        float left = getPaddingLeft() + (stacked ? 0 : labelWidth());
        float right = getWidth() - getPaddingRight() - (stacked ? 0 : VALUE_WIDTH_DP * density);

        for (int i = 0; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            float centerY = getPaddingTop() + i * rowHeight + rowHeight * (stacked ? .75f : .5f);
            float textY = stacked ? getPaddingTop() + i * rowHeight + labelPaint.getTextSize() + 4 * density
                    : centerY - (labelPaint.descent() + labelPaint.ascent()) / 2;
            canvas.drawText(bar.label, labelX, textY, labelPaint);
            valuePaint.setColor(bar.value > 0 ? colorText : colorMuted);
            canvas.drawText(Formats.weight(Math.round(bar.value * 10) / 10.0), valueX, textY, valuePaint);

            // In Hebrew the bars grow from the right.
            canvas.save();
            if (mirrored) {
                canvas.scale(-1, 1, getWidth() / 2f, 0);
            }
            drawBar(canvas, bar, left, right, centerY, scaleMax);
            canvas.restore();
        }
    }

    private void drawBar(Canvas canvas, Bar bar, float left, float right, float centerY, float scaleMax) {
        float barHeight = BAR_HEIGHT_DP * density;
        float radius = barHeight / 2;
        float width = right - left;

        // The empty track.
        rect.set(left, centerY - radius, right, centerY + radius);
        canvas.drawRoundRect(rect, radius, radius, trackPaint);

        // The sets done, in the color of the status.
        if (bar.value > 0) {
            barPaint.setColor(statusColor(bar));
            float end = Math.max(left + barHeight, left + width * bar.value / scaleMax);
            rect.set(left, centerY - radius, end, centerY + radius);
            canvas.drawRoundRect(rect, radius, radius, barPaint);
        }

        // The target range as an outlined box, visible over any value.
        if (bar.max > bar.min) {
            float inset = rangePaint.getStrokeWidth() / 2;
            rangePaint.setColor(rowListener != null ? colorText : colorMuted);
            rect.set(left + width * bar.min / scaleMax, centerY - radius - inset,
                    left + width * bar.max / scaleMax, centerY + radius + inset);
            canvas.drawRoundRect(rect, radius, radius, rangePaint);
        }
    }

    private int statusColor(Bar bar) {
        if (rowListener != null) {
            return colorMuted;
        }
        if (bar.max <= bar.min) {
            return colorInRange;
        }
        return bar.value < bar.min ? colorBelow : bar.value > bar.max ? colorAbove : colorInRange;
    }

    /** The names of the muscles are longer in some languages. */
    private float labelWidth() {
        float widest = 0;
        for (Bar bar : bars) {
            widest = Math.max(widest, labelPaint.measureText(bar.label));
        }
        return Math.max(LABEL_WIDTH_DP * density, widest + LABEL_GAP_DP * density);
    }
}
