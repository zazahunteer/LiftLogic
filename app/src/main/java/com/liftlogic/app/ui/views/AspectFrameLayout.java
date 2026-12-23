package com.liftlogic.app.ui.views;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

/**
 * A frame whose height follows its width and an aspect ratio, up to a maximum height.
 * The media stage uses it so a wide clip and a square GIF share one outer shape and the
 * picture inside is fitted, never cropped.
 */
public class AspectFrameLayout extends FrameLayout {

    private float aspect = 16f / 9f;
    private int maxHeight = Integer.MAX_VALUE;

    public AspectFrameLayout(Context context) {
        this(context, null);
    }

    public AspectFrameLayout(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        // The attribute of the layout does this from Android 12 only.
        setClipToOutline(true);
    }

    /** Width divided by height. */
    public void setAspect(float aspect) {
        if (aspect > 0 && aspect != this.aspect) {
            this.aspect = aspect;
            requestLayout();
        }
    }

    public void setMaxHeight(int pixels) {
        if (pixels != maxHeight) {
            maxHeight = pixels;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = Math.min(Math.round(width / aspect), maxHeight);
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }
}
