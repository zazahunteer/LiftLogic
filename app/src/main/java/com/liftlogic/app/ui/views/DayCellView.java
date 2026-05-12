package com.liftlogic.app.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import com.liftlogic.app.R;

/**
 * One day of the week strip and of the calendar. The states differ by shape,
 * not only by color: today has a ring, the selected day is filled, a finished
 * workout is a solid dot and a scheduled day is a short dash.
 */
public class DayCellView extends View {

    private final Paint numberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint weekdayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final RectF dash = new RectF();
    private final float density;

    private String weekday;
    private String number = "";
    private boolean today;
    private boolean chosen;
    private boolean completed;
    private boolean scheduled;
    private boolean quiet;

    public DayCellView(Context context) {
        this(context, null);
    }

    public DayCellView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        density = getResources().getDisplayMetrics().density;
        float scaled = getResources().getDisplayMetrics().scaledDensity;
        numberPaint.setTextAlign(Paint.Align.CENTER);
        numberPaint.setTextSize(Math.min(15 * scaled, 20 * density));
        numberPaint.setTypeface(ResourcesCompat.getFont(context, R.font.geist_medium));
        numberPaint.setFontFeatureSettings("tnum");
        weekdayPaint.setTextAlign(Paint.Align.CENTER);
        weekdayPaint.setTextSize(Math.min(12 * scaled, 15 * density));
        weekdayPaint.setTypeface(ResourcesCompat.getFont(context, R.font.geist_regular));
        weekdayPaint.setColor(context.getColor(R.color.text_secondary));
        fillPaint.setColor(context.getColor(R.color.volt));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(1.5f * density);
        ringPaint.setColor(context.getColor(R.color.text));
        markerPaint.setStrokeWidth(1.5f * density);
        setClickable(true);
        setFocusable(true);
    }

    /**
     * @param weekday a short day name above the number, or null in the month grid
     * @param quiet   true for a day outside the shown month
     */
    public void bind(@Nullable String weekday, String number, boolean today, boolean chosen,
                     boolean completed, boolean scheduled, boolean quiet) {
        this.weekday = weekday;
        this.number = number;
        this.today = today;
        this.chosen = chosen;
        this.completed = completed;
        this.scheduled = scheduled;
        this.quiet = quiet;
        setSelected(chosen);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int wanted = Math.round((weekday == null ? 48 : 68) * density);
        setMeasuredDimension(getDefaultSize(Math.round(40 * density), widthSpec), resolveSize(wanted, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float centerX = getWidth() / 2f;
        float top = 0;
        if (weekday != null) {
            canvas.drawText(weekday, centerX, 14 * density, weekdayPaint);
            top = 20 * density;
        }
        float size = Math.min(40 * density, Math.min(getWidth() - 2 * density, getHeight() - top));
        box.set(centerX - size / 2, top, centerX + size / 2, top + size);
        float corner = 12 * density;
        if (chosen) {
            canvas.drawRoundRect(box, corner, corner, fillPaint);
        } else if (today) {
            box.inset(ringPaint.getStrokeWidth() / 2, ringPaint.getStrokeWidth() / 2);
            canvas.drawRoundRect(box, corner, corner, ringPaint);
        }

        int foreground = getContext().getColor(chosen ? R.color.on_volt
                : quiet ? R.color.text_muted : R.color.text);
        numberPaint.setColor(foreground);
        float centerY = top + size / 2;
        float textY = centerY - (numberPaint.descent() + numberPaint.ascent()) / 2
                - ((completed || scheduled) ? 3 * density : 0);
        canvas.drawText(number, centerX, textY, numberPaint);

        if (completed || scheduled) {
            // Two shapes, not only two colours: a filled dot is a finished workout, a short dash a planned day.
            float markerY = top + size - 8 * density;
            markerPaint.setStyle(Paint.Style.FILL);
            markerPaint.setColor(chosen ? foreground : getContext().getColor(
                    completed ? R.color.volt : R.color.text_secondary));
            if (completed) {
                canvas.drawCircle(centerX, markerY, 3f * density, markerPaint);
            } else {
                float half = 6 * density;
                float thick = 1.5f * density;
                dash.set(centerX - half, markerY - thick, centerX + half, markerY + thick);
                canvas.drawRoundRect(dash, thick, thick, markerPaint);
            }
        }
    }
}
