package com.liftlogic.app.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;

import java.util.ArrayList;
import java.util.List;

/** The first exercises of a day as small pictures in one line, and how many more there are. */
final class PictureStrip {
    private static final int MOST = 4;
    private static final int LARGEST_DP = 60;
    private static final int GAP_DP = 8;
    /** The margins of the screen and of the card, and the place of "+3". */
    private static final int AROUND_DP = 112;

    private PictureStrip() {
    }

    static List<Exercise> exercises(DayPlan day) {
        List<Exercise> exercises = new ArrayList<>();
        for (PlannedExercise line : day.getExercises()) {
            Exercise exercise = ExerciseCatalog.byId(line.getExerciseId());
            if (exercise != null) {
                exercises.add(exercise);
            }
        }
        return exercises;
    }

    /** Fills a horizontal layout. TalkBack reads the names instead of the pictures. */
    static void show(LinearLayout strip, List<Exercise> exercises) {
        Context context = strip.getContext();
        strip.removeAllViews();
        strip.setVisibility(exercises.isEmpty() ? View.GONE : View.VISIBLE);
        int shown = Math.min(MOST, exercises.size());
        int room = context.getResources().getConfiguration().screenWidthDp - AROUND_DP - (MOST - 1) * GAP_DP;
        int side = PageUi.dp(context, Math.min(LARGEST_DP, room / MOST));
        List<String> names = new ArrayList<>();
        for (int i = 0; i < exercises.size(); i++) {
            names.add(ExerciseWords.name(context, exercises.get(i)));
            if (i < shown) {
                ImageView picture = new ImageView(context);
                ExerciseRows.picture(picture, exercises.get(i));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(side, side);
                params.setMarginEnd(PageUi.dp(context, GAP_DP));
                strip.addView(picture, params);
            }
        }
        if (exercises.size() > shown) {
            TextView more = PageUi.text(context, context.getString(R.string.pictures_more, exercises.size() - shown),
                    R.style.Text_Secondary_Num);
            more.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            strip.addView(more, new LinearLayout.LayoutParams(-2, -2));
        }
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setContentDescription(String.join(", ", names));
    }
}
