package com.liftlogic.app.core.imports;

import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Pounds;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns the sets of a {@link HistoryFile} into finished workouts. Nothing is saved here: the result is
 * shown first. A workout that is already in the account is left out, so the same file can be opened twice.
 */
public final class HistoryImport {
    /** The choice "leave this exercise out". */
    public static final String LEAVE_OUT = "";
    private static final int FULL_EFFORT = 0;
    private static final long MINUTE = 60_000;

    /** The workouts with their numbers, for the preview and for saving. */
    public static final class Result {
        /** Oldest first, without ids. */
        public final List<Workout> workouts = new ArrayList<>();
        public int sets;
        /** Workouts that the account has already. */
        public int alreadyHere;
        /** Sets of the exercises that the user or the app leaves out. */
        public int setsLeftOut;
    }

    private HistoryImport() {
    }

    /** Every exercise of the file with the number of its sets, the most used first. */
    public static Map<String, Integer> exercises(HistoryFile file) {
        Map<String, Integer> counts = new HashMap<>();
        for (ImportedSet set : file.sets) {
            counts.merge(set.exercise, 1, Integer::sum);
        }
        List<String> names = new ArrayList<>(counts.keySet());
        names.sort((a, b) -> !counts.get(a).equals(counts.get(b)) ? counts.get(b) - counts.get(a) : a.compareTo(b));
        Map<String, Integer> result = new LinkedHashMap<>();
        for (String name : names) {
            result.put(name, counts.get(name));
        }
        return result;
    }

    /** The exercises of the library that belong to the names of the file. An unknown name is not in the map. */
    public static Map<String, String> recognise(HistoryFile file) {
        ExerciseNames names = new ExerciseNames();
        Map<String, String> result = new HashMap<>();
        for (ImportedSet set : file.sets) {
            if (!result.containsKey(set.exercise)) {
                boolean own = set.exerciseId != null && ExerciseCatalog.byId(set.exerciseId) != null;
                String id = own ? set.exerciseId : names.find(set.exercise);
                if (id != null) {
                    result.put(set.exercise, id);
                }
            }
        }
        return result;
    }

    /**
     * @param chosen   the exercise id for every name; a name without one, or with LEAVE_OUT, is left out
     * @param pounds   what the weights are when the file does not say it
     * @param existing the workouts of the account
     */
    public static Result build(HistoryFile file, Map<String, String> chosen, boolean pounds,
                               Collection<Workout> existing, ZoneId zone) {
        Result result = new Result();
        Map<String, List<ImportedSet>> sessions = new LinkedHashMap<>();
        for (ImportedSet set : file.sets) {
            String id = chosen.get(set.exercise);
            if (id == null || id.equals(LEAVE_OUT)) {
                result.setsLeftOut++;
            } else {
                sessions.computeIfAbsent(set.start + "|" + set.workout, key -> new ArrayList<>()).add(set);
            }
        }
        Set<String> known = new HashSet<>();
        for (Workout workout : existing) {
            known.add(moment(workout));
            known.add(content(workout));
        }
        for (List<ImportedSet> sets : sessions.values()) {
            Workout workout = workout(sets, chosen, pounds, zone);
            if (known.contains(content(workout)) || sets.get(0).timeKnown && known.contains(moment(workout))) {
                result.alreadyHere++;
            } else {
                result.workouts.add(workout);
                result.sets += workout.getSets().size();
            }
        }
        result.workouts.sort((a, b) -> Long.compare(a.getDateMillis(), b.getDateMillis()));
        return result;
    }

    private static Workout workout(List<ImportedSet> sets, Map<String, String> chosen, boolean pounds, ZoneId zone) {
        ImportedSet first = sets.get(0);
        long start = first.start.atZone(zone).toInstant().toEpochMilli();
        Workout workout = new Workout();
        workout.setDateMillis(start);
        workout.setEpochDay(first.start.toLocalDate().toEpochDay());
        workout.setZoneId(zone.getId());
        workout.setPlanTitle(first.workout == null || first.workout.isEmpty() ? null : first.workout);
        workout.setDurationSeconds(first.workoutSeconds);
        workout.setFinished(true);
        // The file has no time for a set. They keep their order: spread over the workout, or one second apart.
        long step = Math.max(1000, first.workoutSeconds * 1000L / sets.size());
        long moment = start;
        for (ImportedSet from : sets) {
            moment += step;
            SetEntry set = entry(from, chosen.get(from.exercise), pounds, moment);
            workout.getSets().add(set);
            if (!workout.getExerciseOrder().contains(set.getExerciseId())) {
                workout.getExerciseOrder().add(set.getExerciseId());
            }
        }
        workout.setFinishedAtMillis(moment);
        return workout;
    }

    private static SetEntry entry(ImportedSet from, String exerciseId, boolean pounds, long moment) {
        boolean inPounds = from.pounds == null ? pounds : from.pounds;
        boolean toFailure = SetEntry.TYPE_FAILURE.equals(from.type);
        boolean effortKnown = toFailure || from.inReserve >= 0;
        SetEntry set = new SetEntry(exerciseId, inPounds ? Pounds.toKilograms(from.weight) : from.weight, from.reps,
                effortKnown && !toFailure ? from.inReserve : FULL_EFFORT, moment);
        set.setEffortRecorded(effortKnown);
        set.setType(from.type);
        set.setNote(from.note == null || from.note.isEmpty() ? null : from.note);
        return set;
    }

    /** The start to the minute: LiftLogic writes no seconds into its own table. */
    private static String moment(Workout workout) {
        return "at " + workout.getDateMillis() / MINUTE;
    }

    /** The day with all its sets, for files that have only the day. */
    private static String content(Workout workout) {
        List<String> sets = new ArrayList<>();
        for (SetEntry set : workout.getSets()) {
            sets.add(set.getExerciseId() + ":" + set.getReps() + ":" + Math.round(set.getWeight() * 10));
        }
        Collections.sort(sets);
        return workout.getEpochDay() + " " + sets;
    }
}
