package com.liftlogic.app.data;

import com.liftlogic.app.core.readiness.DayMetrics;
import com.liftlogic.app.data.health.HealthReadResult;

import java.util.ArrayList;
import java.util.List;

/** What was read from Health Connect. It is kept only in memory and never sent to the cloud. */
public final class HealthMemory {
    /** The last days: sleep, resting heart rate and heart rate variability. */
    private List<DayMetrics> days = new ArrayList<>();
    private boolean failed;
    private HealthReadResult result;
    private long newestActivityMillis;

    public List<DayMetrics> getDays() {
        return days;
    }

    public void setDays(List<DayMetrics> newDays) {
        days = newDays == null ? new ArrayList<>() : newDays;
    }

    /** The last reading of Health Connect, or null when nothing was read yet. */
    public HealthReadResult getResult() {
        return result;
    }

    public void setResult(HealthReadResult newResult) {
        result = newResult;
    }

    /** True when the last Health Connect read failed; the shown data is then a dated copy. */
    public boolean isFailed() {
        return failed;
    }

    public void setFailed(boolean isFailed) {
        failed = isFailed;
    }

    /** When another app last stored a run or another activity, or 0. */
    public long getNewestActivityMillis() {
        return newestActivityMillis;
    }
}
