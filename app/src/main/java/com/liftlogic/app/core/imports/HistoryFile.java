package com.liftlogic.app.core.imports;

import com.liftlogic.app.core.model.SetEntry;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The workout history of another app, read from its CSV export. The columns are found by their names, so
 * a new or a missing column does not matter. A line that is not a set with repetitions (running, a plank,
 * a note, a rest timer) is counted and left out.
 */
public final class HistoryFile {

    /** Who wrote the file. */
    public enum App {
        LIFTLOGIC, STRONG, HEVY, FITNOTES, OTHER
    }

    /** Why a file can not be read. */
    public enum Problem {
        /** No columns with the date, the exercise and the reps. */
        NOT_A_HISTORY,
        /** The columns are there, but no line is a set. */
        NO_SETS,
        /** The sets are there, but their dates can not be read. */
        UNKNOWN_DATES
    }

    /** The file can not be imported. */
    public static final class Unreadable extends Exception {
        public final Problem problem;

        Unreadable(Problem problem) {
            super(problem.name());
            this.problem = problem;
        }
    }

    private static final int MAX_REPS = 1000;
    private static final double MAX_WEIGHT = 2000;

    public final App app;
    public final List<ImportedSet> sets;
    /** Lines without a set that can be counted: cardio, timed exercises, notes, broken lines. */
    public final int leftOut;

    private HistoryFile(App app, List<ImportedSet> sets, int leftOut) {
        this.app = app;
        this.sets = Collections.unmodifiableList(sets);
        this.leftOut = leftOut;
    }

    /** False when the user has to say whether the weights are kilograms or pounds. */
    public boolean unitKnown() {
        for (ImportedSet set : sets) {
            if (set.pounds == null && set.weight > 0) {
                return false;
            }
        }
        return true;
    }

    /** True when at least one set of this exercise has a weight. */
    public boolean hasWeight(String exercise) {
        for (ImportedSet set : sets) {
            if (set.weight > 0 && set.exercise.equals(exercise)) {
                return true;
            }
        }
        return false;
    }

    /** @param today a set from the future is a broken date */
    public static HistoryFile read(String text, LocalDate today) throws Unreadable {
        CsvTable table = CsvTable.parse(text);
        Columns columns = new Columns(table);
        if (columns.date < 0 || columns.exercise < 0 || columns.reps < 0) {
            throw new Unreadable(Problem.NOT_A_HISTORY);
        }
        List<String> texts = new ArrayList<>();
        for (int row = 0; row < table.size(); row++) {
            texts.add(table.cell(row, columns.date));
        }
        FileDates dates = new FileDates(texts);
        List<ImportedSet> sets = new ArrayList<>();
        int withoutDate = 0;
        for (int row = 0; row < table.size(); row++) {
            ImportedSet set = columns.set(row);
            if (set == null) {
                continue;
            }
            if (columns.readDate(row, dates, set) && !set.start.toLocalDate().isAfter(today)) {
                sets.add(set);
            } else {
                withoutDate++;
            }
        }
        if (sets.isEmpty()) {
            throw new Unreadable(withoutDate > 0 ? Problem.UNKNOWN_DATES : Problem.NO_SETS);
        }
        return new HistoryFile(columns.app(), sets, table.size() - sets.size());
    }

    /** Where the parts of a set are. The names are the ones of Strong, Hevy, FitNotes and LiftLogic. */
    private static final class Columns {
        private final CsvTable table;
        private final int date;
        private final int time;
        private final int end;
        private final int workout;
        private final int length;
        private final int exercise;
        private final int exerciseId;
        private final int order;
        private final int type;
        private final int kilograms;
        private final int pounds;
        private final int weight;
        private final int unit;
        private final int reps;
        private final int rpe;
        private final int inReserve;
        private final int note;

        Columns(CsvTable table) {
            this.table = table;
            date = table.column("date", "start_time");
            // "Time" of FitNotes is the length of a timed exercise. Only LiftLogic writes the time of the day there.
            time = table.has("exercise_id", "weight_kg") ? table.column("time") : -1;
            end = table.column("end_time");
            workout = table.column("workout name", "title", "workout");
            length = table.column("duration", "duration (sec)", "workout duration");
            exercise = table.column("exercise name", "exercise_title", "exercise");
            exerciseId = table.column("exercise_id");
            order = table.column("set order");
            type = table.column("set_type", "type");
            kilograms = table.column("weight_kg", "weight (kg)", "weight (kgs)");
            pounds = table.column("weight_lbs", "weight (lbs)", "weight (lb)");
            weight = table.column("weight");
            unit = table.column("weight unit", "weight_unit");
            reps = table.column("reps");
            rpe = table.column("rpe");
            inReserve = table.column("reps_in_reserve");
            note = table.column("note", "notes", "comment", "exercise_notes");
        }

        App app() {
            return exerciseId >= 0 ? App.LIFTLOGIC : table.has("exercise_title") ? App.HEVY
                    : table.has("workout name", "exercise name") ? App.STRONG
                    : table.has("exercise", "category") ? App.FITNOTES : App.OTHER;
        }

        /** The set of this line without its date, or null when the line is something else. */
        ImportedSet set(int row) {
            String name = plain(table.cell(row, exercise));
            Double count = number(table.cell(row, reps));
            String kind = kind(row);
            if (name.isEmpty() || kind == null || count == null || count < 1 || count > MAX_REPS || count % 1 != 0) {
                return null;
            }
            ImportedSet set = new ImportedSet();
            set.exercise = name;
            set.exerciseId = exerciseId < 0 ? null : plain(table.cell(row, exerciseId));
            set.workout = plain(table.cell(row, workout));
            set.workoutSeconds = FileDates.seconds(table.cell(row, length));
            set.type = kind;
            set.reps = count.intValue();
            set.note = plain(table.cell(row, note));
            readWeight(row, set);
            readEffort(row, set);
            return set.weight < 0 || set.weight > MAX_WEIGHT ? null : set;
        }

        private void readWeight(int row, ImportedSet set) {
            Double inKilograms = number(table.cell(row, kilograms));
            Double inPounds = number(table.cell(row, pounds));
            Double any = number(table.cell(row, weight));
            String written = table.cell(row, unit).toLowerCase(Locale.ROOT);
            if (inKilograms != null) {
                set.weight = inKilograms;
                set.pounds = false;
            } else if (inPounds != null) {
                set.weight = inPounds;
                set.pounds = true;
            } else if (any != null) {
                set.weight = any;
                set.pounds = written.startsWith("lb") ? Boolean.TRUE : written.startsWith("kg") ? Boolean.FALSE : null;
            }
        }

        private void readEffort(int row, ImportedSet set) {
            Double left = number(table.cell(row, inReserve));
            Double effort = number(table.cell(row, rpe));
            if (left != null && left >= 0 && left <= 10) {
                set.inReserve = left.intValue();
            } else if (effort != null && effort >= 1 && effort <= 10) {
                // RPE 8.5 is "one, maybe two left": the smaller number never promises too much.
                set.inReserve = (int) Math.floor(10 - effort);
            }
        }

        /** The type of the set, or null for a line that is no set, for example the "Rest Timer" of Strong. */
        private String kind(int row) {
            String written = table.cell(row, order).toLowerCase(Locale.ROOT);
            if (written.isEmpty() || written.matches("\\d+(\\.0+)?")) {
                written = table.cell(row, type).toLowerCase(Locale.ROOT);
            }
            switch (written.replaceAll("[\\s_-]", "")) {
                case "w":
                case "warmup":
                    return SetEntry.TYPE_WARMUP;
                case "d":
                case "drop":
                case "dropset":
                    return SetEntry.TYPE_DROP;
                case "f":
                case "failure":
                    return SetEntry.TYPE_FAILURE;
                case "note":
                case "resttimer":
                    return null;
                default:
                    return SetEntry.TYPE_WORK;
            }
        }

        boolean readDate(int row, FileDates dates, ImportedSet set) {
            String day = table.cell(row, date);
            String clock = table.cell(row, time);
            set.start = dates.dateTime(clock.isEmpty() ? day : day + " " + clock);
            set.timeKnown = set.start != null;
            if (set.start == null) {
                LocalDate only = dates.day(day);
                if (only == null) {
                    return false;
                }
                set.start = LocalDateTime.of(only, LocalTime.NOON);
            }
            LocalDateTime finished = end < 0 ? null : dates.dateTime(table.cell(row, end));
            if (finished != null && finished.isAfter(set.start)) {
                set.workoutSeconds = (int) Math.min(86_400, Duration.between(set.start, finished).getSeconds());
            }
            return true;
        }

        /** LiftLogic puts an apostrophe before a name that a spreadsheet would run as a formula. */
        private static String plain(String text) {
            return text.length() > 1 && text.charAt(0) == '\'' && "=+-@".indexOf(text.charAt(1)) >= 0
                    ? text.substring(1) : text;
        }

        private static Double number(String text) {
            try {
                String dots = text.indexOf('.') < 0 ? text.replace(',', '.') : text.replace(",", "");
                double value = Double.parseDouble(dots);
                return Double.isFinite(value) ? value : null;
            } catch (NumberFormatException noNumber) {
                return null;
            }
        }
    }
}
