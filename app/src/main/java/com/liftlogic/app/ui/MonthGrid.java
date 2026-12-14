package com.liftlogic.app.ui;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.ProgressData;
import com.liftlogic.app.core.engine.Week;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.ui.views.DayCellView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/** One month as a grid of days: which days have a workout and which are planned. A tap chooses a day. */
final class MonthGrid extends LinearLayout {
    private static final String MONTH_TITLE = "LLLL yyyy";
    private static final String DAY_TITLE = "EEEE, d MMMM";

    /** The chosen day, or null after a second tap on it. */
    interface Listener {
        void onChanged(YearMonth month, @Nullable Long day);
    }

    private final long today = LocalDate.now().toEpochDay();
    private final DayOfWeek firstDay = AppLanguage.firstDay();
    private final TextView title;
    private final ImageButton next;
    private final GridLayout grid;
    private final Listener listener;
    private YearMonth month;
    private Long selected;

    MonthGrid(BaseActivity activity, YearMonth month, @Nullable Long selected, Listener listener) {
        super(activity);
        this.month = month;
        this.selected = selected;
        this.listener = listener;
        setOrientation(VERTICAL);

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        title = new TextView(activity);
        title.setTextAppearance(R.style.Text_CardTitle);
        PageUi.fitLineHeight(title);
        ViewCompat.setAccessibilityHeading(title, true);
        title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        header.addView(title, new LayoutParams(0, -2, 1));
        header.addView(arrow(180, R.string.rd_previous_month, -1));
        next = arrow(0, R.string.rd_next_month, 1);
        header.addView(next);
        addView(header);
        addView(weekdays());

        grid = new GridLayout(activity);
        grid.setColumnCount(7);
        addView(grid, new LayoutParams(-1, -2));
        draw();
    }

    private ImageButton arrow(int rotation, int description, int change) {
        ImageButton button = new ImageButton(getContext());
        button.setImageResource(R.drawable.ic_chevron_right);
        button.setColorFilter(getContext().getColor(R.color.text));
        button.setRotation(rotation);
        button.setContentDescription(getContext().getString(description));
        TypedValue ripple = new TypedValue();
        getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        button.setBackgroundResource(ripple.resourceId);
        int size = getResources().getDimensionPixelSize(R.dimen.touch_target);
        button.setLayoutParams(new LayoutParams(size, size));
        button.setOnClickListener(view -> {
            month = month.plusMonths(change);
            selected = null;
            draw();
            listener.onChanged(month, null);
        });
        return button;
    }

    private View weekdays() {
        LinearLayout row = new LinearLayout(getContext());
        int gap = PageUi.dp(getContext(), 4);
        row.setPadding(0, gap, 0, gap);
        for (int i = 0; i < 7; i++) {
            TextView name = new TextView(getContext());
            name.setTextAppearance(R.style.Text_Caption);
            name.setGravity(Gravity.CENTER);
            name.setText(Labels.shortest(getContext(), firstDay.plus(i)));
            name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(name, new LayoutParams(0, -2, 1));
        }
        return row;
    }

    /** Draws the days again, for example after a workout was deleted or arrived from the account. */
    void draw() {
        title.setText(Formats.heading(AppLanguage.date(MONTH_TITLE).format(month)));
        boolean canGoForward = month.isBefore(YearMonth.from(LocalDate.ofEpochDay(today)).plusMonths(1));
        next.setEnabled(canGoForward);
        next.setAlpha(canGoForward ? 1f : 0.35f);
        grid.removeAllViews();
        LocalDate last = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(firstDay.plus(6)));
        for (LocalDate date = Week.start(month.atDay(1), firstDay); !date.isAfter(last); date = date.plusDays(1)) {
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            params.width = 0;
            grid.addView(cell(date), params);
        }
    }

    private View cell(LocalDate date) {
        long day = date.toEpochDay();
        DayCellView cell = new DayCellView(getContext());
        boolean chosen = selected != null && selected == day;
        boolean completed = !workoutsOn(day).isEmpty();
        boolean planned = !completed && isPlanned(date);
        cell.bind(null, String.valueOf(date.getDayOfMonth()), day == today, chosen, completed, planned,
                !YearMonth.from(date).equals(month) || !completed && PlanPause.isPaused(date));
        cell.setContentDescription(describe(getContext(), date, day == today, completed, planned));
        cell.setSelected(chosen);
        cell.setOnClickListener(view -> {
            selected = chosen ? null : day;
            month = YearMonth.from(date);
            draw();
            listener.onChanged(month, selected);
        });
        return cell;
    }

    static List<Workout> workoutsOn(long day) {
        return ProgressData.completed(AppData.get().getWorkouts(), day, day, ZoneId.systemDefault());
    }

    /** True for a later day that is one of the user's training days. Past days are facts, not plans. */
    static boolean isPlanned(LocalDate date) {
        UserProfile profile = AppData.get().getProfile();
        return date.isAfter(LocalDate.now()) && profile.hasPlan() && !PlanPause.isPaused(date)
                && profile.getTrainingDays().contains(date.getDayOfWeek().getValue());
    }

    /** "Friday, 12 June" */
    static String name(LocalDate date) {
        return Formats.heading(AppLanguage.date(DAY_TITLE).format(date));
    }

    /** What a screen reader says for a day. */
    static String describe(Context context, LocalDate date, boolean isToday, boolean completed, boolean planned) {
        List<String> parts = new ArrayList<>();
        parts.add(AppLanguage.date(DAY_TITLE).format(date));
        if (isToday) {
            parts.add(context.getString(R.string.tab_today));
        }
        if (completed) {
            parts.add(context.getString(R.string.rd_day_completed));
        } else if (planned) {
            parts.add(context.getString(R.string.rd_day_planned));
        } else if (PlanPause.isPaused(date)) {
            parts.add(context.getString(R.string.pause_title));
        }
        return TextUtils.join(", ", parts);
    }
}
