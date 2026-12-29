package com.liftlogic.uitests;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.widget.TextView;

import java.time.Instant;
import java.time.ZoneId;

/**
 * Plays a calendar app: shows what "Add to calendar" hands over. A phone without a Google account has no other way
 * to see it. It is off until a check turns it on:
 *
 * adb shell am instrument -w -e calendar on com.liftlogic.uitests/.Runner
 */
public class FakeCalendar extends Activity {
    private static final int PADDING = 100;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent event = getIntent();
        TextView text = new TextView(this);
        text.setPadding(PADDING, PADDING * 2, PADDING, PADDING);
        text.setText(String.join("\n", "Event: " + event.getStringExtra(CalendarContract.Events.TITLE),
                "Start: " + time(event.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0)),
                "End: " + time(event.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0)),
                "Repeats: " + event.getStringExtra(CalendarContract.Events.RRULE)));
        setContentView(text);
    }

    static String turn(Context context, boolean on) {
        context.getPackageManager().setComponentEnabledSetting(new ComponentName(context, FakeCalendar.class),
                on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
        return on ? "the pretend calendar is on" : "the pretend calendar is off";
    }

    private static String time(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime().toString();
    }
}
