package com.liftlogic.app.core.strength;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise.Role;
import com.liftlogic.app.core.model.SetGoal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Twelve weeks of bench press: reps, sets and reserve of every week. The weights come from the estimated max of
 * the day, never from the date of the goal.
 */
public final class BenchProgram {
    public static final int WEEKS = 12;
    /** Without a date these weeks go round, and the peak waits until somebody wants to test. */
    static final int ROUND = 8;
    private static final int BUILD_ENDS = 4;
    private static final int PEAK_ENDS = 11;

    public enum Phase {BUILD, STRENGTH, PEAK, TEST}

    /** Some equal sets: how many, for how many reps, with how many left. */
    private static final class Group {
        final int sets;
        final int low;
        final int high;
        final int rir;

        Group(int sets, int low, int high, int rir) {
            this.sets = sets;
            this.low = low;
            this.high = high;
            this.rir = rir;
        }
    }

    private BenchProgram() {
    }

    public static Phase phase(int week) {
        return week <= BUILD_ENDS ? Phase.BUILD : week <= ROUND ? Phase.STRENGTH : week <= PEAK_ENDS ? Phase.PEAK
                : Phase.TEST;
    }

    /** The heaviest set of the heavy day. */
    private static Group top(Phase phase) {
        switch (phase) {
            case BUILD:
                return new Group(1, 5, 5, 2);
            case STRENGTH:
                return new Group(1, 3, 3, 2);
            case PEAK:
                return new Group(1, 1, 2, 1);
            default:
                return new Group(1, 1, 2, 2);
        }
    }

    /** The lighter sets after it. */
    private static Group rest(Phase phase) {
        switch (phase) {
            case BUILD:
                return new Group(3, 5, 5, 3);
            case STRENGTH:
                return new Group(3, 4, 4, 3);
            case PEAK:
                return new Group(3, 2, 4, 3);
            default:
                return new Group(1, 3, 3, 3);
        }
    }

    private static Group volume(Phase phase) {
        switch (phase) {
            case BUILD:
                return new Group(4, 8, 10, 2);
            case STRENGTH:
                return new Group(4, 6, 8, 2);
            default:
                return new Group(3, 5, 6, 3);
        }
    }

    /**
     * @param week  1 to {@link #WEEKS}
     * @param role  the heavy day or the volume day; every other line has no goals here
     * @param brief the short version: one set on the volume day
     * @param max   the max of today: the estimate times the form of the day
     * @param cap   the heaviest weight allowed today, 0 for no limit
     */
    public static List<SetGoal> goals(int week, Role role, boolean brief, double max, double cap, Exercise exercise,
                                      Gym gym) {
        List<SetGoal> goals = new ArrayList<>();
        Phase phase = phase(week);
        if (role == Role.STRENGTH_PRIORITY) {
            add(goals, top(phase), 1, max, cap, exercise, gym);
            Group rest = rest(phase);
            add(goals, rest, rest.sets, LoadPicker.forSets(max, rest.sets + 1) * StrengthConfig.AFTER_TOP_SET,
                    goals.get(0).getWeight(), exercise, gym);
        } else if (role == Role.VOLUME_PRIORITY && phase != Phase.TEST) {
            Group volume = volume(phase);
            int sets = brief ? 1 : volume.sets;
            add(goals, volume, sets, LoadPicker.forSets(max, sets), cap, exercise, gym);
        }
        return goals;
    }

    private static void add(List<SetGoal> goals, Group group, int sets, double max, double cap, Exercise exercise,
                            Gym gym) {
        double k = RepCurve.of(exercise);
        int aim = StrengthPlanner.aim(group.low, group.high);
        double base = StrengthPlanner.lightest(exercise, gym, RepCurve.weight(max, aim + group.rir, k));
        LoadPicker.Target target = LoadPicker.pick(max, k, aim, group.low, group.high, group.rir, base,
                exercise.weightStep(gym), cap);
        goals.addAll(Collections.nCopies(sets, new SetGoal(target.kg, target.reps, group.rir)));
    }

    /**
     * The three singles of the test day: 90 percent, 96 to 97 percent, then the goal. A goal above today's
     * strength is not put on the bar: then the last one is today's estimated max.
     *
     * @param goal the goal in kilograms, 0 without one
     */
    public static List<SetGoal> testDay(double max, double goal, Exercise exercise, Gym gym) {
        double last = goal > 0 && goal <= max * StrengthConfig.TEST_ABOVE_MAX ? goal : max;
        List<SetGoal> attempts = new ArrayList<>();
        for (double share : new double[]{StrengthConfig.FIRST_ATTEMPT, StrengthConfig.SECOND_ATTEMPT, 1}) {
            double kg = exercise.roundDown(last * share + (share == 1 && last == goal ? 1e-6 : 0), gym);
            if (attempts.isEmpty() || kg > attempts.get(attempts.size() - 1).getWeight()) {
                attempts.add(new SetGoal(kg, 1, 0));
            }
        }
        return attempts;
    }

    /** The third single is offered only after a second one that was not a fight. */
    public static boolean mayTryAgain(boolean lifted, Integer left) {
        return lifted && left != null && left >= 1;
    }
}
