package com.liftlogic.app.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.liftlogic.app.R;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.nutrition.NutritionTargets;
import com.liftlogic.app.core.nutrition.WeightTrend;
import com.liftlogic.app.data.AppData;

import java.time.LocalDate;

/**
 * Food of one day: four numbers and one button to log them. The targets open from the top right corner; the
 * state of the day, the source and the body weight wait under More.
 * <p>
 * One selected source, never a sum: the totals typed by the user, or the chosen Health Connect app
 * (see AppData.nutritionOf). A missing value is "Not logged" and is never shown as zero, an explicitly typed 0
 * stays 0, and saving totals never completes a day. Targets, the trend and the offer to correct them come from
 * {@link NutritionTargets} and {@link WeightTrend}; nothing is estimated here.
 */
public class NutritionActivity extends BaseActivity {
    private static final int DAYS_BACK = 60;
    private static final String STATE_DAY = "day";

    private long epochDay;
    private LinearLayout content;
    private final NutritionEditor editor = new NutritionEditor(this, this::render);
    private boolean moreOpen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        epochDay = savedInstanceState == null ? LocalDate.now().toEpochDay()
                : savedInstanceState.getLong(STATE_DAY, LocalDate.now().toEpochDay());
        setContentView(R.layout.activity_page);
        findViewById(R.id.pageRoot).setBackgroundResource(R.drawable.bg_canvas);
        setUpToolbar(R.string.food, true);
        SystemBars.padBottom(findViewById(R.id.pageScroll));
        content = findViewById(R.id.pageContent);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong(STATE_DAY, epochDay);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content != null && AppData.get().isLoaded()) {
            render();
        }
    }

    private void render() {
        content.removeAllViews();
        NutritionTargets.Result targets = targets();
        NutritionDay day = AppData.get().days().nutritionOf(epochDay);
        boolean today = epochDay == LocalDate.now().toEpochDay();

        renderDateBar();
        new FoodNumbers(this).addTo(content, day, targets);
        boolean any = day != null && day.hasAnything();
        MaterialButton log = PageUi.action(this, getString(any ? R.string.food_change : R.string.food_log), true,
                () -> editor.open(epochDay, day));
        log.setIconResource(any ? R.drawable.ic_edit : R.drawable.ic_add);
        content.addView(log);
        NutritionWeightPanel weight = new NutritionWeightPanel(this, this::render);
        if (today) {
            weight.offer(content, targets);
        }
        if (!moreOpen) {
            PageUi.more(content, () -> {
                moreOpen = true;
                render();
            });
            return;
        }
        new FoodMore(this, epochDay, this::render).addTo(content, day, targets);
        if (today) {
            weight.show(content);
        }
    }

    /** The targets belong to today, whatever day is open. */
    private static NutritionTargets.Result targets() {
        return NutritionTargets.compute(AppData.get().getProfile(), LocalDate.now().getYear(), System.currentTimeMillis());
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(R.string.gx_targets).setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setOnMenuItemClickListener(item -> {
                    new NutritionTargetsPanel(this).open(targets(), epochDay == LocalDate.now().toEpochDay());
                    return true;
                });
        return true;
    }

    /** A plain date with one previous / next control. Today is the newest day. */
    private void renderDateBar() {
        long today = LocalDate.now().toEpochDay();
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton previous = navButton(180, R.string.gx_previous_day, epochDay > today - DAYS_BACK);
        previous.setOnClickListener(view -> moveDay(-1));
        TextView date =
                PageUi.text(this, epochDay == today ? getString(R.string.gx_today) + " · " + Formats.day(epochDay)
                        : ProgressText.dayWithYear(epochDay), R.style.Text_Secondary);
        date.setGravity(Gravity.CENTER);
        date.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ImageButton next = navButton(0, R.string.gx_next_day, epochDay < today);
        previous.setAlpha(previous.isEnabled() ? 1f : 0.35f);
        next.setOnClickListener(view -> moveDay(1));
        bar.addView(previous);
        bar.addView(date, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(next);
        content.addView(bar);
    }

    private ImageButton navButton(int rotation, int description, boolean enabled) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(R.drawable.ic_chevron_right);
        button.setRotation(rotation);
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.35f);
        button.setColorFilter(getColor(R.color.text_secondary));
        button.setBackgroundResource(R.drawable.bg_circle_surface);
        button.setContentDescription(getString(description));
        int size = getResources().getDimensionPixelSize(R.dimen.touch_target);
        button.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return button;
    }

    private void moveDay(int delta) {
        long today = LocalDate.now().toEpochDay();
        epochDay = Math.max(today - DAYS_BACK, Math.min(today, epochDay + delta));
        render();
    }
}
