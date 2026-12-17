package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.List;

/**
 * Supersets (two exercises) and circuits (three and more). Lines that stand next to each other with the same
 * group number are done in turns: one set of each without a rest, then the rest of the round.
 */
public final class Supersets {
    private Supersets() {
    }

    /** The lines that are done in turns with this one, in their order. Only the line itself when it is alone. */
    public static List<PlannedExercise> round(List<PlannedExercise> lines, int index) {
        int group = lines.get(index).getSupersetGroup();
        int from = index;
        int to = index;
        while (group > 0 && from > 0 && lines.get(from - 1).getSupersetGroup() == group) {
            from--;
        }
        while (group > 0 && to + 1 < lines.size() && lines.get(to + 1).getSupersetGroup() == group) {
            to++;
        }
        return new ArrayList<>(lines.subList(from, to + 1));
    }

    /** True when this line can be joined with the one after it. */
    public static boolean canLink(List<PlannedExercise> lines, int index) {
        return index >= 0 && index + 1 < lines.size() && !round(lines, index).contains(lines.get(index + 1));
    }

    /** Joins this line with the next one. Rounds they already belong to become one round. */
    public static void link(List<PlannedExercise> lines, int index) {
        List<PlannedExercise> joined = round(lines, index);
        joined.addAll(round(lines, index + 1));
        // A number nobody uses, so two rounds never become one when the line between them is removed.
        int number = 1;
        for (PlannedExercise line : lines) {
            number = Math.max(number, line.getSupersetGroup() + 1);
        }
        for (PlannedExercise line : joined) {
            line.setSupersetGroup(number);
        }
    }

    /** Takes one line out of its round. A round of one line is no round. */
    public static void unlink(List<PlannedExercise> lines, int index) {
        lines.get(index).setSupersetGroup(0);
        for (int i = 0; i < lines.size(); i++) {
            if (round(lines, i).size() == 1) {
                lines.get(i).setSupersetGroup(0);
            }
        }
    }

    /** The lines of the running workout in their order, without the replaced exercises that take no more sets. */
    public static List<PlannedExercise> linesOf(Workout workout) {
        List<PlannedExercise> lines = new ArrayList<>();
        for (String id : workout.getExerciseOrder()) {
            PlannedExercise line = workout.getPrescriptions().get(id);
            if (line != null && !SlotReplacement.isClosed(workout, id)) {
                lines.add(line);
            }
        }
        return lines;
    }

    /** Joins an exercise of the running workout with the next one. */
    public static void link(Workout workout, String exerciseId) {
        List<PlannedExercise> lines = linesOf(workout);
        link(lines, indexOf(lines, exerciseId));
        changed(workout);
    }

    /** Takes an exercise of the running workout out of its superset. */
    public static void unlink(Workout workout, String exerciseId) {
        List<PlannedExercise> lines = linesOf(workout);
        unlink(lines, indexOf(lines, exerciseId));
        changed(workout);
    }

    private static void changed(Workout workout) {
        int version = 0;
        for (PlannedExercise line : workout.getPrescriptions().values()) {
            version = Math.max(version, line.getSupersetVersion());
        }
        for (PlannedExercise line : workout.getPrescriptions().values()) {
            line.setSupersetVersion(version + 1);
        }
    }

    /** Two copies of one line of a workout: the newer superset is written into the copy that stays. */
    static void keepNewer(PlannedExercise stays, PlannedExercise other) {
        if (other != null && other.getSupersetVersion() > stays.getSupersetVersion()) {
            stays.setSupersetGroup(other.getSupersetGroup());
            stays.setSupersetVersion(other.getSupersetVersion());
        }
    }

    public static int indexOf(List<PlannedExercise> lines, String exerciseId) {
        for (int i = 0; i < lines.size(); i++) {
            if (exerciseId.equals(lines.get(i).getExerciseId())) {
                return i;
            }
        }
        return -1;
    }

    private static List<PlannedExercise> roundOf(Workout workout, String exerciseId) {
        List<PlannedExercise> lines = linesOf(workout);
        int index = indexOf(lines, exerciseId);
        return index < 0 ? new ArrayList<>() : round(lines, index);
    }

    /** The exercise of the round with the fewest sets done, or null when the round is finished. */
    private static String turn(Workout workout, List<PlannedExercise> round) {
        String next = null;
        for (PlannedExercise line : round) {
            String id = line.getExerciseId();
            if (workout.plannedSetsDone(id) < line.getSets() && (next == null || turns(workout, id) < turns(workout, next))) {
                next = id;
            }
        }
        return next;
    }

    /** The rounds an exercise took part in. A replacement goes on where the replaced exercise stopped. */
    private static int turns(Workout workout, String exerciseId) {
        String replaced = workout.getSubstitutions().get(exerciseId);
        boolean goesOn = replaced != null && SlotReplacement.isClosed(workout, replaced);
        return workout.plannedSetsDone(exerciseId) + (goesOn ? workout.plannedSetsDone(replaced) : 0);
    }

    /** The exercise of the next set, or null when every planned set is done. */
    public static String current(Workout workout) {
        for (String id : workout.getExerciseOrder()) {
            PlannedExercise line = workout.getPrescriptions().get(id);
            if (line == null && ExerciseCatalog.byId(id) != null) {
                return id; // a workout of an older version has no saved targets
            }
            if (line != null && !SlotReplacement.isClosed(workout, id)
                    && workout.plannedSetsDone(id) < line.getSets()) {
                return turn(workout, roundOf(workout, id));
            }
        }
        return null;
    }

    /** The exercise that follows a set of this one: its round first, then the first open exercise. */
    public static String after(Workout workout, String exerciseId) {
        String next = turn(workout, roundOf(workout, exerciseId));
        return next == null ? current(workout) : next;
    }

    /** True when the round goes on without a rest: another exercise of it still waits for its set. */
    public static boolean goesOn(Workout workout, String exerciseId) {
        String next = turn(workout, roundOf(workout, exerciseId));
        return next != null && turns(workout, next) < turns(workout, exerciseId);
    }

    /**
     * The rest after a working set in seconds: none inside a round, and after it the longest rest any
     * exercise of the round needs.
     * @param own the rest of this exercise alone
     */
    public static int restAfter(Workout workout, String exerciseId, int own) {
        List<PlannedExercise> round = roundOf(workout, exerciseId);
        if (round.size() < 2) {
            return own;
        }
        if (goesOn(workout, exerciseId)) {
            return 0;
        }
        if (workout.getRestOverrides().containsKey(exerciseId)) {
            return own; // the rest the user chose for this exercise today
        }
        int longest = own;
        for (PlannedExercise line : round) {
            Integer today = workout.getRestOverrides().get(line.getExerciseId());
            Integer rest = today != null ? today : line.getRestOverrideSeconds();
            longest = rest == null ? longest : Math.max(longest, rest);
        }
        return longest;
    }
}
