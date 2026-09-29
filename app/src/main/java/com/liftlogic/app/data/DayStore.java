package com.liftlogic.app.data;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

/** The day documents: check-in, sleep typed by hand and food. */
public final class DayStore {
    private final AppData data;
    private final Map<Long, DayLog> dayLogs = new HashMap<>();

    DayStore(AppData data) {
        this.data = data;
    }

    /** The document of a day, or null when nothing was written that day. */
    public DayLog of(long epochDay) {
        return dayLogs.get(epochDay);
    }

    /** The document of today. It is created in memory when missing and saved on the first change. */
    public DayLog today() {
        return ofOrNew(LocalDate.now().toEpochDay());
    }

    /** The document of any day, created in memory when missing and saved only on the first change. */
    public DayLog ofOrNew(long epochDay) {
        DayLog day = dayLogs.get(epochDay);
        if (day == null) {
            day = new DayLog(epochDay, ZoneId.systemDefault().getId());
            dayLogs.put(epochDay, day);
        }
        return day;
    }

    public Map<Long, DayLog> all() {
        return dayLogs;
    }

    public void save(DayLog day) {
        data.changed();
        dayLogs.put(day.getEpochDay(), day);
        data.dayRepository().save(day);
    }
}
