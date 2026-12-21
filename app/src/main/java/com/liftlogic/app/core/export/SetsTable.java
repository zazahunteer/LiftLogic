package com.liftlogic.app.core.export;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * All logged sets as a table (CSV, one line for a set) that opens in Excel or Google Sheets.
 * The names of the columns, the dates and the kilograms do not depend on the language or on the
 * units of the app, so the file can be read back later.
 */
public final class SetsTable {

    static final String HEADER = "date,time,workout,gym,exercise_id,exercise,set,type,weight_kg,reps,reps_in_reserve,note";
    /** Without this mark Excel shows Hebrew and Russian names as wrong letters. */
    public static final String EXCEL_MARK = "\uFEFF";
    private static final String END = "\r\n";

    private SetsTable() {
    }

    /** @param names the name of an exercise by its id, or null when it is unknown */
    public static String write(List<Workout> workouts, Function<String, String> names, ZoneId here) {
        List<Workout> oldestFirst = new ArrayList<>(workouts);
        Collections.sort(oldestFirst, Comparator.comparingLong(Workout::getDateMillis));
        StringBuilder table = new StringBuilder(EXCEL_MARK).append(HEADER).append(END);
        for (Workout workout : oldestFirst) {
            ZonedDateTime start = Instant.ofEpochMilli(workout.getDateMillis()).atZone(zone(workout, here));
            List<String> seen = new ArrayList<>();
            for (SetEntry set : workout.getSets()) {
                seen.add(set.getExerciseId());
                String name = names.apply(set.getExerciseId());
                line(table, start.format(DateTimeFormatter.ISO_LOCAL_DATE),
                        start.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)),
                        workout.getPlanTitle(), workout.getGymName(), set.getExerciseId(),
                        name == null ? set.getExerciseId() : name,
                        String.valueOf(Collections.frequency(seen, set.getExerciseId())),
                        set.getType(), number(set.getWeight()), String.valueOf(set.getReps()),
                        set.effortKnown() ? String.valueOf(set.getRir()) : "", set.getNote());
            }
        }
        return table.toString();
    }

    /** The day is the day of the place where the workout was done. */
    private static ZoneId zone(Workout workout, ZoneId here) {
        try {
            return workout.getZoneId() == null ? here : ZoneId.of(workout.getZoneId());
        } catch (DateTimeException unknown) {
            return here;
        }
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static void line(StringBuilder table, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            table.append(i == 0 ? "" : ",").append(cell(cells[i]));
        }
        table.append(END);
    }

    /**
     * A name that starts like a formula would be run by a spreadsheet, so it gets an apostrophe.
     * Numbers are written by the app itself and are never negative.
     */
    private static String cell(String value) {
        if (value == null) {
            return "";
        }
        String safe = !value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        if (safe.indexOf(',') < 0 && safe.indexOf('"') < 0 && safe.indexOf('\n') < 0 && safe.indexOf('\r') < 0) {
            return safe;
        }
        return '"' + safe.replace("\"", "\"\"") + '"';
    }
}
