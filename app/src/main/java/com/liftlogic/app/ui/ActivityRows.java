package com.liftlogic.app.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import com.liftlogic.app.R;
import com.liftlogic.app.core.health.OtherActivity;
import com.liftlogic.app.core.health.WorkoutPulse;
import com.liftlogic.app.data.health.WatchReader;

import java.time.Instant;
import java.time.ZoneId;

/** A run or another activity of a different app as a row of History, and the pulse of a watch. */
final class ActivityRows {
    private static final String TIME = "HH:mm";

    private ActivityRows() {
    }

    static View add(BaseActivity activity, LinearLayout group, OtherActivity other) {
        View[] row = new View[1];
        row[0] = Rows.add(group, 0, name(activity, other), Formats.date(other.startMillis) + " · "
                        + NutritionText.source(activity, other.origin), activity.getString(R.string.rd_minutes, other.minutes()),
                () -> show(activity, other, row[0]));
        return row[0];
    }

    /** The title its app gave, else the kind. */
    static String name(Context context, OtherActivity other) {
        return other.title != null ? other.title : context.getString(kind(other.kind));
    }

    private static void show(BaseActivity activity, OtherActivity other, View opener) {
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        Rows.section(content, name(activity, other));
        LinearLayout group = Rows.group(content);
        Rows.add(group, 0, activity.getString(R.string.activity_when), null, Formats.date(other.startMillis) + " · "
                + clock(other.startMillis) + "–" + clock(other.endMillis), null);
        Rows.add(group, 0, activity.getString(R.string.result_time), null,
                activity.getString(R.string.rd_minutes, other.minutes()), null);
        Rows.add(group, 0, activity.getString(R.string.gx_source_title), null,
                NutritionText.source(activity, other.origin), null);
        addPulse(activity, group, other.startMillis, other.endMillis);
        content.addView(PageUi.text(activity, activity.getString(R.string.activity_note), R.style.Text_Secondary));
        Sheets.show(activity, content, opener);
    }

    /** Adds the pulse when a watch measured it and the user allowed it. Without it nothing is said. */
    static void addPulse(BaseActivity activity, LinearLayout group, long startMillis, long endMillis) {
        WatchReader.pulse(activity, startMillis, endMillis, pulse -> {
            if (pulse != null && !activity.isFinishing() && group.isAttachedToWindow()) {
                Rows.add(group, 0, activity.getString(R.string.pulse_title), NutritionText.source(activity, pulse.origin),
                        words(activity, pulse), null);
            }
        });
    }

    static String words(Context context, WorkoutPulse pulse) {
        return context.getString(R.string.pulse_value, pulse.average, pulse.highest);
    }

    private static String clock(long millis) {
        return AppLanguage.date(TIME).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    private static int kind(OtherActivity.Kind kind) {
        switch (kind) {
            case RUN:
                return R.string.activity_run;
            case WALK:
                return R.string.activity_walk;
            case HIKE:
                return R.string.activity_hike;
            case RIDE:
                return R.string.activity_ride;
            case SWIM:
                return R.string.activity_swim;
            case ROW:
                return R.string.activity_row;
            case ELLIPTICAL:
                return R.string.activity_elliptical;
            case STAIRS:
                return R.string.activity_stairs;
            case STRENGTH:
                return R.string.activity_strength;
            case INTERVALS:
                return R.string.activity_intervals;
            case YOGA:
                return R.string.activity_yoga;
            case PILATES:
                return R.string.activity_pilates;
            case DANCE:
                return R.string.activity_dance;
            case BALL_GAME:
                return R.string.activity_ball;
            case RACKET_GAME:
                return R.string.activity_racket;
            case MARTIAL_ARTS:
                return R.string.activity_martial;
            case WINTER_SPORT:
                return R.string.activity_winter;
            default:
                return R.string.activity_other;
        }
    }
}
