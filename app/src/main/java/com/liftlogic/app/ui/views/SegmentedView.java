package com.liftlogic.app.ui.views;

import android.content.Context;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.widget.TextViewCompat;

import com.liftlogic.app.R;

import java.util.ArrayList;
import java.util.List;

/**
 * A row of options with one selected: Strength | Volume | Exercises, or the
 * period. The selected option changes at once and has a filled background and
 * a heavier label, so the state does not depend on color alone.
 */
public class SegmentedView extends LinearLayout {

    public interface Listener {
        void onSegmentSelected(int index);
    }

    private static final float LARGE_TEXT = 1.3f;

    private final List<TextView> options = new ArrayList<>();
    private Listener listener;
    private int selected = -1;

    public SegmentedView(Context context) {
        this(context, null);
    }

    public SegmentedView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        setOrientation(HORIZONTAL);
        setBaselineAligned(false);
        setBackgroundResource(R.drawable.bg_segmented);
        int inset = Math.round(2 * getResources().getDisplayMetrics().density);
        setPadding(inset, inset, inset, inset);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setOptions(List<String> labels) {
        removeAllViews();
        options.clear();
        selected = -1;
        for (int i = 0; i < labels.size(); i++) {
            final int index = i;
            TextView option = new TextView(getContext());
            option.setText(labels.get(i));
            option.setGravity(Gravity.CENTER);
            option.setMaxLines(1);
            float density = getResources().getDisplayMetrics().density;
            int largest = Math.round(getResources().getDimension(R.dimen.text_secondary));
            int smallest = Math.min(largest - 1, Math.round(10 * density));
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(option,
                    smallest, largest, 1, TypedValue.COMPLEX_UNIT_PX);
            int sidePadding = Math.round(2 * density);
            option.setPadding(sidePadding, 0, sidePadding, 0);
            option.setClickable(true);
            option.setFocusable(true);
            option.setOnClickListener(view -> {
                if (index != selected) {
                    select(index);
                    if (listener != null) {
                        listener.onSegmentSelected(index);
                    }
                }
            });
            ViewCompat.setAccessibilityDelegate(option, new AccessibilityDelegateCompat() {
                @Override
                public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setCheckable(true);
                    info.setChecked(index == selected);
                    info.setClassName("android.widget.RadioButton");
                }
            });
            addView(option, segment(false));
            options.add(option);
            style(option, false);
        }
    }

    private LayoutParams segment(boolean stacked) {
        return new LayoutParams(stacked ? LayoutParams.MATCH_PARENT : 0,
                getResources().getDimensionPixelSize(R.dimen.touch_target), stacked ? 0 : 1);
    }

    /** With large text the options go one under the other, instead of shrinking the words again. */
    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        float longest = 0;
        Paint paint = new Paint();
        paint.setTypeface(ResourcesCompat.getFont(getContext(), R.font.geist_semibold));
        paint.setTextSize(getResources().getDimension(R.dimen.text_secondary));
        for (TextView option : options) {
            float words = paint.measureText(option.getText().toString());
            longest = Math.max(longest, words + option.getPaddingLeft() + option.getPaddingRight());
        }
        int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        boolean stacked = getResources().getConfiguration().fontScale > LARGE_TEXT
                && longest * options.size() > width;
        if (stacked != (getOrientation() == VERTICAL)) {
            setOrientation(stacked ? VERTICAL : HORIZONTAL);
            for (TextView option : options) {
                option.setLayoutParams(segment(stacked));
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    /**
     * A secondary selector (for example the period under the category): no
     * track behind the options, only the selected pill. The touch targets and
     * the selected state stay the same.
     */
    public void setQuiet(boolean quiet) {
        setBackground(quiet ? null : getContext().getDrawable(R.drawable.bg_segmented));
        int inset = quiet ? 0 : Math.round(2 * getResources().getDisplayMetrics().density);
        setPadding(inset, inset, inset, inset);
    }

    public void select(int index) {
        selected = index;
        for (int i = 0; i < options.size(); i++) {
            style(options.get(i), i == index);
        }
    }

    private void style(TextView option, boolean isSelected) {
        option.setBackgroundResource(isSelected ? R.drawable.bg_segment_selected : 0);
        option.setTextColor(getContext().getColor(isSelected ? R.color.text : R.color.text_secondary));
        option.setTypeface(ResourcesCompat.getFont(getContext(),
                isSelected ? R.font.geist_semibold : R.font.geist_regular));
    }
}
