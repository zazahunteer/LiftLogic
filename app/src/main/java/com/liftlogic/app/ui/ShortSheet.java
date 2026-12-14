package com.liftlogic.app.ui;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.SessionBuilder;
import com.liftlogic.app.core.engine.ShortSession;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.Prefs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** "How much time today?" The same day with fewer sets and exercises. One tap starts it, the plan stays as it is. */
final class ShortSheet {
    private ShortSheet() {
    }

    /** Empty when the day is short already. */
    static List<ShortSession> choices(Context context, DayPlan day) {
        return ShortSession.choices(day, AppData.get().getProfile(), new Prefs(context).getRestSeconds());
    }

    /** @param start gets the time that gives the chosen version */
    static void show(BaseActivity activity, List<ShortSession> choices, IntConsumer start) {
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        TextView title = PageUi.text(activity, activity.getString(R.string.short_title), R.style.Text_Section);
        ViewCompat.setAccessibilityHeading(title, true);
        content.addView(title);
        TextView note = PageUi.text(activity, activity.getString(R.string.short_note), R.style.Text_Secondary);
        note.setPadding(0, 0, 0, PageUi.dp(activity, 12));
        content.addView(note);
        BottomSheetDialog[] sheet = new BottomSheetDialog[1];
        LinearLayout rows = Rows.group(content);
        for (ShortSession choice : choices) {
            Rows.add(rows, 0, activity.getString(R.string.rd_minutes, choice.minutes), exercises(activity, choice), null,
                    () -> {
                        sheet[0].dismiss();
                        start.accept(choice.wanted);
                    });
        }
        sheet[0] = Sheets.show(activity, content, null);
    }

    /** "Squat 4, Hip Thrust 2": what the workout will ask for, with the easy week and the replacements of today. */
    private static String exercises(Context context, ShortSession choice) {
        AppData data = AppData.get();
        List<String> parts = new ArrayList<>();
        for (SessionBuilder.Item item : new SessionBuilder().build(choice.day, data.gyms().forTraining(),
                data.getProfile(), data.finishedWorkouts(), data.days().adviceToday())) {
            parts.add(context.getString(R.string.short_line, ExerciseWords.name(context, item.exercise),
                    item.target.getSets()));
        }
        return TextUtils.join(", ", parts);
    }

    /** " · Short" for the lists of workouts, empty for the usual one. */
    static String mark(Context context, Workout workout) {
        return workout.getShortMinutes() > 0 ? " · " + context.getString(R.string.short_mark) : "";
    }

    /** The line at the top of a short workout. What was left out can be added again like any exercise. */
    static void bind(TextView line, Workout workout) {
        Context context = line.getContext();
        line.setVisibility(workout.getShortMinutes() > 0 ? View.VISIBLE : View.GONE);
        if (workout.getShortMinutes() <= 0) {
            return;
        }
        List<String> names = new ArrayList<>();
        for (String id : ShortSession.leftOut(workout, AppData.get().getProfile())) {
            Exercise exercise = ExerciseCatalog.byId(id);
            if (exercise != null) {
                names.add(ExerciseWords.name(context, exercise));
            }
        }
        line.setText(names.isEmpty() ? context.getString(R.string.short_version, workout.getShortMinutes())
                : context.getString(R.string.short_version_left_out, workout.getShortMinutes(), TextUtils.join(", ", names)));
    }
}
