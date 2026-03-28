package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleGroup;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** One day of the week while {@link PlanGenerator} builds it. */
final class PlanDay {
    /** More sets for one muscle in one day bring almost nothing, so the rest goes to another day. */
    static final int MOST_SETS_A_MUSCLE = 10;

    final DayPlan.Kind kind;
    /** 0 for the first day of this kind in the week, 1 for the second. */
    final int turn;
    /** 1 is Monday. */
    final int weekday;
    final List<PlanLine> lines = new ArrayList<>();
    int seconds = SessionTime.WARM_UP_SECONDS;

    PlanDay(DayPlan.Kind kind, int turn, int weekday) {
        this.kind = kind;
        this.turn = turn;
        this.weekday = weekday;
    }

    /** The empty days of a week, one for every kind. */
    static List<PlanDay> week(List<DayPlan.Kind> kinds, List<Integer> trainingDays) {
        List<Integer> weekdays = new ArrayList<>(new TreeSet<>(trainingDays));
        Map<DayPlan.Kind, Integer> turns = new EnumMap<>(DayPlan.Kind.class);
        List<PlanDay> days = new ArrayList<>();
        for (DayPlan.Kind kind : kinds) {
            int turn = turns.containsKey(kind) ? turns.get(kind) : 0;
            days.add(new PlanDay(kind, turn, days.size() < weekdays.size() ? weekdays.get(days.size()) : 1));
            turns.put(kind, turn + 1);
        }
        return days;
    }

    void add(PlanLine line) {
        lines.add(line);
        seconds += line.seconds();
    }

    int count(MovementPattern pattern) {
        int count = 0;
        for (PlanLine line : lines) {
            if (line.pattern == pattern) {
                count++;
            }
        }
        return count;
    }

    int count(MuscleGroup primary) {
        int count = 0;
        for (PlanLine line : lines) {
            if (line.exercise.getPrimary() == primary) {
                count++;
            }
        }
        return count;
    }

    boolean has(Exercise exercise) {
        for (PlanLine line : lines) {
            if (line.exercise.getId().equals(exercise.getId())) {
                return true;
            }
        }
        return false;
    }

    /** True when these sets keep every muscle of the exercise at {@link #MOST_SETS_A_MUSCLE} or below. */
    boolean hasRoom(Exercise exercise, int sets) {
        for (MuscleGroup muscle : MuscleGroup.values()) {
            double share = exercise.muscleShare(muscle);
            if (share > 0 && sets(muscle) + sets * share > MOST_SETS_A_MUSCLE) {
                return false;
            }
        }
        return true;
    }

    private double sets(MuscleGroup muscle) {
        double sets = 0;
        for (PlanLine line : lines) {
            sets += line.sets * line.exercise.muscleShare(muscle);
        }
        return sets;
    }
}
