package com.liftlogic.app.data;

import com.liftlogic.app.core.engine.TrainingBlock;
import com.liftlogic.app.core.nutrition.NutritionDay;
import com.liftlogic.app.core.readiness.TrainingAdvice;
import com.liftlogic.app.core.readiness.TrainingAdvisor;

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

    /**
     * The food of a day from the source the user chose: the chosen Health
     * Connect app, or the numbers typed by hand. The two are never added up.
     */
    public NutritionDay nutritionOf(long epochDay) {
        DayLog day = dayLogs.get(epochDay);
        NutritionDay manual = day == null ? null : day.getNutrition();
        if (data.getProfile().getNutritionSource() == null) {
            return manual;
        }
        if (manual != null && manual.isOverride() && manual.hasAnything()) {
            // The user typed this day instead of the imported total: the typed day is the day.
            return manual;
        }
        NutritionDay imported = data.health().getNutrition().get(epochDay);
        if (imported == null) {
            return null;
        }
        // "The day is complete" is the user's own statement, so it is kept with the day document.
        imported.setComplete(manual != null && manual.isComplete());
        return imported;
    }

    /**
     * What changes the targets of today, or null: the easy week of the user's training block, or a
     * lighter day the user agreed to. The easy week already has everything a lighter day would change.
     */
    public TrainingAdvice adviceToday() {
        TrainingBlock block = TrainingBlock.of(data.getProfile(), LocalDate.now().toEpochDay());
        return block != null && block.isEasyWeek() ? block.advice() : confirmedAdvice();
    }

    /**
     * The change of today's workout that the user agreed to, or null.
     * In a locked own program nothing is ever changed.
     */
    private TrainingAdvice confirmedAdvice() {
        DayLog day = dayLogs.get(LocalDate.now().toEpochDay());
        if (day == null || day.getAdaptation() == null || data.getProfile().planLocked()) {
            return null;
        }
        try {
            return new TrainingAdvisor().adviceFor(TrainingAdvisor.Level.valueOf(day.getAdaptation()));
        } catch (IllegalArgumentException unknownLevel) {
            return null;
        }
    }
}
