package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.PlanChange;
import com.liftlogic.app.core.engine.SessionTime;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;

/** A suggested change of the plan, before and after. The plan changes only with the button "Accept". */
final class PlanChangeSheet {

    /** What the user decided. A closed sheet is no decision. */
    interface Decision {
        void accepted(boolean yes);

        /** The user took an accepted change back. */
        void undone();
    }

    private PlanChangeSheet() {
    }

    /** @param reason the words of whoever suggests the change, or null */
    static void show(BaseActivity activity, PlanChange change, CharSequence reason, Decision decision) {
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        Rows.section(content, activity.getString(R.string.pch_title));
        if (reason != null) {
            content.addView(PageUi.text(activity, reason, R.style.Text_Secondary));
        }
        LinearLayout lines = Rows.group(content);
        for (PlanChange.Line line : change.lines) {
            Exercise exercise = ExerciseCatalog.byId(line.exerciseId);
            Rows.add(lines, 0, exercise == null ? line.exerciseId : ExerciseWords.name(activity, exercise),
                    dayName(activity, change, line.day), activity.getResources().getQuantityString(
                            R.plurals.pch_sets, line.setsAfter, line.setsBefore, line.setsAfter), null);
        }
        content.addView(PageUi.text(activity, effect(activity, change), R.style.Text_Body));
        content.addView(PageUi.text(activity, activity.getString(R.string.pch_note), R.style.Text_Caption));
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        content.addView(PageUi.action(activity, activity.getString(R.string.accept), true, () -> {
            sheet[0].dismiss();
            accept(activity, change, decision);
        }));
        content.addView(PageUi.action(activity, activity.getString(R.string.pch_decline), false, () -> {
            sheet[0].dismiss();
            decision.accepted(false);
        }));
        sheet[0] = Sheets.show(activity, content, null);
    }

    /** Why a change cannot be offered, or null when it can. */
    static String refusal(BaseActivity activity, PlanChange change) {
        switch (change.refusal) {
            case LOCKED:
                return activity.getString(R.string.coach_locked_note);
            case NO_EXERCISE:
                return activity.getString(change.asksForMore() ? R.string.coach_no_exercise : R.string.pch_no_less,
                        Labels.of(activity, change.muscle));
            default:
                return null;
        }
    }

    /** The week of the muscle against its goal, and what the user should know before accepting. */
    private static String effect(BaseActivity activity, PlanChange change) {
        UserProfile profile = AppData.get().getProfile();
        StringBuilder text = new StringBuilder(activity.getString(R.string.pch_week, Labels.of(activity, change.muscle),
                ProgressText.oneDecimal(change.weekBefore), ProgressText.oneDecimal(change.weekAfter),
                change.target.min, change.target.max));
        if (change.leavesGoal()) {
            text.append(' ').append(activity.getString(change.asksForMore() ? R.string.pch_above : R.string.pch_below));
        }
        int rest = new Prefs(activity).getRestSeconds();
        for (int day : change.tooLongDays(profile, rest)) {
            text.append("\n\n").append(activity.getString(R.string.pch_long, dayName(activity, change, day),
                    SessionTime.minutes(change.after().get(day), profile, rest), profile.getSessionMinutes()));
        }
        return text.toString();
    }

    private static String dayName(BaseActivity activity, PlanChange change, int day) {
        DayPlan plan = change.after().get(day);
        return Formats.dayName(activity, day, plan.getTitle());
    }

    private static void accept(BaseActivity activity, PlanChange change, Decision decision) {
        if (!AppData.get().plans().accept(change)) {
            activity.showMessage(R.string.pch_stale);
            return;
        }
        decision.accepted(true);
        activity.showFeedback(Feedback.Kind.SAVED, activity.getString(R.string.plan_updated), R.string.gx_undo, () -> {
            if (AppData.get().plans().undo(change)) {
                decision.undone();
            } else {
                activity.showMessage(R.string.pch_stale);
            }
        });
    }
}
