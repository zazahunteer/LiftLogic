package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.core.health.ConnectionState;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** The one line a connection may say about itself. */
final class ConnectionWords {
    private static final String TIME = "HH:mm";

    private ConnectionWords() {
    }

    static String state(Context context, ConnectionState state, long newest) {
        switch (state) {
            case NEEDS_ANDROID_14:
                return context.getString(R.string.conn_needs_android);
            case WAITING:
                return context.getString(R.string.conn_waiting);
            case WORKING:
                return context.getString(R.string.conn_working, when(context, newest));
            default:
                return context.getString(R.string.conn_off);
        }
    }

    /** "today 07:40", "yesterday 23:10" or "Mon 14 Dec, 08:00". */
    static String when(Context context, long millis) {
        ZonedDateTime moment = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault());
        String time = AppLanguage.date(TIME).format(moment);
        LocalDate today = LocalDate.now();
        if (moment.toLocalDate().equals(today)) {
            return context.getString(R.string.conn_today_at, time);
        }
        if (moment.toLocalDate().equals(today.minusDays(1))) {
            return context.getString(R.string.conn_yesterday_at, time);
        }
        return Formats.dateTime(millis);
    }
}
