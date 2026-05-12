package com.liftlogic.app.ui.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.widget.TextViewCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.ui.Motion;

import java.util.ArrayList;
import java.util.List;

/**
 * The bottom navigation: one floating translucent bar with five labeled tabs.
 * The selected tab has a soft background that slides to its place and a
 * heavier label, so it is clear without color too.
 *
 * On Android 12+ the content behind the bar is blurred. When the device or its
 * settings limit effects, the bar draws an opaque surface with the same size
 * and contrast.
 */
public class GlassTabBar extends LinearLayout {

    public interface Listener {
        void onTabSelected(int id);
    }

    private static final long SLIDE_MILLIS = 180;

    private static final class Tab {
        int id;
        View view;
        ImageView icon;
        TextView label;
    }

    private final List<Tab> tabs = new ArrayList<>();
    private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final RectF pill = new RectF();
    private final Path clip = new Path();
    private final int[] ownLocation = new int[2];
    private final int[] sourceLocation = new int[2];
    private final float radius;
    private final float pillRadius;
    private final float pillInset;
    private final int colorSelected;
    private final int colorNormal;
    private final int colorGlass;
    private final int colorOpaque;

    private final ViewTreeObserver.OnScrollChangedListener onContentMoved = this::invalidate;
    private final ViewTreeObserver.OnGlobalLayoutListener onContentLaidOut = this::invalidate;

    private Listener listener;
    private View backdrop;
    private Object backdropNode;
    private boolean blurAllowed;
    private int selectedId = View.NO_ID;
    private float pillLeft = -1;
    private float pillRight = -1;
    private ValueAnimator slide;

    public GlassTabBar(Context context) {
        this(context, null);
    }

    public GlassTabBar(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        setOrientation(HORIZONTAL);
        setWillNotDraw(false);
        radius = getResources().getDimension(R.dimen.tab_bar_radius);
        pillRadius = getResources().getDimension(R.dimen.tab_pill_radius);
        pillInset = getResources().getDimension(R.dimen.tab_pill_inset);
        colorSelected = context.getColor(R.color.text);
        colorNormal = context.getColor(R.color.text_secondary);
        colorGlass = context.getColor(R.color.glass);
        colorOpaque = context.getColor(R.color.glass_opaque);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(getResources().getDisplayMetrics().density);
        strokePaint.setColor(context.getColor(R.color.glass_stroke));
        pillPaint.setColor(context.getColor(R.color.tab_selected));
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** The view that scrolls behind the bar. It is what the blur shows. */
    public void setBackdrop(View view) {
        backdrop = view;
        invalidate();
    }

    public void addTab(int id, int iconResource, int labelResource) {
        Context context = getContext();
        Tab tab = new Tab();
        tab.id = id;

        LinearLayout item = new LinearLayout(context);
        item.setId(id);
        item.setOrientation(VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setClickable(true);
        item.setFocusable(true);
        item.setMinimumHeight(getResources().getDimensionPixelSize(R.dimen.touch_target));
        TypedValue ripple = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        item.setBackgroundResource(ripple.resourceId);

        tab.icon = new ImageView(context);
        tab.icon.setImageResource(iconResource);
        tab.icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int iconSize = getResources().getDimensionPixelSize(R.dimen.icon_size);
        item.addView(tab.icon, new LayoutParams(iconSize, iconSize));

        tab.label = new TextView(context);
        tab.label.setText(labelResource);
        tab.label.setGravity(Gravity.CENTER);
        tab.label.setMaxLines(1);
        tab.label.setIncludeFontPadding(false);
        // Five labels must fit at any system text size, so the label shrinks before it is cut.
        float density = getResources().getDisplayMetrics().density;
        float largest = Math.min(getResources().getDimension(R.dimen.text_nav), 14 * density);
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(tab.label,
                Math.round(9 * density), Math.max(Math.round(9 * density) + 1, Math.round(largest)),
                1, TypedValue.COMPLEX_UNIT_PX);
        LayoutParams labelParams = new LayoutParams(LayoutParams.MATCH_PARENT, Math.round(17 * density));
        labelParams.topMargin = Math.round(3 * density);
        item.addView(tab.label, labelParams);

        tab.view = item;
        item.setOnClickListener(view -> select(id, true));
        ViewCompat.setAccessibilityDelegate(item, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setRoleDescription(context.getString(R.string.nav_role_tab));
                info.setSelected(id == selectedId);
                info.setCollectionItemInfo(AccessibilityNodeInfoCompat.CollectionItemInfoCompat.obtain(
                        0, 1, indexOf(id), 1, false, id == selectedId));
            }
        });
        addView(item, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        tabs.add(tab);
        style(tab, false);
    }

    private int indexOf(int id) {
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).id == id) {
                return i;
            }
        }
        return -1;
    }

    /** A tap on the open tab does nothing. Fast taps settle on the last one. */
    public void select(int id, boolean notify) {
        if (id == selectedId) {
            return;
        }
        selectedId = id;
        for (Tab tab : tabs) {
            style(tab, tab.id == id);
        }
        movePill(Motion.enabled() && notify && isLaidOut());
        if (notify && listener != null) {
            listener.onTabSelected(id);
        }
    }

    private void style(Tab tab, boolean selected) {
        int color = selected ? colorSelected : colorNormal;
        tab.icon.setColorFilter(selected ? getContext().getColor(R.color.volt) : color);
        tab.label.setTextColor(color);
        tab.label.setTypeface(ResourcesCompat.getFont(getContext(),
                selected ? R.font.geist_semibold : R.font.geist_medium));
        tab.view.setSelected(selected);
    }

    private void movePill(boolean animated) {
        int index = indexOf(selectedId);
        if (index < 0 || getWidth() == 0) {
            return;
        }
        View target = tabs.get(index).view;
        final float endLeft = target.getLeft() + pillInset;
        final float endRight = target.getRight() - pillInset;
        if (slide != null) {
            slide.cancel();
        }
        if (!animated || pillLeft < 0) {
            pillLeft = endLeft;
            pillRight = endRight;
            invalidate();
            return;
        }
        final float startLeft = pillLeft;
        final float startRight = pillRight;
        slide = ValueAnimator.ofFloat(0, 1);
        slide.setDuration(SLIDE_MILLIS);
        slide.setInterpolator(new DecelerateInterpolator());
        slide.addUpdateListener(animation -> {
            float share = (float) animation.getAnimatedValue();
            pillLeft = startLeft + (endLeft - startLeft) * share;
            pillRight = startRight + (endRight - startRight) * share;
            invalidate();
        });
        slide.start();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (changed) {
            bounds.set(0, 0, getWidth(), getHeight());
            clip.reset();
            clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
            pillLeft = -1;
        }
        if (pillLeft < 0) {
            movePill(false);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        blurAllowed = effectsAllowed();
        getViewTreeObserver().addOnScrollChangedListener(onContentMoved);
        getViewTreeObserver().addOnGlobalLayoutListener(onContentLaidOut);
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnScrollChangedListener(onContentMoved);
        getViewTreeObserver().removeOnGlobalLayoutListener(onContentLaidOut);
        if (slide != null) {
            slide.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) {
            blurAllowed = effectsAllowed();
            invalidate();
        }
    }

    /** No blur on old Android, in battery saver, with high-contrast text or with blurs turned off. */
    private boolean effectsAllowed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return false;
        }
        Context context = getContext();
        PowerManager power = context.getSystemService(PowerManager.class);
        if (power != null && power.isPowerSaveMode()) {
            return false;
        }
        try {
            return Settings.Global.getInt(context.getContentResolver(), "disable_window_blurs", 0) == 0
                    && Settings.Secure.getInt(context.getContentResolver(), "high_text_contrast_enabled", 0) == 0;
        } catch (RuntimeException unreadable) {
            return false;
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        canvas.save();
        canvas.clipPath(clip);
        boolean blurred = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurAllowed
                && backdrop != null && canvas.isHardwareAccelerated() && drawBlur(canvas);
        surfacePaint.setColor(blurred ? colorGlass : colorOpaque);
        canvas.drawRect(bounds, surfacePaint);
        canvas.restore();

        float half = strokePaint.getStrokeWidth() / 2;
        canvas.drawRoundRect(half, half, getWidth() - half, getHeight() - half, radius, radius, strokePaint);
        if (pillLeft >= 0) {
            pill.set(pillLeft, pillInset, pillRight, getHeight() - pillInset);
            canvas.drawRoundRect(pill, pillRadius, pillRadius, pillPaint);
        }
        super.dispatchDraw(canvas);
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private boolean drawBlur(Canvas canvas) {
        if (getWidth() == 0 || getHeight() == 0) {
            return false;
        }
        RenderNode node = (RenderNode) backdropNode;
        if (node == null) {
            node = new RenderNode("tabBarBackdrop");
            float blur = getResources().getDimension(R.dimen.tab_blur_radius);
            node.setRenderEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP));
            backdropNode = node;
        }
        node.setPosition(0, 0, getWidth(), getHeight());
        RecordingCanvas recording = node.beginRecording();
        recording.drawColor(getContext().getColor(R.color.bg));
        getLocationInWindow(ownLocation);
        backdrop.getLocationInWindow(sourceLocation);
        recording.translate(sourceLocation[0] - ownLocation[0], sourceLocation[1] - ownLocation[1]);
        backdrop.draw(recording);
        node.endRecording();
        canvas.drawRenderNode(node);
        return true;
    }
}
