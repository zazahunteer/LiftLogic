package com.liftlogic.app.ui;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.liftlogic.app.R;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.core.readiness.ReadinessConfig;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;

import java.time.LocalDate;

/**
 * Last night in "How do you feel?": the user's own answer, or the night of a watch that can be corrected,
 * and the sleep goal. A night of the watch is never replaced by this form unless the user corrects it.
 */
final class SleepQuestion {
    private static final int SLEEP_STEP = 15;
    private static final int SLEEP_MAX = 14 * 60;
    private static final int SLEEP_START = 7 * 60 + 30;
    private static final double LEAST_GOAL_HOURS = 5;
    private static final double MOST_GOAL_HOURS = 15;

    private final BaseActivity screen;
    @Nullable
    private final DayLog day;
    private TextView value;
    private MaterialButton clearButton;
    /** -1 = not recorded. */
    private int minutes = -1;
    private boolean touched;
    private boolean deviceSleep;

    SleepQuestion(BaseActivity screen, @Nullable DayLog day) {
        this.screen = screen;
        this.day = day;
    }

    void addTo(LinearLayout content) {
        Rows.section(content, screen.getString(R.string.gx_sleep));
        DayMetrics device = deviceSleepToday();
        deviceSleep = device != null;
        Integer typed = day == null ? null : day.getManualSleepMinutes();
        if (!deviceSleep) {
            minutes = typed == null ? -1 : typed;
            sleepRow(content);
            addGoal(content);
            return;
        }
        // The device's night is shown with its method and app; the feeling questions stay the user's own.
        String method = screen.getString(
                SleepNightsText.asleep(device) ? R.string.bx_sleep_asleep : R.string.bx_sleep_session);
        String line = screen.getString(R.string.bx_sleep_device, BodyText.duration(screen, device.sleepMinutes), method,
                NutritionText.source(screen, device.sleepOrigin));
        if (device.napMinutes != null) {
            line += " · " + screen.getString(R.string.bx_sleep_naps, BodyText.duration(screen, device.napMinutes));
        }
        content.addView(PageUi.text(screen, line, R.style.Text_Secondary));
        addCorrection(content, typed != null && day.isSleepOverride() ? typed : -1);
        addGoal(content);
    }

    /** How much sleep this person needs. The recovery score compares the night with it. */
    private void addGoal(LinearLayout content) {
        LinearLayout group = Rows.nextGroup(content);
        showGoal(group);
    }

    private void showGoal(LinearLayout group) {
        group.removeAllViews();
        UserProfile profile = AppData.get().getProfile();
        String name = screen.getString(R.string.ux_sleep_target);
        String unit = screen.getString(R.string.hours_short);
        String shown = Formats.weight(Math.round(profile.getSleepNeedMinutes() * 10 / 60.0) / 10.0);
        Rows.add(group, 0, name, null, screen.getString(R.string.rd_value_unit, shown, unit), () -> NumberDialog.ask(screen,
                screen.getString(R.string.name_and_unit, name, unit), shown, LEAST_GOAL_HOURS, MOST_GOAL_HOURS, hours -> {
                    profile.setSleepNeedMinutes((int) Math.round(hours * 60));
                    AppData.get().saveProfile();
                    showGoal(group);
                }));
    }

    /** True when the user has already said how long this night was. */
    boolean isAnswered() {
        return day != null && day.getManualSleepMinutes() != null;
    }

    /** The answer in minutes, -1 without one. */
    int minutes() {
        return minutes;
    }

    /** Writes the answer only when it was touched, so a night of the watch is never replaced by itself. */
    void saveTo(DayLog log) {
        if (!touched) {
            return;
        }
        log.setManualSleepMinutes(minutes < 0 ? null : minutes);
        if (deviceSleep) {
            // A typed value next to a device night is an explicit correction of that night.
            log.setSleepOverride(minutes >= 0);
        }
    }

    /** The user's own number instead of the device's one. It is hidden until it is asked for. */
    private void addCorrection(LinearLayout content, int typed) {
        boolean corrected = typed >= 0;
        LinearLayout correction = PageUi.column(screen);
        correction.setVisibility(corrected ? View.VISIBLE : View.GONE);
        minutes = typed;
        MaterialButton change = new MaterialButton(screen, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        change.setText(corrected ? R.string.bx_sleep_use_device : R.string.bx_sleep_correct);
        change.setOnClickListener(view -> {
            if (corrected) {
                minutes = -1;
                touched = true;
            }
            correction.setVisibility(corrected ? View.GONE : View.VISIBLE);
            change.setVisibility(View.GONE);
        });
        if (corrected) {
            content.addView(PageUi.text(screen, screen.getString(R.string.bx_sleep_corrected), R.style.Text_Caption));
        }
        content.addView(change);
        content.addView(correction);
        sleepRow(correction);
    }

    private void sleepRow(LinearLayout content) {
        content.addView(PageUi.text(screen, screen.getString(R.string.gx_sleep_question), R.style.Text_Body));
        LinearLayout row = new LinearLayout(screen);
        row.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton less = stepper(R.drawable.ic_remove, R.string.gx_less_sleep);
        MaterialButton more = stepper(R.drawable.ic_add, R.string.gx_more_sleep);
        value = PageUi.text(screen, "", R.style.Text_Title_Num);
        value.setGravity(Gravity.CENTER);
        value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        clearButton = new MaterialButton(screen, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        clearButton.setText(R.string.gx_clear_answer);
        clearButton.setOnClickListener(view -> {
            minutes = -1;
            touched = true;
            showSleep();
        });
        less.setOnClickListener(view -> {
            minutes = minutes < 0 ? SLEEP_START : Math.max(0, minutes - SLEEP_STEP);
            touched = true;
            showSleep();
        });
        more.setOnClickListener(view -> {
            minutes = minutes < 0 ? SLEEP_START : Math.min(SLEEP_MAX, minutes + SLEEP_STEP);
            touched = true;
            showSleep();
        });
        row.addView(less);
        row.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(more);
        content.addView(row);
        content.addView(clearButton);
        showSleep();
    }

    private MaterialButton stepper(int icon, int description) {
        MaterialButton button =
                new MaterialButton(screen, null, com.google.android.material.R.attr.materialIconButtonFilledStyle);
        button.setBackgroundTintList(ColorStateList.valueOf(screen.getColor(R.color.surface_higher)));
        button.setIconTint(ColorStateList.valueOf(screen.getColor(R.color.text)));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconPadding(0);
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setPadding(0, 0, 0, 0);
        button.setIconResource(icon);
        button.setContentDescription(screen.getString(description));
        int size = screen.getResources().getDimensionPixelSize(R.dimen.touch_target);
        button.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return button;
    }

    private void showSleep() {
        // Clear is offered only when there is a value to clear.
        clearButton.setVisibility(minutes < 0 ? View.GONE : View.VISIBLE);
        value.setText(minutes < 0 ? screen.getString(R.string.gx_not_recorded)
                : screen.getString(R.string.gx_sleep_value, minutes / 60, minutes % 60));
    }

    /** Today's night from a device, or null. */
    private DayMetrics deviceSleepToday() {
        long today = LocalDate.now().toEpochDay();
        for (DayMetrics night : AppData.get().health().getDays()) {
            if (night.epochDay == today && night.hasValidSleep()
                    && night.sleepSourceQuality >= ReadinessConfig.SOURCE_DEVICE && night.sleepOrigin != null) {
                return night;
            }
        }
        return null;
    }
}
