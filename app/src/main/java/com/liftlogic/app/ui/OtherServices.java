package com.liftlogic.app.ui;

import android.widget.LinearLayout;

import com.liftlogic.app.R;

/**
 * Services without a direct connection, each with the honest reason. There is no Connect button here: a button
 * that can not work would only promise something.
 */
final class OtherServices {

    private OtherServices() {
    }

    static void show(BaseActivity activity) {
        LinearLayout content = PageUi.column(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.screen_margin);
        content.setPadding(pad, 0, pad, pad);
        Rows.section(content, activity.getString(R.string.other_services));
        content.addView(PageUi.text(activity, activity.getString(R.string.other_intro), R.style.Text_Secondary));
        LinearLayout group = Rows.group(content);
        add(activity, group, R.string.other_watches, R.string.other_watches_why);
        add(activity, group, R.string.other_strava, R.string.other_strava_why);
        add(activity, group, R.string.other_google_health, R.string.other_google_health_why);
        add(activity, group, R.string.other_google_fit, R.string.other_google_fit_why);
        add(activity, group, R.string.other_apple, R.string.other_apple_why);
        Sheets.show(activity, content, null);
    }

    private static void add(BaseActivity activity, LinearLayout group, int name, int reason) {
        Rows.add(group, 0, activity.getString(name), activity.getString(reason), null, null);
    }
}
