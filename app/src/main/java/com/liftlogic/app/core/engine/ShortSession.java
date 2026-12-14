package com.liftlogic.app.core.engine;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One day of the plan for less time, only for today. The main lift stays first and keeps its rest, small
 * exercises lose sets, then exercises that repeat a muscle go. The plan itself is not touched.
 */
public final class ShortSession {
    /** The choices in minutes. */
    static final int[] CHOICES = {20, 30, 45, 60};
    /** A choice that saves less than this is no choice. */
    private static final int WORTH_MINUTES = 5;
    static final int FEWEST_SETS = 2;
    static final int FEWEST_MAIN_SETS = 3;

    /** The day as it will be done. */
    public final DayPlan day;
    public final int minutes;
    /** What was asked for. The same number gives the same day again. */
    public final int wanted;
    /** Ids of the exercises that are left out today, in the order of the plan. */
    public final List<String> leftOut;

    private ShortSession(DayPlan day, int minutes, int wanted, List<String> leftOut) {
        this.day = day;
        this.wanted = wanted;
        this.minutes = minutes;
        this.leftOut = Collections.unmodifiableList(leftOut);
    }

    /** The choices for this day, the shortest first. Empty when the day is short already. */
    public static List<ShortSession> choices(DayPlan day, UserProfile profile, int defaultRest) {
        int whole = SessionTime.minutes(day, profile, defaultRest);
        List<ShortSession> result = new ArrayList<>();
        for (int wanted : CHOICES) {
            ShortSession one = of(day, profile, defaultRest, wanted);
            boolean saves = one.minutes <= whole - WORTH_MINUTES;
            boolean isNew = result.isEmpty() || result.get(result.size() - 1).minutes < one.minutes;
            if (saves && isNew) {
                result.add(one);
            }
        }
        return result;
    }

    /** @param wanted minutes. When even the main lift needs more, the shortest possible day is returned. */
    public static ShortSession of(DayPlan day, UserProfile profile, int defaultRest, int wanted) {
        DayPlan copy = new Gson().fromJson(new Gson().toJson(day), DayPlan.class);
        // An exercise this version does not know is not shown in a workout either.
        copy.getExercises().removeIf(line -> ExerciseCatalog.byId(line.getExerciseId()) == null);
        PlannedExercise main = mainLine(copy.getExercises(), profile);
        while (SessionTime.minutes(copy, profile, defaultRest) > wanted && cut(copy.getExercises(), main, profile)) {
            // Every turn takes one set or one exercise away, so this ends.
        }
        List<String> leftOut = new ArrayList<>();
        for (PlannedExercise line : day.getExercises()) {
            if (Supersets.indexOf(copy.getExercises(), line.getExerciseId()) < 0) {
                leftOut.add(line.getExerciseId());
            }
        }
        return new ShortSession(copy, SessionTime.minutes(copy, profile, defaultRest), wanted, leftOut);
    }

    /**
     * What the plan asks for on this day and the workout does not hold. Empty when the plan is another one by now.
     * An exercise the user excluded is not missing, and one that was replaced is there with another name.
     */
    public static List<String> leftOut(Workout workout, UserProfile profile) {
        List<String> missing = new ArrayList<>();
        int index = workout.getPlanIndex();
        if (index < 0 || index >= profile.getPlan().size() || workout.getPlanRevision() != profile.getPlanRevision()) {
            return missing;
        }
        for (PlannedExercise line : profile.getPlan().get(index).getExercises()) {
            String id = line.getExerciseId();
            boolean excluded = profile.isExcluded(id) && !profile.planLocked();
            if (!excluded && !workout.getExerciseOrder().contains(id) && !workout.getSubstitutions().containsValue(id)) {
                missing.add(id);
            }
        }
        return missing;
    }

    /** The heavy lift of the day, else a lift the user wants to get strong in, else the first compound one. */
    static PlannedExercise mainLine(List<PlannedExercise> lines, UserProfile profile) {
        PlannedExercise wished = null;
        PlannedExercise compound = null;
        for (PlannedExercise line : lines) {
            if (line.roleValue() == PlannedExercise.Role.STRENGTH_PRIORITY) {
                return line;
            }
            if (wished == null && profile.getLiftGoals().containsKey(line.getExerciseId())) {
                wished = line;
            }
            if (compound == null && exercise(line).isCompound()) {
                compound = line;
            }
        }
        return wished != null ? wished : compound != null ? compound : lines.isEmpty() ? null : lines.get(0);
    }

    /** One step shorter. The steps never depend on the wanted time, so 45 minutes hold all of 30 minutes. */
    private static boolean cut(List<PlannedExercise> lines, PlannedExercise main, UserProfile profile) {
        return trim(lines, main, profile, false)
                || drop(lines, main, profile, true)
                || trim(lines, main, profile, true)
                || drop(lines, main, profile, false)
                || trimMain(main);
    }

    /** Takes a set from the exercise with the most sets, the least important one of them. */
    private static boolean trim(List<PlannedExercise> lines, PlannedExercise main, UserProfile profile, boolean compounds) {
        PlannedExercise found = null;
        for (PlannedExercise line : lines) {
            boolean fits = line != main && line.getSets() > FEWEST_SETS && exercise(line).isCompound() == compounds;
            if (fits && (found == null || line.getSets() > found.getSets() || line.getSets() == found.getSets()
                    && value(lines, line, profile) < value(lines, found, profile))) {
                found = line;
            }
        }
        if (found != null) {
            found.setSets(found.getSets() - 1);
        }
        return found != null;
    }

    /** @param repeated true leaves out only an exercise whose muscle another one trains too */
    private static boolean drop(List<PlannedExercise> lines, PlannedExercise main, UserProfile profile, boolean repeated) {
        PlannedExercise found = null;
        for (PlannedExercise line : lines) {
            if (line != main && (!repeated || isRepeated(lines, line))
                    && (found == null || value(lines, line, profile) < value(lines, found, profile))) {
                found = line;
            }
        }
        if (found != null) {
            Supersets.unlink(lines, lines.indexOf(found));
            lines.remove(found);
        }
        return found != null;
    }

    private static boolean trimMain(PlannedExercise main) {
        if (main == null || main.getSets() <= FEWEST_MAIN_SETS) {
            return false;
        }
        main.setSets(main.getSets() - 1);
        return true;
    }

    private static boolean isRepeated(List<PlannedExercise> lines, PlannedExercise line) {
        for (PlannedExercise other : lines) {
            if (other != line && exercise(other).getPrimary() == exercise(line).getPrimary()) {
                return true;
            }
        }
        return false;
    }

    /** What the user wants to grow first counts most, then big movements, then the order of the plan. */
    private static int value(List<PlannedExercise> lines, PlannedExercise line, UserProfile profile) {
        Exercise exercise = exercise(line);
        return (profile.getLiftGoals().containsKey(line.getExerciseId()) ? 400 : 0)
                + (profile.isPriority(exercise.getPrimary()) ? 200 : 0)
                + (exercise.isCompound() ? 100 : 0) - lines.indexOf(line);
    }

    private static Exercise exercise(PlannedExercise line) {
        return ExerciseCatalog.byId(line.getExerciseId());
    }
}
