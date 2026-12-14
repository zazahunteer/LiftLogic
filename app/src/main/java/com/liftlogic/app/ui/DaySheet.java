package com.liftlogic.app.ui;

import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liftlogic.app.R;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * Another day than the next one, or a workout without a plan. One tap starts it. The cycle of the plan moves on
 * only when a workout is finished, so looking costs nothing.
 */
final class DaySheet {
    private DaySheet() {
    }

    /**
     * @param start  gets the place of the day in the plan, or -1 for an empty workout
     * @param paused runs after a pause was set or ended here
     */
    static void show(BaseActivity activity, IntConsumer start, Runnable paused) {
        UserProfile profile = AppData.get().getProfile();
        List<DayPlan> plan = profile.getPlan();
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        TextView title = PageUi.text(activity, activity.getString(R.string.day_confirm_title), R.style.Text_Section);
        ViewCompat.setAccessibilityHeading(title, true);
        title.setPadding(0, 0, 0, PageUi.dp(activity, 12));
        content.addView(title);
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        LinearLayout days = Rows.group(content);
        int next = plan.isEmpty() ? -1 : Math.floorMod(profile.getNextPlanIndex(), plan.size());
        for (int i = 0; i < plan.size(); i++) {
            int place = i;
            DayPlan day = plan.get(i);
            Rows.add(days, 0, Formats.dayName(activity, i, day.getTitle()), PlanWords.muscles(activity, day),
                    i == next ? activity.getString(R.string.plan_next) : null, () -> {
                        sheet[0].dismiss();
                        start.accept(place);
                    });
        }
        Rows.add(Rows.nextGroup(content), R.drawable.ic_add, activity.getString(R.string.empty_workout),
                activity.getString(R.string.empty_workout_note), null, () -> {
                    sheet[0].dismiss();
                    start.accept(-1);
                });
        if (!plan.isEmpty()) {
            Rows.add(Rows.nextGroup(content), R.drawable.ic_calendar, activity.getString(R.string.pause_action),
                    PlanPause.now(activity), null, () -> {
                        sheet[0].dismiss();
                        PlanPause.open(activity, paused);
                    });
        }
        sheet[0] = Sheets.show(activity, content, null);
    }
}
