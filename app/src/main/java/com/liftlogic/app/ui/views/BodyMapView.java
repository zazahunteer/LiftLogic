package com.liftlogic.app.ui.views;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.graphics.PathParser;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.MuscleMap;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.MuscleRegion;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The body from the front and from the back. Every muscle has the colour of its group. The front is always on the
 * left, in Hebrew too, like in the charts. TalkBack hears one item for every group and not the picture.
 */
public class BodyMapView extends View {
    /** Called with the muscle the user tapped. */
    public interface MuscleListener {
        void onMuscle(MuscleGroup muscle);
    }

    private static final int HEIGHT_DP = 290;
    private static final int HEIGHT_LARGE_FONT_DP = 230;
    private static final float LARGE_FONT = 1.3f;
    /** Between the two figures, in the units of the shapes. */
    private static final float GAP = 24;
    private static final float WIDTH = 4 * BodyShapes.HALF_WIDTH + GAP;
    /** A forearm is 14dp wide. With this much beside it a finger has 48dp. */
    private static final int REACH_DP = 17;
    private static final int MOVED_DP = 12;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final Path body = path(BodyShapes.BODY);
    private final Path shin = path(BodyShapes.SHIN);
    private final Map<MuscleRegion, Path> front = paths(BodyShapes.FRONT);
    private final Map<MuscleRegion, Path> back = paths(BodyShapes.BACK);
    private final BodyTouch touch = new BodyTouch();
    private final Map<MuscleGroup, Integer> colors = new EnumMap<>(MuscleGroup.class);
    private final int colorBody;
    private final int colorNone;

    /** What TalkBack says for a group, in the order of the bars. */
    private Map<MuscleGroup, String> spoken = new LinkedHashMap<>();
    private List<MuscleGroup> order = new ArrayList<>();
    private MuscleListener listener;
    private float downX;
    private float downY;
    private final GroupsHelper helper = new GroupsHelper(this);

    public BodyMapView(Context context) {
        this(context, null);
    }

    public BodyMapView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        density = getResources().getDisplayMetrics().density;
        colorBody = context.getColor(R.color.body);
        colorNone = context.getColor(R.color.body_none);
        ViewCompat.setAccessibilityDelegate(this, helper);
    }

    public static int color(MuscleMap.Level level) {
        switch (level) {
            case LITTLE:
                return R.color.body_little;
            case BELOW:
                return R.color.body_below;
            case ENOUGH:
                return R.color.body_enough;
            case MUCH:
                return R.color.body_much;
            default:
                return R.color.body_none;
        }
    }

    /** @param spoken the words for every group, in the order TalkBack goes through them */
    public void show(Map<MuscleGroup, MuscleMap.Level> levels, Map<MuscleGroup, String> spoken) {
        for (Map.Entry<MuscleGroup, MuscleMap.Level> level : levels.entrySet()) {
            colors.put(level.getKey(), getContext().getColor(color(level.getValue())));
        }
        this.spoken = new LinkedHashMap<>(spoken);
        order = new ArrayList<>(spoken.keySet());
        helper.invalidateRoot();
        invalidate();
    }

    public void setMuscleListener(MuscleListener listener) {
        this.listener = listener;
        setClickable(listener != null);
    }

    private static Path path(String... shapes) {
        Path path = new Path();
        for (String shape : shapes) {
            path.addPath(PathParser.createPathFromPathData(shape));
        }
        return path;
    }

    private static Map<MuscleRegion, Path> paths(Map<MuscleRegion, String[]> shapes) {
        Map<MuscleRegion, Path> result = new EnumMap<>(MuscleRegion.class);
        for (Map.Entry<MuscleRegion, String[]> shape : shapes.entrySet()) {
            result.put(shape.getKey(), path(shape.getValue()));
        }
        return result;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec);
        boolean large = getResources().getConfiguration().fontScale > LARGE_FONT;
        float wanted = (large ? HEIGHT_LARGE_FONT_DP : HEIGHT_DP) * density;
        float fits = (width - getPaddingLeft() - getPaddingRight()) * BodyShapes.HEIGHT / WIDTH;
        int height = Math.round(Math.min(wanted, fits)) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    /** Pixels for one unit of the shapes. */
    private float scale() {
        return (getHeight() - getPaddingTop() - getPaddingBottom()) / BodyShapes.HEIGHT;
    }

    /** The middle line of a figure in pixels. */
    private float middle(boolean isFront) {
        float side = (BodyShapes.HALF_WIDTH + GAP / 2) * scale();
        return getWidth() / 2f + (isFront ? -side : side);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        drawFigure(canvas, true);
        drawFigure(canvas, false);
    }

    private void drawFigure(Canvas canvas, boolean isFront) {
        for (int side = -1; side <= 1; side += 2) {
            canvas.save();
            canvas.translate(middle(isFront), getPaddingTop());
            canvas.scale(side * scale(), scale());
            paint.setColor(colorBody);
            canvas.drawPath(body, paint);
            if (isFront) {
                paint.setColor(colorNone);
                canvas.drawPath(shin, paint);
            }
            Map<MuscleRegion, Path> shapes = isFront ? front : back;
            for (MuscleRegion region : BodyTouch.REGIONS) {
                Path shape = shapes.get(region);
                if (shape != null) {
                    Integer color = region.getGroup() == null ? null : colors.get(region.getGroup());
                    paint.setColor(color == null ? colorNone : color);
                    canvas.drawPath(shape, paint);
                }
            }
            canvas.restore();
        }
    }

    @Nullable
    private MuscleGroup groupAt(float x, float y) {
        if (scale() <= 0) {
            return null;
        }
        boolean isFront = x < getWidth() / 2f;
        MuscleRegion region = touch.at(isFront, Math.abs(x - middle(isFront)) / scale(),
                (y - getPaddingTop()) / scale(), REACH_DP * density / scale());
        return region == null ? null : region.getGroup();
    }

    /** TalkBack clicks a group through the virtual items below, so a click of the whole view means nothing. */
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
        }
        boolean isTap = event.getActionMasked() == MotionEvent.ACTION_UP
                && Math.hypot(event.getX() - downX, event.getY() - downY) < MOVED_DP * density;
        MuscleGroup muscle = isTap && listener != null ? groupAt(event.getX(), event.getY()) : null;
        if (muscle != null) {
            listener.onMuscle(muscle);
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected boolean dispatchHoverEvent(MotionEvent event) {
        return helper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    /** One item for a group, with its sets and its target. */
    private final class GroupsHelper extends ExploreByTouchHelper {
        GroupsHelper(View host) {
            super(host);
        }

        @Override
        protected int getVirtualViewAt(float x, float y) {
            int index = order.indexOf(groupAt(x, y));
            return index < 0 ? INVALID_ID : index;
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < order.size(); i++) {
                ids.add(i);
            }
        }

        @Override
        protected void onPopulateNodeForVirtualView(int id, AccessibilityNodeInfoCompat node) {
            if (id >= order.size()) {
                node.setContentDescription("");
                node.setBoundsInParent(new Rect(0, 0, 1, 1));
                return;
            }
            node.setContentDescription(spoken.get(order.get(id)));
            node.setBoundsInParent(bounds(order.get(id)));
            if (listener != null) {
                node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            }
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, Bundle arguments) {
            if (action == AccessibilityNodeInfoCompat.ACTION_CLICK && listener != null && id < order.size()) {
                listener.onMuscle(order.get(id));
                return true;
            }
            return false;
        }
    }

    /** Around both halves of the group, on the figure that shows it. */
    private Rect bounds(MuscleGroup muscle) {
        Rect result = new Rect();
        for (int figure = 0; figure < 2 && result.isEmpty(); figure++) {
            boolean isFront = figure == 0;
            for (MuscleRegion region : (isFront ? front : back).keySet()) {
                if (region.getGroup() == muscle) {
                    float[] box = touch.bounds(isFront, region);
                    result.union(Math.round(middle(isFront) - box[2] * scale()), Math.round(getPaddingTop() + box[1] * scale()),
                            Math.round(middle(isFront) + box[2] * scale()), Math.round(getPaddingTop() + box[3] * scale()));
                }
            }
        }
        return result;
    }
}
