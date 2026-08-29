package com.liftlogic.app.ui;

import android.content.Context;
import android.widget.LinearLayout;

import androidx.annotation.StringRes;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import com.liftlogic.app.R;
import com.liftlogic.app.background.ReminderScheduler;
import com.liftlogic.app.core.engine.PlanAnswers;
import com.liftlogic.app.core.engine.PlanGenerator;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;

import java.util.List;

/** The days of the plan now and after new answers. Nothing changes before the button is tapped. */
final class PlanCompareSheet {
    interface Done {
        /** @param rebuilt false when only the answers were saved and the days stayed */
        void saved(boolean rebuilt);
    }

    private PlanCompareSheet() {
    }

    static void show(BaseActivity activity, UserProfile answers, Done done) {
        AppData data = AppData.get();
        UserProfile profile = data.getProfile();
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        LinearLayout buttons = PageUi.column(activity);
        buttons.setPadding(pad, PageUi.dp(activity, 8), pad, PageUi.dp(activity, 12));
        boolean own = profile.planModeValue() != UserProfile.PlanMode.GENERATED;
        boolean changed = !PlanAnswers.same(answers, profile);
        String what = activity.getString(own ? R.string.schedule_rebuild_own : R.string.schedule_rebuild_detail);
        Rows.section(content, activity.getString(R.string.regenerate_title));
        content.addView(PageUi.text(activity, changed ? what + " " + activity.getString(R.string.schedule_or_keep)
                : what, R.style.Text_Secondary));
        addDays(content, R.string.plan_now, profile.getPlan());
        addDays(content, R.string.plan_after, new PlanGenerator().generate(PlanAnswers.tryOut(answers, profile),
                data.gyms().forTraining()));
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        buttons.addView(PageUi.action(activity, activity.getString(R.string.regenerate), true, () -> {
            sheet[0].dismiss();
            save(activity, answers, true);
            done.saved(true);
        }));
        if (changed) {
            // A new training day or goal must not cost the user the days they have.
            buttons.addView(PageUi.action(activity, activity.getString(R.string.schedule_keep_days), false, () -> {
                sheet[0].dismiss();
                save(activity, answers, false);
                done.saved(false);
            }));
        }
        sheet[0] = Sheets.showWithButtons(activity, content, buttons);
    }

    private static void addDays(LinearLayout content, @StringRes int title, List<DayPlan> plan) {
        Context context = content.getContext();
        Rows.section(content, context.getString(title));
        LinearLayout group = Rows.group(content);
        for (int i = 0; i < plan.size(); i++) {
            DayPlan day = plan.get(i);
            Rows.add(group, 0, Formats.dayName(context, i, day.getTitle()), PlanWords.muscles(context, day),
                    Formats.count(context, R.plurals.ux_exercises, day.getExercises().size()), null);
        }
    }

    /** Stores the answers, and builds the days from them when the user wants it. */
    static void save(Context context, UserProfile answers, boolean rebuild) {
        AppData data = AppData.get();
        UserProfile profile = data.getProfile();
        PlanAnswers.write(answers, profile);
        data.saveProfile();
        if (rebuild) {
            data.plans().regenerate();
        }
        // The reminder alarm works without the cloud, so it needs its own copy of the days.
        new Prefs(context).setSchedule(profile);
        ReminderScheduler.scheduleNext(context);
    }
}
